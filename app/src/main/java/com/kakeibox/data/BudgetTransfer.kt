package com.kakeibox.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 月予算の振替：その期間だけ、カテゴリ [from] の予算から [amount] を [to] へ移す。
 * 全体の月予算は変わらない（カテゴリ間で移すだけ）。
 *
 * @param periodStart 期間（締め日で区切った1か月）の開始日の epochDay
 * @param from 振替元のカテゴリ key
 * @param to 振替先のカテゴリ key
 */
data class BudgetTransfer(
    val id: Long,
    val periodStart: Long,
    val from: String,
    val to: String,
    val amount: Long,
    val createdAt: Long,
)

/** その期間の振替の差引（カテゴリ key → 受け取り − 渡した額） */
fun transferDelta(transfers: List<BudgetTransfer>, periodStart: Long): Map<String, Long> {
    val delta = HashMap<String, Long>()
    transfers.filter { it.periodStart == periodStart && it.amount > 0 && it.from != it.to }.forEach {
        delta[it.from] = (delta[it.from] ?: 0L) - it.amount
        delta[it.to] = (delta[it.to] ?: 0L) + it.amount
    }
    return delta
}

/**
 * 振替を反映した月予算。全体はそのまま。
 * 月予算が設定されていないカテゴリ（削除したカテゴリなど）との振替は、両側とも無視する。
 */
fun effectiveMonthly(
    budgets: Map<BudgetTarget, Long>,
    transfers: List<BudgetTransfer>,
    periodStart: Long,
): Map<BudgetTarget, Long> {
    val keys = budgets.keys.filterIsInstance<BudgetTarget.Of>().map { it.category.key }.toSet()
    val valid = transfers.filter { it.from in keys && it.to in keys }
    val delta = transferDelta(valid, periodStart)
    return budgets.mapValues { (target, amount) ->
        if (target is BudgetTarget.Of) amount + (delta[target.category.key] ?: 0L) else amount
    }
}

/** 振替を反映した月予算の状況（[PlainBudgetStatus.transfer] に差引を入れる） */
fun monthlyStatusesWithTransfers(
    budgets: Map<BudgetTarget, Long>,
    transfers: List<BudgetTransfer>,
    periodStart: Long,
    spent: List<DayCategoryTotal>,
): List<PlainBudgetStatus> {
    val effective = effectiveMonthly(budgets, transfers, periodStart)
    return plainBudgetStatuses(effective, spent).map { st ->
        val base = budgets[st.target] ?: st.budget
        st.copy(transfer = st.budget - base)
    }
}

/** 振替元の候補：残りがプラスのカテゴリ（渡せる上限＝残り）。残りの多い順 */
fun transferSources(statuses: List<PlainBudgetStatus>): List<PlainBudgetStatus> =
    statuses.filter { it.target is BudgetTarget.Of && it.remaining > 0 }.sortedByDescending { it.remaining }

/** 振替先の候補：月予算のあるカテゴリ。超過の大きい順（残りの少ない順） */
fun transferTargets(statuses: List<PlainBudgetStatus>): List<PlainBudgetStatus> =
    statuses.filter { it.target is BudgetTarget.Of }.sortedBy { it.remaining }

/** 振替の提案 */
data class TransferSuggestion(val from: BudgetTarget.Of, val to: BudgetTarget.Of, val amount: Long)

/**
 * 一番超過しているカテゴリへ、一番余っているカテゴリから、超過額（と元の残りの小さい方）を回す提案。
 * 超過がなければ、残りの一番少ないカテゴリへの提案（金額は空にできるよう 0）。
 */
fun suggestTransfer(statuses: List<PlainBudgetStatus>): TransferSuggestion? {
    val to = transferTargets(statuses).firstOrNull() ?: return null
    val from = transferSources(statuses).firstOrNull { it.target != to.target } ?: return null
    val shortage = (-to.remaining).coerceAtLeast(0L)
    return TransferSuggestion(
        from = from.target as BudgetTarget.Of,
        to = to.target as BudgetTarget.Of,
        amount = minOf(shortage, from.remaining),
    )
}

/** カテゴリごとの振替の集計（レポート用） */
data class TransferStats(val categoryKey: String, val received: Long, val receivedCount: Int, val given: Long, val givenCount: Int)

/** periodStart が [sinceEpochDay] 以降の振替を、カテゴリごとに集計する（受け取りの多い順） */
fun transferSummary(transfers: List<BudgetTransfer>, sinceEpochDay: Long): List<TransferStats> {
    val recent = transfers.filter { it.periodStart >= sinceEpochDay && it.amount > 0 && it.from != it.to }
    val keys = (recent.map { it.from } + recent.map { it.to }).distinct()
    return keys.map { k ->
        val inList = recent.filter { it.to == k }
        val outList = recent.filter { it.from == k }
        TransferStats(k, inList.sumOf { it.amount }, inList.size, outList.sumOf { it.amount }, outList.size)
    }.sortedWith(compareByDescending<TransferStats> { it.received }.thenByDescending { it.given })
}

/** 保存用の JSON（SharedPreferences に入れる） */
fun List<BudgetTransfer>.toJson(): String = JSONArray().apply {
    forEach { t ->
        put(
            JSONObject()
                .put("id", t.id).put("period", t.periodStart).put("from", t.from)
                .put("to", t.to).put("amount", t.amount).put("at", t.createdAt),
        )
    }
}.toString()

fun parseBudgetTransfers(json: String?): List<BudgetTransfer> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            BudgetTransfer(
                id = o.optLong("id"),
                periodStart = o.optLong("period"),
                from = o.optString("from"),
                to = o.optString("to"),
                amount = o.optLong("amount"),
                createdAt = o.optLong("at"),
            ).takeIf { it.amount > 0 && it.from.isNotEmpty() && it.to.isNotEmpty() }
        }
    }.getOrDefault(emptyList())
}
