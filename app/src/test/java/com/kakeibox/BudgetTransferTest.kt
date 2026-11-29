package com.kakeibox

import com.kakeibox.data.BudgetKind
import com.kakeibox.data.BudgetTarget
import com.kakeibox.data.DailyBudgetSetting
import com.kakeibox.data.computeTodayStatuses
import java.time.LocalDate
import com.kakeibox.data.BudgetTransfer
import com.kakeibox.data.Category
import com.kakeibox.data.DayCategoryTotal
import com.kakeibox.data.PlainBudgetStatus
import com.kakeibox.data.effectiveMonthly
import com.kakeibox.data.monthlyStatusesWithTransfers
import com.kakeibox.data.parseBudgetTransfers
import com.kakeibox.data.suggestTransfer
import com.kakeibox.data.toJson
import com.kakeibox.data.transferSources
import com.kakeibox.data.transferSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BudgetTransferTest {
    private val food = BudgetTarget.Of(Category.FOOD)
    private val hobby = BudgetTarget.Of(Category.HOBBY)
    private val daily = BudgetTarget.Of(Category.DAILY)
    private val p1 = 20_000L
    private val p2 = 20_030L
    private val budgets = mapOf(BudgetTarget.All to 100_000L, food to 40_000L, hobby to 15_000L, daily to 10_000L)

    private fun t(id: Long, from: Category, to: Category, amount: Long, period: Long = p1) =
        BudgetTransfer(id, period, from.key, to.key, amount, 0)

    @Test
    fun effective_movesBetweenCategories_totalUnchanged() {
        val eff = effectiveMonthly(budgets, listOf(t(1, Category.HOBBY, Category.FOOD, 5_000)), p1)
        assertEquals(45_000L, eff[food])
        assertEquals(10_000L, eff[hobby])
        assertEquals(10_000L, eff[daily])
        assertEquals(100_000L, eff[BudgetTarget.All])
    }

    @Test
    fun effective_ignoresOtherPeriodsAndUnknownCategories() {
        val eff = effectiveMonthly(
            budgets,
            listOf(
                t(1, Category.HOBBY, Category.FOOD, 5_000, period = p2), // 別の期間
                t(2, Category.MEDICAL, Category.FOOD, 3_000),           // 月予算のないカテゴリから
                t(3, Category.FOOD, Category.FOOD, 1_000),              // 同じカテゴリ
            ),
            p1,
        )
        assertEquals(budgets, eff)
    }

    @Test
    fun statuses_carryTransferDelta() {
        val spent = listOf(DayCategoryTotal(p1, Category.FOOD.key, 43_000), DayCategoryTotal(p1, Category.HOBBY.key, 2_000))
        val st = monthlyStatusesWithTransfers(budgets, listOf(t(1, Category.HOBBY, Category.FOOD, 5_000)), p1, spent)
        val f = st.first { it.target == food }
        assertEquals(45_000L, f.budget)
        assertEquals(5_000L, f.transfer)
        assertEquals(2_000L, f.remaining)
        assertEquals(-5_000L, st.first { it.target == hobby }.transfer)
        assertEquals(0L, st.first { it.target == BudgetTarget.All }.transfer)
    }

    private fun status(target: BudgetTarget, budget: Long, spent: Long) = PlainBudgetStatus(target, budget, spent)

    @Test
    fun suggest_overspentFromLargestRemaining() {
        val st = listOf(
            status(BudgetTarget.All, 100_000, 60_000),
            status(food, 40_000, 46_000),   // 6,000 超過
            status(hobby, 15_000, 11_000),  // 残り 4,000
            status(daily, 10_000, 2_000),   // 残り 8,000
        )
        assertEquals(listOf(daily, hobby), transferSources(st).map { it.target })
        val s = suggestTransfer(st)!!
        assertEquals(food, s.to)
        assertEquals(daily, s.from)
        assertEquals(6_000L, s.amount)
    }

    @Test
    fun suggest_amountLimitedByRemaining_andNullWithoutSource() {
        val st = listOf(status(food, 40_000, 50_000), status(hobby, 15_000, 12_000))
        assertEquals(3_000L, suggestTransfer(st)!!.amount)
        assertNull(suggestTransfer(listOf(status(food, 40_000, 50_000), status(hobby, 15_000, 15_000))))
    }

    @Test
    fun summary_countsReceivedAndGiven() {
        val list = listOf(
            t(1, Category.HOBBY, Category.FOOD, 5_000),
            t(2, Category.DAILY, Category.FOOD, 2_000, period = p2),
            t(3, Category.FOOD, Category.HOBBY, 1_000, period = p2),
            t(4, Category.DAILY, Category.FOOD, 9_999, period = 10_000), // 古い
        )
        val s = transferSummary(list, sinceEpochDay = p1)
        val f = s.first()
        assertEquals(Category.FOOD.key, f.categoryKey)
        assertEquals(7_000L, f.received)
        assertEquals(2, f.receivedCount)
        assertEquals(1_000L, f.given)
        val h = s.first { it.categoryKey == Category.HOBBY.key }
        assertEquals(1_000L, h.received)
        assertEquals(5_000L, h.given)
    }

    @Test
    fun json_roundTrip() {
        val list = listOf(t(1, Category.HOBBY, Category.FOOD, 5_000), t(2, Category.DAILY, Category.FOOD, 1, period = p2))
        assertEquals(list, parseBudgetTransfers(list.toJson()))
        assertEquals(emptyList<BudgetTransfer>(), parseBudgetTransfers("broken"))
        assertEquals(emptyList<BudgetTransfer>(), parseBudgetTransfers(null))
    }

    // ---- 日予算の振替 ----
    private val today = LocalDate.of(2026, 11, 29)
    private val monthStart = LocalDate.of(2026, 11, 1)
    private fun day(d: Int) = LocalDate.of(2026, 11, d).toEpochDay()
    private fun dt(id: Long, from: Category, to: Category, amount: Long, d: Int) =
        BudgetTransfer(id, day(d), from.key, to.key, amount, 0, BudgetKind.DAILY)
    private val dailySettings = mapOf(
        BudgetTarget.All to DailyBudgetSetting(3_000, day(1)),
        food to DailyBudgetSetting(1_000, day(1)),
        hobby to DailyBudgetSetting(1_000, day(1)),
    )
    private fun statusOf(list: List<com.kakeibox.data.TargetStatus>, t: BudgetTarget) = list.first { it.target == t }.status

    @Test
    fun daily_todayTransferChangesTodayBudget() {
        val st = computeTodayStatuses(dailySettings, emptyList(), today, monthStart, listOf(dt(1, Category.HOBBY, Category.FOOD, 500, 29)))
        val f = statusOf(st, food)
        val h = statusOf(st, hobby)
        // 28日分の繰り越し（1,000×28）＋今日の 1,000 ± 500
        assertEquals(28_000L + 1_000 + 500, f.todayBudget)
        assertEquals(500L, f.transfer)
        assertEquals(28_000L + 1_000 - 500, h.todayBudget)
        assertEquals(-500L, h.transfer)
        // 全体は変わらない
        assertEquals(3_000L * 29, statusOf(st, BudgetTarget.All).todayBudget)
    }

    @Test
    fun daily_pastTransferFlowsIntoCarryover() {
        val st = computeTodayStatuses(dailySettings, emptyList(), today, monthStart, listOf(dt(1, Category.HOBBY, Category.FOOD, 500, 10)))
        assertEquals(28_000L + 500, statusOf(st, food).carryover)
        assertEquals(28_000L - 500, statusOf(st, hobby).carryover)
        assertEquals(0L, statusOf(st, food).transfer)
    }

    @Test
    fun daily_ignoresBeforeSince_unknownCategory_andMonthly() {
        val settings = dailySettings + (food to DailyBudgetSetting(1_000, day(20)))
        val st = computeTodayStatuses(
            settings, emptyList(), today, monthStart,
            listOf(
                dt(1, Category.HOBBY, Category.FOOD, 500, 15),    // 食費の起算日（20日）より前
                dt(2, Category.MEDICAL, Category.FOOD, 300, 29),  // 日予算のないカテゴリから
                t(3, Category.HOBBY, Category.FOOD, 700),         // 月予算の振替
            ),
        )
        assertEquals(9_000L + 1_000, statusOf(st, food).todayBudget)
        // 趣味側は15日の振替が効いている（起算日は1日）
        assertEquals(28_000L - 500 + 1_000, statusOf(st, hobby).todayBudget)
    }

    @Test
    fun monthly_ignoresDailyTransfers() {
        val eff = effectiveMonthly(budgets, listOf(dt(1, Category.HOBBY, Category.FOOD, 5_000, 29)), p1)
        assertEquals(budgets, eff)
    }

    @Test
    fun json_oldDataWithoutKindIsMonthly_andDailyRoundTrips() {
        val old = parseBudgetTransfers("""[{"id":1,"period":20000,"from":"HOBBY","to":"FOOD","amount":5000,"at":0}]""")
        assertEquals(BudgetKind.MONTHLY, old.single().kind)
        val list = listOf(dt(2, Category.HOBBY, Category.FOOD, 500, 29))
        assertEquals(list, parseBudgetTransfers(list.toJson()))
    }
}
