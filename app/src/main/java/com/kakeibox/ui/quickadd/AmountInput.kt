package com.kakeibox.ui.quickadd

/** 数字キーパッドのキー */
sealed interface AmountKey {
    data class Digit(val value: Int) : AmountKey {
        init { require(value in 0..9) }
    }
    /** 税抜きの金額を税込みにする（[percent] は税率） */
    data class Tax(val percent: Int) : AmountKey
    data object Backspace : AmountKey
}

/** 入力できる最大桁数（¥9,999,999,999 まで） */
const val MAX_AMOUNT_DIGITS = 10

/** 消費税率：標準（タップ）と軽減税率（長押し） */
const val TAX_STANDARD = 10
const val TAX_REDUCED = 8

/** 税抜き → 税込み（1円未満は切り捨て） */
fun withTax(amount: Long, percent: Int): Long = amount * (100 + percent) / 100

/**
 * キー入力を反映した金額文字列を返す。
 * - 先頭の0は入力しない（空のまま）
 * - 桁数上限を超える入力は無視
 * - 「+税」は入力中の金額を税込みに置き換える（未入力なら何もしない）
 */
fun applyKey(current: String, key: AmountKey): String {
    val append = when (key) {
        AmountKey.Backspace -> return current.dropLast(1)
        is AmountKey.Tax -> {
            val value = current.toLongOrNull() ?: return current
            val taxed = withTax(value, key.percent).toString()
            return if (taxed.length > MAX_AMOUNT_DIGITS) current else taxed
        }
        is AmountKey.Digit -> key.value.toString()
    }
    if (current.isEmpty() && append.startsWith("0")) return current
    val next = current + append
    return if (next.length > MAX_AMOUNT_DIGITS) current else next
}
