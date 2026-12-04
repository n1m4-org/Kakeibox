package com.kakeibox

import com.kakeibox.data.computeDailyBudget
import com.kakeibox.ui.components.HpLevel
import com.kakeibox.ui.components.HpReplayPrefs
import com.kakeibox.ui.components.hpLevel
import com.kakeibox.ui.components.hpRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HpGaugeTest {
    @Test
    fun levelByRatio() {
        assertEquals(HpLevel.OK, hpLevel(1f))
        assertEquals(HpLevel.OK, hpLevel(0.2f))
        assertEquals(HpLevel.LOW, hpLevel(0.19f))
        assertEquals(HpLevel.EMPTY, hpLevel(0f))
    }

    @Test
    fun ratioIsClamped() {
        assertEquals(0.25f, hpRatio(1_000, 4_000), 1e-6f)
        assertEquals(0f, hpRatio(-500, 4_000), 1e-6f)
        assertEquals(1f, hpRatio(5_000, 4_000), 1e-6f)
        assertEquals(0f, hpRatio(100, 0), 1e-6f)
    }

    @Test
    fun replayPathAcrossMonth() {
        // 11/29 から 2,000/日。11/30 に 3,000 使った → 昨日の終わり 1,000 → 今朝 3,000 → 今日 500 使って 2,500
        val since = LocalDate.of(2026, 11, 29)
        val today = LocalDate.of(2026, 12, 1)
        val spent = mapOf(
            since.toEpochDay() to 1_000L,
            LocalDate.of(2026, 11, 30).toEpochDay() to 3_000L,
            today.toEpochDay() to 500L,
        )
        val s = computeDailyBudget(2_000, since, today, spent)!!
        assertEquals(0L, s.yesterdayRemaining)
        assertEquals(listOf(0L, 2_000L, 1_500L), s.replayPath)

        val s2 = computeDailyBudget(2_000, since, today, spent - since.toEpochDay())!!
        assertEquals(1_000L, s2.yesterdayRemaining)
        assertEquals(listOf(1_000L, 3_000L, 2_500L), s2.replayPath)
    }

    @Test
    fun firstDayStartsFromZero() {
        val today = LocalDate.of(2026, 12, 4)
        val s = computeDailyBudget(2_000, today, today, emptyMap())!!
        assertNull(s.yesterdayRemaining)
        assertEquals(listOf(0L, 2_000L, 2_000L), s.replayPath)
    }

    @Test
    fun autoReplayOncePerDay() {
        val today = LocalDate.of(2026, 12, 4)
        assertTrue(HpReplayPrefs.shouldReplay(null, today))
        assertTrue(HpReplayPrefs.shouldReplay("2026-12-03", today))
        assertFalse(HpReplayPrefs.shouldReplay("2026-12-04", today))
        assertTrue(HpReplayPrefs.shouldReplay("broken", today))
    }
}
