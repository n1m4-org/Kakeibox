package com.kakeibox.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

/** 予算の単位 */
enum class BudgetKind(val label: String) {
    DAILY("1日"),
    WEEKLY("1週間"),
    MONTHLY("1か月"),
}

/** 予算設定（円）。0は未設定。対象（全体／カテゴリ）ごとに、1日・1週間・1か月の予算を持つ。 */
class BudgetStore(context: Context) {
    private val prefs = context.getSharedPreferences("kakeibox", Context.MODE_PRIVATE)

    private val _daily = MutableStateFlow(loadDaily())
    /** 設定済みの1日予算（対象 → 設定）。未設定の対象は含まない。 */
    val daily: StateFlow<Map<BudgetTarget, DailyBudgetSetting>> = _daily.asStateFlow()

    private val _weekly = MutableStateFlow(loadPlain(BudgetKind.WEEKLY))
    /** 設定済みの週予算（月曜はじまり） */
    val weekly: StateFlow<Map<BudgetTarget, Long>> = _weekly.asStateFlow()

    private val _monthly = MutableStateFlow(loadPlain(BudgetKind.MONTHLY))
    /** 設定済みの月予算（締め日で区切った1か月） */
    val monthly: StateFlow<Map<BudgetTarget, Long>> = _monthly.asStateFlow()

    private val _transfers = MutableStateFlow(parseBudgetTransfers(prefs.getString(TRANSFERS_KEY, null)))
    /** 予算の振替（日・月、すべての期間。レポートで使う） */
    val transfers: StateFlow<List<BudgetTransfer>> = _transfers.asStateFlow()

    /** 保存内容を読み直す（バックアップの復元後） */
    fun reload() {
        _daily.value = loadDaily()
        _weekly.value = loadPlain(BudgetKind.WEEKLY)
        _monthly.value = loadPlain(BudgetKind.MONTHLY)
        _transfers.value = parseBudgetTransfers(prefs.getString(TRANSFERS_KEY, null))
    }

    /**
     * 予算の振替を追加する。追加した振替を返す
     * @param date 月予算：期間の開始日、日予算：その日
     */
    fun addTransfer(kind: BudgetKind, date: java.time.LocalDate, from: Category, to: Category, amount: Long): BudgetTransfer? {
        if (amount <= 0 || from == to) return null
        val now = System.currentTimeMillis()
        val t = BudgetTransfer(
            id = (_transfers.value.maxOfOrNull { it.id } ?: 0L) + 1,
            periodStart = date.toEpochDay(),
            from = from.key,
            to = to.key,
            amount = amount,
            createdAt = now,
            kind = kind,
        )
        saveTransfers(_transfers.value + t)
        return t
    }

    /** 振替を取り消す */
    fun removeTransfer(id: Long) = saveTransfers(_transfers.value.filterNot { it.id == id })

    private fun saveTransfers(list: List<BudgetTransfer>) {
        prefs.edit().putString(TRANSFERS_KEY, list.toJson()).apply()
        _transfers.value = list
    }

    fun set(kind: BudgetKind, target: BudgetTarget, value: Long) = when (kind) {
        BudgetKind.DAILY -> setDaily(target, value)
        BudgetKind.WEEKLY -> setPlain(kind, _weekly, target, value)
        BudgetKind.MONTHLY -> setPlain(kind, _monthly, target, value)
    }

    fun amount(kind: BudgetKind, target: BudgetTarget): Long = when (kind) {
        BudgetKind.DAILY -> _daily.value[target]?.amount
        BudgetKind.WEEKLY -> _weekly.value[target]
        BudgetKind.MONTHLY -> _monthly.value[target]
    } ?: 0L

    /** 金額が変わった場合のみ、繰り越しの起算日を今日にリセットする。0で解除。 */
    fun setDaily(target: BudgetTarget, value: Long) {
        val today = LocalDate.now()
        setDaily(target, value, dailySince(value, _daily.value[target], false, today, today))
    }

    /** 1日の予算を、数え始めの日 [since]（epochDay）と一緒に保存する。0で解除。 */
    fun setDaily(target: BudgetTarget, value: Long, since: Long) {
        val current = _daily.value[target]
        if (value == (current?.amount ?: 0L) && (value <= 0 || since == current?.since)) return
        prefs.edit().putLong(amountKey(BudgetKind.DAILY, target), value).putLong(sinceKey(target), since).apply()
        _daily.value = if (value > 0) {
            _daily.value + (target to DailyBudgetSetting(value, since))
        } else {
            _daily.value - target
        }
    }

    private fun setPlain(kind: BudgetKind, state: MutableStateFlow<Map<BudgetTarget, Long>>, target: BudgetTarget, value: Long) {
        prefs.edit().putLong(amountKey(kind, target), value).apply()
        state.value = if (value > 0) state.value + (target to value) else state.value - target
    }

    private fun loadDaily(): Map<BudgetTarget, DailyBudgetSetting> {
        val today = LocalDate.now().toEpochDay()
        return BudgetTarget.entries.mapNotNull { t ->
            val amount = prefs.getLong(amountKey(BudgetKind.DAILY, t), 0L)
            if (amount > 0) t to DailyBudgetSetting(amount, prefs.getLong(sinceKey(t), today)) else null
        }.toMap()
    }

    private fun loadPlain(kind: BudgetKind): Map<BudgetTarget, Long> =
        BudgetTarget.entries.mapNotNull { t ->
            prefs.getLong(amountKey(kind, t), 0L).takeIf { it > 0 }?.let { t to it }
        }.toMap()

    private companion object {
        const val TRANSFERS_KEY = "budget_transfers"

        // 全体は以前のバージョンと同じキーを使い、既存の設定を引き継ぐ
        fun amountKey(kind: BudgetKind, t: BudgetTarget): String {
            val base = when (kind) {
                BudgetKind.DAILY -> "daily_budget"
                BudgetKind.WEEKLY -> "weekly_budget"
                BudgetKind.MONTHLY -> "monthly_budget"
            }
            return if (t is BudgetTarget.All) base else "${base}_${t.key}"
        }

        fun sinceKey(t: BudgetTarget) = if (t is BudgetTarget.All) "daily_budget_since" else "daily_budget_since_${t.key}"
    }
}
