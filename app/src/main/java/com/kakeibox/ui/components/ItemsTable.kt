package com.kakeibox.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kakeibox.ui.plusMinusYen
import com.kakeibox.ui.signedYen

/**
 * レシートの品目の表：品名と値段。
 * [amount] を渡すと、品目の合計と記録の金額との差（税・端数など）も出す。
 *
 * @param items 品名 to 値段（円。値引きはマイナス、0 は値段不明）
 */
@Composable
fun ItemsTable(items: List<Pair<String, Long>>, amount: Long? = null, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEach { (name, price) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(
                    if (price == 0L) "—" else signedYen(price),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = if (price < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
        // 値段の分かる品目があるときだけ合計を出す
        if (items.any { it.second != 0L }) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            val total = items.sumOf { it.second }
            SummaryRow("品目の合計", signedYen(total), bold = true)
            if (amount != null && amount != total) SummaryRow("税など", plusMinusYen(amount - total), color = sub)
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, bold: Boolean = false, color: androidx.compose.ui.graphics.Color? = null) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = color ?: MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.tabular(),
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = color ?: MaterialTheme.colorScheme.onSurface,
        )
    }
}
