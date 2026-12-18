package com.kakeibox

import com.kakeibox.data.DailyBudgetSetting
import com.kakeibox.data.computeDailyBudget
import com.kakeibox.data.dailySince
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class DailySinceTest {
    private val today = LocalDate.of(2026, 12, 18)
    private val periodStart = LocalDate.of(2026, 12, 1)
    private fun day(d: Int) = LocalDate.of(2026, 12, d).toEpochDay()

    @Test
    fun newBudgetFromToday() = assertEquals(day(18), dailySince(1_000, null, false, today, periodStart))

    @Test
    fun newBudgetFromPeriodStart() = assertEquals(day(1), dailySince(1_000, null, true, today, periodStart))

    @Test
    fun unchangedKeepsSince() {
        val cur = DailyBudgetSetting(1_000, day(10))
        assertEquals(day(10), dailySince(1_000, cur, false, today, periodStart))
    }

    @Test
    fun amountChangeRestartsToday() {
        val cur = DailyBudgetSetting(1_000, day(10))
        assertEquals(day(18), dailySince(1_200, cur, false, today, periodStart))
    }

    @Test
    fun switchFromPeriodStartToToday() {
        val cur = DailyBudgetSetting(1_000, day(1))
        assertEquals(day(18), dailySince(1_000, cur, false, today, periodStart))
    }

    @Test
    fun pastSpendingCountsFromPeriodStart() {
        // 18日に ¥1,000/日を設定。1〜17日の支出 ¥8,000 → 繰り越し +¥9,000、今日の予算 ¥10,000
        val spent = mapOf(day(5) to 3_000L, day(12) to 5_000L)
        val s = computeDailyBudget(1_000, LocalDate.ofEpochDay(dailySince(1_000, null, true, today, periodStart)), today, spent)!!
        assertEquals(9_000L, s.carryover)
        assertEquals(10_000L, s.todayBudget)
    }
}
