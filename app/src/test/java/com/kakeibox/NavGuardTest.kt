package com.kakeibox

import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavGuardTest {
    @Test
    fun onlyResumedScreenNavigates() {
        assertTrue(canNavigate(Lifecycle.State.RESUMED))
        // 切り替えのアニメーション中（STARTED）や閉じた後は受け付けない
        assertFalse(canNavigate(Lifecycle.State.STARTED))
        assertFalse(canNavigate(Lifecycle.State.CREATED))
        assertFalse(canNavigate(null))
    }
}
