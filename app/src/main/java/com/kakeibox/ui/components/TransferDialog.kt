package com.kakeibox.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kakeibox.data.BudgetKind
import com.kakeibox.data.BudgetTarget
import com.kakeibox.data.Category
import com.kakeibox.data.PlainBudgetStatus
import com.kakeibox.data.suggestTransfer
import com.kakeibox.data.transferSources
import com.kakeibox.data.transferTargets
import com.kakeibox.ui.theme.ExpenseColor
import com.kakeibox.ui.yen

/**
 * 予算の振替：余っているカテゴリ（振替元）から、足りないカテゴリ（振替先）へ予算を回す。
 * 初期値は「一番超過しているカテゴリへ、一番余っているカテゴリから、超過額」。
 *
 * @param kind 日予算（今日の予算）か月予算か。説明文が変わる
 * @param statuses 対象ごとの予算と支出（日予算は budget = 今日の予算、spent = 今日の支出）
 */
@Composable
fun TransferDialog(
    kind: BudgetKind,
    statuses: List<PlainBudgetStatus>,
    onConfirm: (from: Category, to: Category, amount: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val suggestion = remember(statuses) { suggestTransfer(statuses) }
    // Category は状態保存できないので key で持つ
    var toKey by rememberSaveable { mutableStateOf(suggestion?.to?.category?.key) }
    var fromKey by rememberSaveable { mutableStateOf(suggestion?.from?.category?.key) }
    var amountText by rememberSaveable { mutableStateOf(suggestion?.amount?.takeIf { it > 0 }?.toString() ?: "") }

    val targets = transferTargets(statuses)
    val to = targets.firstOrNull { it.target.key == toKey }
    val sources = transferSources(statuses).filter { it.target != to?.target }
    val from = sources.firstOrNull { it.target.key == fromKey }
    val amount = amountText.toLongOrNull() ?: 0L
    val max = from?.remaining ?: 0L
    val valid = to != null && from != null && amount in 1..max

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("予算を振り替える") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (kind == BudgetKind.DAILY) {
                        "今日の予算を、余っているカテゴリから足りないカテゴリへ回します。回した分は明日以降の繰り越しにも反映されます（全体の予算は変わりません）。"
                    } else {
                        "今月だけ、余っているカテゴリの予算を足りないカテゴリへ回します（全体の予算は変わりません）。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
                Text("振替先", style = MaterialTheme.typography.labelLarge)
                StatusSelect(to, targets, empty = "月予算のあるカテゴリがありません") { toKey = it.target.key }
                Icon(Icons.Outlined.ArrowDownward, null, modifier = Modifier.align(Alignment.CenterHorizontally).padding(0.dp))
                Text("振替元（残りがあるカテゴリ）", style = MaterialTheme.typography.labelLarge)
                StatusSelect(from, sources, empty = "残りのあるカテゴリがありません") { fromKey = it.target.key }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { v -> amountText = v.filter(Char::isDigit).trimStart('0').take(9) },
                    label = { Text("金額") },
                    prefix = { Text("¥") },
                    singleLine = true,
                    isError = amount > max,
                    supportingText = { if (from != null) Text("最大 ${yen(max)}（振替元の残り）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val f = (from?.target as? BudgetTarget.Of)?.category
                    val t = (to?.target as? BudgetTarget.Of)?.category
                    if (f != null && t != null && valid) onConfirm(f, t, amount)
                },
                enabled = valid,
            ) { Text("振り替える") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル") } },
    )
}

/** カテゴリの選択（タップで一覧）。行には残り／超過を表示 */
@Composable
private fun StatusSelect(
    selected: PlainBudgetStatus?,
    options: List<PlainBudgetStatus>,
    empty: String,
    onSelect: (PlainBudgetStatus) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .clickable(enabled = options.isNotEmpty()) { open = true }
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected == null) {
                Text(if (options.isEmpty()) empty else "選んでください", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            } else {
                StatusLabel(selected, Modifier.weight(1f))
            }
            if (options.isNotEmpty()) Icon(Icons.Outlined.ExpandMore, "選ぶ")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { st ->
                DropdownMenuItem(text = { StatusLabel(st) }, onClick = { onSelect(st); open = false })
            }
        }
    }
}

@Composable
private fun StatusLabel(st: PlainBudgetStatus, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        TargetBadge(st.target, size = 28.dp)
        Spacer(Modifier.width(8.dp))
        Text(st.target.label, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(12.dp))
        Text(
            if (st.remaining < 0) "${yen(-st.remaining)} 超過" else "残り ${yen(st.remaining)}",
            style = MaterialTheme.typography.bodySmall,
            color = if (st.remaining < 0) ExpenseColor else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
