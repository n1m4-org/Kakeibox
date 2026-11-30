package com.kakeibox.ui.screens

import com.kakeibox.ui.theme.AcrylicPanel
import com.kakeibox.ui.components.SkeletonReport
import androidx.compose.material.icons.outlined.PieChart
import com.kakeibox.ui.components.EmptyState
import androidx.compose.material3.LocalTextStyle
import com.kakeibox.ui.components.tabular
import com.kakeibox.ui.components.SectionHeader
import com.kakeibox.ui.theme.innerCardColors
import com.kakeibox.ui.theme.panelPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kakeibox.data.BudgetTarget
import com.kakeibox.data.CategoryTotal
import com.kakeibox.data.Change
import com.kakeibox.data.MonthSummary
import com.kakeibox.data.PeriodTotal
import com.kakeibox.data.TxType
import com.kakeibox.data.Category
import com.kakeibox.data.TransferStats
import com.kakeibox.data.YearReport
import com.kakeibox.data.categoryChanges
import com.kakeibox.ui.MainViewModel
import com.kakeibox.ui.components.BudgetProgress
import com.kakeibox.ui.components.CategoryBadge
import com.kakeibox.ui.components.DonutChart
import com.kakeibox.ui.components.MonthSelector
import com.kakeibox.ui.components.TrendChart
import com.kakeibox.ui.components.axisLabel
import com.kakeibox.ui.components.changeLabel
import com.kakeibox.ui.icon
import com.kakeibox.ui.signedYen
import com.kakeibox.ui.theme.ExpenseColor
import com.kakeibox.ui.theme.IncomeColor
import com.kakeibox.ui.yen
import java.time.LocalDate

private enum class ReportMode(val label: String) { MONTH("月"), YEAR("年") }

@Composable
fun ReportScreen(vm: MainViewModel, contentPadding: PaddingValues, onAdd: () -> Unit = {}) {
    var mode by rememberSaveable { mutableStateOf(ReportMode.MONTH) }
    var type by rememberSaveable { mutableStateOf(TxType.EXPENSE) }
    val period by vm.period.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val previous by vm.previousSummary.collectAsStateWithLifecycle()
    val trend by vm.trend.collectAsStateWithLifecycle()
    val monthlyBudgets by vm.monthlyBudget.collectAsStateWithLifecycle()
    val yearReport by vm.yearReport.collectAsStateWithLifecycle()
    val transferStats by vm.transferStats.collectAsStateWithLifecycle()
    val loaded by vm.periodLoaded.collectAsStateWithLifecycle()

    AcrylicPanel(Modifier.padding(contentPadding).panelPadding()) {
        LazyColumn(Modifier.fillMaxSize()) {
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                ReportMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = mode == m,
                        onClick = { mode = m },
                        shape = SegmentedButtonDefaults.itemShape(i, ReportMode.entries.size),
                    ) { Text(m.label) }
                }
            }
        }
        when (mode) {
            ReportMode.MONTH -> {
                item { MonthSelector(period, vm::prevMonth, vm::nextMonth, vm::thisMonth) }
                // 読み込み中はドーナツと行の形だけ
                if (loaded) {
                    monthReport(summary, previous, trend, type, { type = it }, monthlyBudgets, transferStats, onAdd)
                } else {
                    item { SkeletonReport() }
                }
            }
            ReportMode.YEAR -> {
                item {
                    YearSelector(yearReport?.year ?: LocalDate.now().year, { vm.changeYear(-1) }, { vm.changeYear(1) }, vm::thisYear)
                }
                val report = yearReport
                if (report != null) yearReport(report, type, { t -> type = t }) else item { SkeletonReport() }
            }
        }
    }
    }
}

/** 月のレポート：内訳・前月比・支払い方法・推移 */
internal fun LazyListScope.monthReport(
    summary: MonthSummary,
    previous: MonthSummary,
    trend: List<PeriodTotal>,
    type: TxType,
    onType: (TxType) -> Unit,
    monthlyBudgets: Map<BudgetTarget, Long>,
    transferStats: List<TransferStats> = emptyList(),
    onAdd: () -> Unit = {},
) {
    val items = if (type == TxType.EXPENSE) summary.expenseByCategory else summary.incomeByCategory
    val prevItems = if (type == TxType.EXPENSE) previous.expenseByCategory else previous.incomeByCategory
    val total = if (type == TxType.EXPENSE) summary.expense else summary.income
    val prevTotal = if (type == TxType.EXPENSE) previous.expense else previous.income
    val changes = categoryChanges(items, prevItems)

    item {
        TypeToggle(type, onChange = onType, modifier = Modifier.padding(horizontal = 16.dp))
        Spacer(Modifier.height(16.dp))
    }
    item {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { DonutChart(items, total) }
        val change = Change(total, prevTotal)
        Text(
            "前月比 ${changeLabel(change.diff, change.rate)}",
            style = MaterialTheme.typography.bodyMedium,
            color = changeColor(type, change.diff),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
        )
    }
    if (items.isEmpty()) {
        item {
            EmptyState(
                Icons.Outlined.PieChart,
                if (type == TxType.EXPENSE) "この月の支出はまだありません" else "この月の収入はまだありません",
                message = "記録すると、ここにカテゴリ別の内訳が出ます。",
                actionLabel = "支出を記録する",
                onAction = onAdd,
            )
        }
    }
    items(items, key = { "cat_" + it.category.name }) { ct ->
        val ch = changes[ct.category]
        CategoryRow(
            ct,
            sub = ch?.let { "前月比 ${changeLabel(it.diff, it.rate)}" },
            subColor = ch?.let { changeColor(type, it.diff) },
            budget = monthlyBudgets[BudgetTarget.Of(ct.category)]?.takeIf { type == TxType.EXPENSE },
        )
    }
    // 今月はゼロだが前月はあったカテゴリ
    val gone = changes.filter { (c, ch) -> ch.current == 0L && ch.previous > 0 && c.type == type }
    if (gone.isNotEmpty()) {
        item {
            Text(
                "今月はなし：" + gone.entries.joinToString("、") { (c, ch) -> "${c.label}（前月 ${yen(ch.previous)}）" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
    if (type == TxType.EXPENSE && summary.expenseByPayment.isNotEmpty()) {
        item { SectionHeader("支払い方法別") }
        items(summary.expenseByPayment, key = { "pay_" + it.first.name }) { (method, sum) ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(method.icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(method.label, Modifier.weight(1f))
                Text(
                    "%.1f%%".format(if (summary.expense > 0) sum * 100f / summary.expense else 0f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(yen(sum), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
    if (type == TxType.EXPENSE && transferStats.isNotEmpty()) {
        item { SectionHeader("予算の振替（直近6か月）") }
        items(transferStats, key = { "transfer_" + it.categoryKey }) { st -> TransferStatsRow(st) }
        if (transferStats.any { it.receivedCount >= REVIEW_TRANSFER_COUNT }) {
            item {
                Text(
                    "何度も受け取っているカテゴリは、月予算を見直してください。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
    if (trend.isNotEmpty()) {
        item { SectionHeader("推移（直近12か月）") }
        item {
            Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), colors = innerCardColors()) {
                TrendChart(trend, Modifier.padding(16.dp))
            }
        }
    }
}

/** この回数以上受け取っていたら、予算の見直しを勧める */
private const val REVIEW_TRANSFER_COUNT = 3

/** カテゴリごとの振替：受け取り・渡した額 */
@Composable
private fun TransferStatsRow(st: TransferStats) {
    val c = Category.fromName(st.categoryKey, TxType.EXPENSE)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryBadge(c, size = 32.dp)
        Text(c.label, Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            if (st.received > 0) {
                Text(
                    "受け取り ${yen(st.received)}（${st.receivedCount}回）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (st.receivedCount >= REVIEW_TRANSFER_COUNT) ExpenseColor else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (st.given > 0) {
                Text("渡した ${yen(st.given)}（${st.givenCount}回）", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** 年のレポート：合計・月平均・月別推移・カテゴリ内訳・月別一覧 */
internal fun LazyListScope.yearReport(report: YearReport, type: TxType, onType: (TxType) -> Unit) {
    val s = report.summary
    item {
        Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), colors = innerCardColors()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${report.year}年の収支", style = MaterialTheme.typography.labelLarge)
                Text(
                    signedYen(s.balance),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (s.balance < 0) ExpenseColor else MaterialTheme.colorScheme.onSurface,
                )
                Row {
                    Column(Modifier.weight(1f)) {
                        Text("収入", style = MaterialTheme.typography.labelMedium)
                        Text(yen(s.income), style = MaterialTheme.typography.titleMedium, color = IncomeColor)
                        Text("月平均 ${yen(report.averageIncome)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("支出", style = MaterialTheme.typography.labelMedium)
                        Text(yen(s.expense), style = MaterialTheme.typography.titleMedium, color = ExpenseColor)
                        Text("月平均 ${yen(report.averageExpense)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text(
                    "月平均は経過した${report.elapsedMonths}か月で計算",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    item { SectionHeader("月別の推移") }
    item {
        Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), colors = innerCardColors()) {
            TrendChart(report.months.take(report.elapsedMonths), Modifier.padding(16.dp))
        }
    }
    item {
        SectionHeader("カテゴリ別")
        TypeToggle(type, onChange = onType, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }
    val items = if (type == TxType.EXPENSE) s.expenseByCategory else s.incomeByCategory
    if (items.isEmpty()) {
        item { EmptyState(Icons.Outlined.PieChart, "この年の記録はまだありません") }
    }
    items(items, key = { "ycat_" + it.category.name }) { ct ->
        CategoryRow(ct, sub = "月平均 ${yen(ct.total / report.elapsedMonths)}", subColor = null, budget = null)
    }
    item { SectionHeader("月別一覧") }
    item {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            listOf("月", "収入", "支出", "収支").forEachIndexed { i, h ->
                Text(
                    h,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                    modifier = Modifier.weight(if (i == 0) 0.8f else 1f),
                )
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
    }
    items(report.months, key = { "ym_" + it.period.start }) { m ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(m.period.axisLabel(), modifier = Modifier.weight(0.8f))
            // 金額は等幅の数字で桁をそろえる
            Text(yen(m.income), color = IncomeColor, style = LocalTextStyle.current.tabular(), textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Text(yen(m.expense), color = ExpenseColor, style = LocalTextStyle.current.tabular(), textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Text(
                signedYen(m.balance),
                style = LocalTextStyle.current.tabular(),
                fontWeight = FontWeight.Bold,
                color = if (m.balance < 0) ExpenseColor else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CategoryRow(ct: CategoryTotal, sub: String?, subColor: Color?, budget: Long?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(6.dp, 28.dp).background(Color(ct.category.color), CircleShape))
            CategoryBadge(ct.category, size = 32.dp)
            Column(Modifier.weight(1f)) {
                Text(ct.category.label)
                if (sub != null) {
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = subColor ?: MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("%.1f%%".format(ct.ratio * 100), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(yen(ct.total), style = MaterialTheme.typography.titleSmall)
        }
        // カテゴリの月予算があれば進捗を表示
        if (budget != null) {
            val ratio = ct.total.toFloat() / budget
            Column(Modifier.padding(start = 64.dp, top = 8.dp)) {
                BudgetProgress(ratio)
                Text(
                    "月予算 ${yen(budget)} の ${(ratio * 100).toInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 支出の増加・収入の減少は赤、それ以外は緑 */
@Composable
@ReadOnlyComposable
private fun changeColor(type: TxType, diff: Long): Color = when {
    diff == 0L -> Color.Gray
    (type == TxType.EXPENSE) == (diff > 0) -> ExpenseColor
    else -> IncomeColor
}


@Composable
private fun YearSelector(year: Int, onPrev: () -> Unit, onNext: () -> Unit, onToday: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        IconButton(onClick = onPrev) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "前の年") }
        TextButton(onClick = onToday) { Text("${year}年", style = MaterialTheme.typography.titleLarge) }
        IconButton(onClick = onNext) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "次の年") }
    }
}

@Composable
fun TypeToggle(type: TxType, onChange: (TxType) -> Unit, modifier: Modifier = Modifier) {
    val options = listOf(TxType.EXPENSE to "支出", TxType.INCOME to "収入")
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (t, label) ->
            SegmentedButton(
                selected = type == t,
                onClick = { onChange(t) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
            ) { Text(label) }
        }
    }
}
