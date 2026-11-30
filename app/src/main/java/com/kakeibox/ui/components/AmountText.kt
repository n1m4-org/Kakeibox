package com.kakeibox.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import com.kakeibox.data.TxType
import com.kakeibox.ui.signedYen
import com.kakeibox.ui.theme.ExpenseColor
import com.kakeibox.ui.theme.IncomeColor
import com.kakeibox.ui.yen

/** 桁がそろう数字（等幅の数字）。金額を縦に並べたときに位置がそろう */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * 金額の表示をそろえる部品。
 * - type が支出なら「-¥」赤、収入なら「+¥」緑
 * - type が null なら符号付きの収支（マイナスは赤）
 * どれも等幅の数字で右寄せ。
 */
@Composable
fun AmountText(
    amount: Long,
    type: TxType?,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color? = null,
) {
    val text = when (type) {
        TxType.EXPENSE -> "-" + yen(amount)
        TxType.INCOME -> "+" + yen(amount)
        null -> signedYen(amount)
    }
    val c = color ?: when (type) {
        TxType.EXPENSE -> ExpenseColor
        TxType.INCOME -> IncomeColor
        null -> if (amount < 0) ExpenseColor else LocalTextStyle.current.color.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.onSurface
    }
    Text(text, style = style.tabular(), color = c, textAlign = TextAlign.End, maxLines = 1, modifier = modifier)
}
