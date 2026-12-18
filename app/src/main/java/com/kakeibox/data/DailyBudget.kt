package com.kakeibox.data

import java.time.LocalDate

/** 1日予算の対象：全体（すべての支出）または支出カテゴリ */
sealed interface BudgetTarget {
    val key: String
    val label: String

    data object All : BudgetTarget {
        override val key = "ALL"
        override val label = "全体"
    }

    data class Of(val category: Category) : BudgetTarget {
        override val key: String get() = category.name
        override val label: String get() = category.label
    }

    companion object {
        /** 選択肢の並び：全体 → 支出カテゴリ（追加・非表示のカテゴリも含む） */
        val entries: List<BudgetTarget> get() = listOf(All) + Category.all(TxType.EXPENSE).map { Of(it) }

        fun fromKey(key: String?): BudgetTarget = entries.firstOrNull { it.key == key } ?: All
    }
}

/** 1か月（期間）の予算 = 1日の予算 × 期間の日数 */
fun monthlyBudget(daily: Long, period: Period): Long = daily * period.days

/** 対象の日別支出（epochDay → 合計）。全体は全カテゴリを合算する。 */
fun List<DayCategoryTotal>.spentByDay(target: BudgetTarget): Map<Long, Long> =
    asSequence()
        .filter { target is BudgetTarget.All || (target is BudgetTarget.Of && it.category == target.category.name) }
        .groupBy({ it.date }, { it.total })
        .mapValues { (_, totals) -> totals.sum() }

/** 1日予算の設定。since は数え始める日（設定・変更した日、または期間の初日）の epochDay。 */
data class DailyBudgetSetting(val amount: Long, val since: Long)

/**
 * 1日の予算を保存するときの数え始めの日（epochDay）。
 * - 「今月の初日から」：期間の初日（それより前の日の支出も繰り越しに入る）
 * - 「今日から」：金額を変えたとき・初めて設定したとき・「今月の初日から」から切り替えたときは今日。
 *   金額も数え始めも変えないときは、これまでの日のまま（繰り越しを消さない）
 */
fun dailySince(
    newAmount: Long,
    current: DailyBudgetSetting?,
    fromPeriodStart: Boolean,
    today: LocalDate,
    periodStart: LocalDate,
): Long = when {
    fromPeriodStart -> periodStart.toEpochDay()
    current == null || current.amount != newAmount -> today.toEpochDay()
    current.since == periodStart.toEpochDay() && periodStart < today -> today.toEpochDay()
    else -> current.since
}

/** 今日の予算の状況 */
data class DailyBudgetStatus(
    /** 設定した1日の予算 */
    val daily: Long,
    /** 前日までの余り（＋）・超過（−） */
    val carryover: Long,
    /** 今日の予算 = daily + carryover（マイナスもありうる） */
    val todayBudget: Long,
    val spentToday: Long,
    /** 今日の予算の振替の差引（todayBudget に含まれる。表示用） */
    val transfer: Long = 0,
    /** 昨日の終わりの残り（= 繰り越し）。今日が起算日なら null（回復の演出の始まり） */
    val yesterdayRemaining: Long? = null,
) {
    val remaining: Long get() = todayBudget - spentToday

    /**
     * 回復の再生でたどる残りの金額：昨日の終わり → 今朝（日付が変わって回復） → 今。
     * 今日が起算日なら 0 から始める。
     */
    val replayPath: List<Long>
        get() = listOf(yesterdayRemaining ?: 0L, todayBudget, remaining)

    /** 使用率。今日の予算が0以下なら使い切り扱い(1.0) */
    val ratio: Float
        get() = if (todayBudget > 0) spentToday.toFloat() / todayBudget else 1f
}

/**
 * 固定額＋繰り越しで今日の予算を計算する。
 *
 * 繰り越し = Σ(日予算 ＋ その日の振替 − その日の支出)  対象: 設定日（金額を設定・変更した日） 〜 昨日
 * 今日の予算 = 日予算 ＋ 繰り越し ＋ 今日の振替
 *
 * 月（期間）の開始日ではリセットしない。月をまたいでも余り・超過は続く。
 *
 * @param spentByDay epochDay → その日の支出合計
 * @param transferByDay epochDay → その日の予算の振替の差引（受け取り − 渡した額）
 * @return 日予算が未設定(0以下)なら null
 */
fun computeDailyBudget(
    daily: Long,
    since: LocalDate,
    today: LocalDate,
    spentByDay: Map<Long, Long>,
    transferByDay: Map<Long, Long> = emptyMap(),
): DailyBudgetStatus? {
    if (daily <= 0) return null
    val start = since.toEpochDay()
    val end = today.toEpochDay()
    var carryover = 0L
    for (day in start until end) {
        carryover += daily + (transferByDay[day] ?: 0L) - (spentByDay[day] ?: 0L)
    }
    val transferToday = transferByDay[end] ?: 0L
    return DailyBudgetStatus(
        daily = daily,
        carryover = carryover,
        todayBudget = daily + carryover + transferToday,
        spentToday = spentByDay[end] ?: 0L,
        transfer = transferToday,
        // 昨日の終わりの残りは、そのまま今日への繰り越しになる
        yesterdayRemaining = if (start < end) carryover else null,
    )
}

/**
 * 対象 [target] に効く日予算の振替（日ごとの差引）。全体と、日予算が設定されていないカテゴリとの振替は無視する。
 */
fun dailyTransfersFor(
    target: BudgetTarget,
    settings: Map<BudgetTarget, DailyBudgetSetting>,
    transfers: List<BudgetTransfer>,
): Map<Long, Long> {
    if (target !is BudgetTarget.Of || transfers.isEmpty()) return emptyMap()
    val keys = settings.keys.filterIsInstance<BudgetTarget.Of>().map { it.category.key }.toSet()
    return dailyTransferDelta(transfers.filter { it.from in keys && it.to in keys }, target.category.key)
}

/**
 * 繰り越しの計算に要る支出の読み込み開始日：設定済みの日予算の設定日のうち一番古い日。
 * 日予算が無ければ今日。
 */
fun carryoverStart(settings: Map<BudgetTarget, DailyBudgetSetting>, today: LocalDate): LocalDate =
    settings.values.minOfOrNull { it.since }?.let { LocalDate.ofEpochDay(it) }?.takeIf { it.isBefore(today) } ?: today

/** 対象ごとの今日の状況 */
data class TargetStatus(val target: BudgetTarget, val status: DailyBudgetStatus)

/** 設定済みの全対象について今日の状況を計算する（並び：全体 → カテゴリ） */
fun computeTodayStatuses(
    settings: Map<BudgetTarget, DailyBudgetSetting>,
    spent: List<DayCategoryTotal>,
    today: LocalDate,
    transfers: List<BudgetTransfer> = emptyList(),
): List<TargetStatus> =
    BudgetTarget.entries.mapNotNull { target ->
        val setting = settings[target] ?: return@mapNotNull null
        computeDailyBudget(
            setting.amount, LocalDate.ofEpochDay(setting.since), today, spent.spentByDay(target),
            dailyTransfersFor(target, settings, transfers),
        )?.let { TargetStatus(target, it) }
    }
