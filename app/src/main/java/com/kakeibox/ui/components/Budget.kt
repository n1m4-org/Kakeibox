package com.kakeibox.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import java.time.LocalDate
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kakeibox.ui.theme.ExpenseColor
import com.kakeibox.ui.theme.WarningColor

/** 予算の使用率バー（80%で黄、100%以上で赤） */
@Composable
fun BudgetProgress(ratio: Float, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { ratio.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(8.dp),
        color = when {
            ratio >= 1f -> ExpenseColor
            ratio >= 0.8f -> WarningColor
            else -> MaterialTheme.colorScheme.primary
        },
    )
}

/**
 * 予算額の入力ダイアログ。
 * @param preview 入力中の金額から補足表示（今月の予算など）を作る。0のときは呼ばれない。
 * @param periodStart 1日の予算のとき、数え始め（今日から／今月の初日から）を選ばせる。null なら出さない
 * @param onSave 金額と、「今月の初日から」を選んだか
 */
@Composable
fun BudgetDialog(
    title: String,
    current: Long,
    onDismiss: () -> Unit,
    onSave: (value: Long, fromPeriodStart: Boolean) -> Unit,
    description: String? = null,
    preview: ((Long) -> String)? = null,
    periodStart: LocalDate? = null,
    initialFromPeriodStart: Boolean = false,
) {
    var text by remember { mutableStateOf(if (current > 0) current.toString() else "") }
    var fromPeriodStart by remember { mutableStateOf(initialFromPeriodStart) }
    val value = text.toLongOrNull() ?: 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (description != null) {
                    Text(description, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter(Char::isDigit).trimStart('0').take(9) },
                    label = { Text("金額（円）・空欄で解除") },
                    prefix = { Text("¥") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                if (preview != null && value > 0) {
                    Text(preview(value), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
                if (periodStart != null && value > 0) {
                    Column(Modifier.selectableGroup()) {
                        Text("数え始め", style = MaterialTheme.typography.labelLarge)
                        StartOption("今日から", "これより前の支出は入りません", !fromPeriodStart) { fromPeriodStart = false }
                        StartOption(
                            "今月の初日（${periodStart.monthValue}/${periodStart.dayOfMonth}）から",
                            "その日からの支出と、使わなかった日の予算も繰り越しに入ります",
                            fromPeriodStart,
                        ) { fromPeriodStart = true }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(value, fromPeriodStart) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

/** 数え始めの選択肢（ラジオボタン・行全体をタップできる） */
@Composable
private fun StartOption(label: String, note: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onSelect).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 8.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
