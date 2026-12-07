package com.kakeibox

import com.kakeibox.ui.quickadd.AmountKey
import com.kakeibox.ui.quickadd.MAX_AMOUNT_DIGITS
import com.kakeibox.ui.quickadd.TAX_REDUCED
import com.kakeibox.ui.quickadd.TAX_STANDARD
import com.kakeibox.ui.quickadd.withTax
import com.kakeibox.ui.quickadd.applyKey
import org.junit.Assert.assertEquals
import org.junit.Test

class AmountInputTest {
    private fun type(vararg keys: AmountKey) = keys.fold("") { acc, k -> applyKey(acc, k) }
    private fun d(n: Int) = AmountKey.Digit(n)

    @Test
    fun digitsAppend() = assertEquals("1280", type(d(1), d(2), d(8), d(0)))

    @Test
    fun leadingZeroIgnored() {
        assertEquals("", type(d(0)))
        assertEquals("5", type(d(0), d(0), d(5)))
    }

    @Test
    fun taxStandardAndReduced() {
        assertEquals("1100", type(d(1), d(0), d(0), d(0), AmountKey.Tax(TAX_STANDARD)))
        assertEquals("1080", type(d(1), d(0), d(0), d(0), AmountKey.Tax(TAX_REDUCED)))
        // 1円未満は切り捨て：298 × 1.08 = 321.84
        assertEquals("321", type(d(2), d(9), d(8), AmountKey.Tax(TAX_REDUCED)))
        assertEquals(327L, withTax(298, TAX_STANDARD))
    }

    @Test
    fun taxOnEmptyDoesNothing() = assertEquals("", type(AmountKey.Tax(TAX_STANDARD)))

    @Test
    fun backspaceRemovesLastDigit() {
        assertEquals("12", type(d(1), d(2), d(3), AmountKey.Backspace))
        assertEquals("", type(AmountKey.Backspace))
    }

    @Test
    fun maxDigitsEnforced() {
        val full = "9".repeat(MAX_AMOUNT_DIGITS)
        assertEquals(full, applyKey(full, d(1)))
        val almost = "9".repeat(MAX_AMOUNT_DIGITS - 1)
        // 税込みで桁があふれるときはそのまま
        assertEquals(full, applyKey(full, AmountKey.Tax(TAX_STANDARD)))
        assertEquals(almost + "0", applyKey(almost, d(0)))
    }
}
