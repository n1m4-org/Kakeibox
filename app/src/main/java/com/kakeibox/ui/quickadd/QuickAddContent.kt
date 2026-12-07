package com.kakeibox.ui.quickadd

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kakeibox.data.Category
import com.kakeibox.data.PaymentMethod
import com.kakeibox.data.Template
import androidx.compose.ui.graphics.Color
import com.kakeibox.ui.categoryConfig
import com.kakeibox.ui.icon
import com.kakeibox.data.TxType
import com.kakeibox.ui.components.CategoryBadge
import com.kakeibox.ui.theme.ExpenseColor
import com.kakeibox.ui.yen
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 支出のクイック入力。金額をキーパッドで入力し、カテゴリをタップした時点で保存する。
 * 日付は今日、種別は支出固定。日付・メモ・収入は [onDetail] から詳細入力へ。
 */
@Composable
fun QuickAddContent(
    defaultPayment: PaymentMethod,
    onSave: (amount: Long, category: Category, payment: PaymentMethod) -> Unit,
    onDetail: () -> Unit,
    modifier: Modifier = Modifier,
    templates: List<Template> = emptyList(),
    /** テンプレートのタップ。金額未設定のテンプレートにはキーパッドの金額を渡す */
    onTemplate: (template: Template, enteredAmount: Long) -> Unit = { _, _ -> },
    /** 選択済みのカテゴリ（カテゴリの「今日の予算」ウィジェットから開いたとき）。null ならカテゴリをタップして記録 */
    presetCategory: Category? = null,
) {
    var amount by rememberSaveable { mutableStateOf("") }
    // 「変更」で外せる（外すと従来どおりカテゴリ一覧から選ぶ）
    // Category は画面の状態保存（rememberSaveable）に入れられないので、key（文字列）で保存する
    var presetKey by rememberSaveable(presetCategory?.key) { mutableStateOf(presetCategory?.key) }
    val preset = presetKey?.let { Category.find(it) }
    var payment by rememberSaveable(defaultPayment) { mutableStateOf(defaultPayment) }
    var error by remember { mutableStateOf(false) }
    /** 「+税」を押した直後の案内（金額が空になったら出さない） */
    var taxNote by remember { mutableStateOf<String?>(null) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 見出しは折り返さない（支払い方法は金額の行へ）
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("今日の支出", style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
            TextButton(onClick = onDetail) {
                Text("詳細入力", maxLines = 1, softWrap = false)
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
            }
        }

        // 選択済みのカテゴリ
        preset?.let { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(c, size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Text(c.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                TextButton(onClick = { presetKey = null }) { Text("変更") }
            }
        }

        // 支払い方法（左）と金額（右）
        Row(verticalAlignment = Alignment.CenterVertically) {
            PaymentSelector(payment, onChange = { payment = it })
            Spacer(Modifier.width(12.dp))
            Text(
                text = yen(amount.toLongOrNull() ?: 0),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.End,
                maxLines = 1,
                color = if (error) ExpenseColor else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).offset { IntOffset(shake.value.roundToInt(), 0) },
            )
        }
        Text(
            when {
                error -> "金額を入力してください"
                taxNote != null && amount.isNotEmpty() -> taxNote!!
                preset != null -> "金額を入力して「記録」を押してください"
                else -> "金額を入力し、カテゴリをタップして記録"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (error) ExpenseColor else MaterialTheme.colorScheme.onSurfaceVariant,
        )

        fun requireAmount(): Long? {
            val value = amount.toLongOrNull() ?: 0
            if (value > 0) return value
            error = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch {
                shake.snapTo(32f)
                shake.animateTo(0f, spring(dampingRatio = 0.2f, stiffness = 1200f))
            }
            return null
        }

        // テンプレート（タップで即保存）。カテゴリ選択済みならそのカテゴリのものだけ
        val shownTemplates = preset?.let { c -> templates.filter { it.categoryEnum == c } } ?: templates
        if (shownTemplates.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                shownTemplates.forEach { t ->
                    SuggestionChip(
                        onClick = {
                            if (t.amount > 0) {
                                onTemplate(t, 0)
                            } else {
                                requireAmount()?.let { onTemplate(t, it); amount = "" }
                            }
                        },
                        icon = { Icon(t.categoryEnum.icon, null, Modifier.size(SuggestionChipDefaults.IconSize), tint = Color(t.categoryEnum.color)) },
                        label = { Text(if (t.amount > 0) "${t.name} ${yen(t.amount)}" else t.name) },
                    )
                }
            }
        }

        // カテゴリ（タップで即保存）。選択済みのときは出さない
        val expenseCategories = categoryConfig().visible(TxType.EXPENSE)
        if (preset == null) expenseCategories.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { c ->
                    CategoryCell(c, Modifier.weight(1f)) {
                        requireAmount()?.let { value ->
                            onSave(value, c, payment)
                            amount = ""
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        Keypad(
            onKey = { key ->
                if (key is AmountKey.Tax && amount.isEmpty()) {
                    error = true
                    return@Keypad
                }
                val before = amount
                amount = applyKey(amount, key)
                error = false
                taxNote = if (key is AmountKey.Tax && amount != before) "${yen(before.toLong())} に税 ${key.percent}% を加えました" else null
            },
            onClear = { amount = ""; taxNote = null },
        )
        preset?.let { c ->
            Button(
                onClick = { requireAmount()?.let { value -> onSave(value, c, payment); amount = "" } },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("${c.label}として記録") }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CategoryCell(category: Category, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(12.dp), modifier = modifier) {
        Column(
            Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CategoryBadge(category, size = 44.dp)
            Text(category.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Keypad(onKey: (AmountKey) -> Unit, onClear: () -> Unit) {
    val rows = listOf(
        listOf(AmountKey.Digit(7), AmountKey.Digit(8), AmountKey.Digit(9)),
        listOf(AmountKey.Digit(4), AmountKey.Digit(5), AmountKey.Digit(6)),
        listOf(AmountKey.Digit(1), AmountKey.Digit(2), AmountKey.Digit(3)),
        listOf(AmountKey.Tax(TAX_STANDARD), AmountKey.Digit(0), AmountKey.Backspace),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) {
                        Box(
                            Modifier.fillMaxSize().combinedClickable(
                                role = Role.Button,
                                onClick = { onKey(key) },
                                // ⌫ 長押しで全消去、+税 長押しで軽減税率
                                onLongClick = when (key) {
                                    AmountKey.Backspace -> onClear
                                    is AmountKey.Tax -> ({ onKey(AmountKey.Tax(TAX_REDUCED)) })
                                    else -> null
                                },
                                onClickLabel = if (key is AmountKey.Tax) "税込み（${TAX_STANDARD}%）にする" else null,
                                onLongClickLabel = when (key) {
                                    AmountKey.Backspace -> "全部消す"
                                    is AmountKey.Tax -> "軽減税率（${TAX_REDUCED}%）で税込みにする"
                                    else -> null
                                },
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            when (key) {
                                AmountKey.Backspace -> Icon(Icons.AutoMirrored.Outlined.Backspace, "1文字消す（長押しで全消去）")
                                is AmountKey.Tax -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("+税", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "長押しで${TAX_REDUCED}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                is AmountKey.Digit -> Text(key.value.toString(), style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 支払い方法の選択（タップでメニュー） */
@Composable
fun PaymentSelector(payment: PaymentMethod, onChange: (PaymentMethod) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        AssistChip(
            onClick = { expanded = true },
            // チップには短い名前（一覧のメニューは正式名）
            label = { Text(payment.shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(payment.icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            PaymentMethod.entries.forEach { p ->
                DropdownMenuItem(
                    text = { Text(p.label) },
                    leadingIcon = { Icon(p.icon, null) },
                    onClick = { onChange(p); expanded = false },
                )
            }
        }
    }
}
