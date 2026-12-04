package com.kakeibox.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import com.kakeibox.ui.components.SkeletonTransactionRow
import com.kakeibox.ui.components.SkeletonBudgetCard
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import com.kakeibox.ui.components.EmptyState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kakeibox.data.BudgetKind
import com.kakeibox.data.BudgetTarget
import com.kakeibox.ui.components.TransferDialog
import com.kakeibox.data.MonthSummary
import com.kakeibox.data.PaydayStatus
import com.kakeibox.data.PlainBudgetStatus
import com.kakeibox.data.TargetStatus
import com.kakeibox.data.TxType
import com.kakeibox.ui.MainViewModel
import com.kakeibox.ui.components.HpEffects
import com.kakeibox.ui.components.HpGauge
import com.kakeibox.ui.components.HpReplayPrefs
import com.kakeibox.ui.components.rememberHpState
import com.kakeibox.ui.components.MonthSelector
import com.kakeibox.ui.components.TargetBadge
import com.kakeibox.ui.components.TransactionRow
import com.kakeibox.ui.plusMinusYen
import com.kakeibox.ui.shortDayLabel
import com.kakeibox.ui.signedYen
import com.kakeibox.ui.theme.AcrylicCard
import com.kakeibox.ui.theme.ExpenseColor
import com.kakeibox.ui.theme.IncomeColor
import com.kakeibox.ui.yen

/** カード同士・画面端との間隔 */
private val CardPadding = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)

/** 予算タイルのカテゴリ（行）どうしの間隔 */
private val BUDGET_ROW_GAP = 20.dp

@Composable
fun HomeScreen(
    vm: MainViewModel,
    contentPadding: PaddingValues,
    onEdit: (Long) -> Unit,
    onOpenBudgets: (BudgetKind) -> Unit,
) {
    val period by vm.period.collectAsStateWithLifecycle()
    val currentPeriod by vm.currentPeriod.collectAsStateWithLifecycle()
    val list by vm.transactions.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val todayStatuses by vm.todayStatuses.collectAsStateWithLifecycle()
    val weeklyStatuses by vm.weeklyStatuses.collectAsStateWithLifecycle()
    val monthlyStatuses by vm.monthlyStatuses.collectAsStateWithLifecycle()
    val payday by vm.paydayStatus.collectAsStateWithLifecycle()
    val withItems by vm.txIdsWithItems.collectAsStateWithLifecycle()
    val loaded by vm.periodLoaded.collectAsStateWithLifecycle()

    val grouped = remember(list) { list.groupBy { it.date } }
    val isCurrent = period == currentPeriod
    // 振替ダイアログ（日予算＝今日の予算 か 月予算）
    var transferKind by rememberSaveable { mutableStateOf<BudgetKind?>(null) }
    transferKind?.let { kind ->
        TransferDialog(
            kind,
            if (kind == BudgetKind.DAILY) todayStatuses.map { it.asPlainStatus() } else monthlyStatuses,
            onConfirm = { from, to, amount -> vm.addTransfer(kind, from, to, amount); transferKind = null },
            onDismiss = { transferKind = null },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 4.dp,
            // 右下の2つのボタン（レシート・支出を追加）に最後の行が隠れないように
            bottom = contentPadding.calculateBottomPadding() + 152.dp,
        ),
    ) {
        // 毎日見る「今日の予算」を一番上に（今月を表示しているときだけ）
        if (isCurrent) {
            // 振替はカテゴリの日予算が2つ以上あるとき
            val canTransferToday = todayStatuses.count { it.target is BudgetTarget.Of } >= 2
            item {
                // 読み込み中は形だけのスケルトン
                if (!loaded) {
                    AcrylicCard(CardPadding) { SkeletonBudgetCard(rows = 2) }
                    return@item
                }
                TodayCard(
                    todayStatuses,
                    onTransfer = if (canTransferToday) ({ transferKind = BudgetKind.DAILY }) else null,
                ) { onOpenBudgets(BudgetKind.DAILY) }
            }
        }
        item {
            AcrylicCard(CardPadding) {
                MonthSelector(period, vm::prevMonth, vm::nextMonth, vm::thisMonth)
                SummaryContent(summary)
            }
        }
        if (isCurrent) {
            payday?.let { p -> item { PaydayCard(p) } }
            if (weeklyStatuses.isNotEmpty()) {
                item { PlainBudgetsCard("今週の予算", weeklyStatuses) { onOpenBudgets(BudgetKind.WEEKLY) } }
            }
        }
        if (monthlyStatuses.isNotEmpty()) {
            // 振替は今月だけ、カテゴリの月予算が2つ以上あるとき
            val canTransfer = isCurrent && monthlyStatuses.count { it.target is BudgetTarget.Of } >= 2
            item {
                PlainBudgetsCard(
                    if (isCurrent) "今月の予算" else "この月の予算",
                    monthlyStatuses,
                    onTransfer = if (canTransfer) ({ transferKind = BudgetKind.MONTHLY }) else null,
                ) { onOpenBudgets(BudgetKind.MONTHLY) }
            }
        }

        if (!loaded) {
            item {
                AcrylicCard(CardPadding) { repeat(3) { SkeletonTransactionRow() } }
            }
        } else if (list.isEmpty()) {
            item {
                AcrylicCard(CardPadding) {
                    // 次にすることが分かるように
                    EmptyState(
                        Icons.AutoMirrored.Outlined.ReceiptLong,
                        if (isCurrent) "記録はまだありません" else "この月の記録はありません",
                        message = if (isCurrent) "右下の「支出を追加」か「レシート」から記録できます。" else null,
                    )
                }
            }
        }

        // 日ごとに1枚のカード
        grouped.forEach { (day, txs) ->
            item(key = "d$day") {
                AcrylicCard(CardPadding) {
                    val dayTotal = txs.sumOf { if (it.type == TxType.INCOME) it.amount else -it.amount }
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
                        Text(txs.first().localDate.shortDayLabel(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        Text(
                            signedYen(dayTotal),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    txs.forEachIndexed { i, tx ->
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        TransactionRow(tx, onClick = { onEdit(tx.id) }, hasItems = tx.id in withItems)
                    }
                }
            }
        }
    }
}

/** 収支（大）と収入・支出 */
@Composable
private fun SummaryContent(summary: MonthSummary) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
        Text(
            signedYen(summary.balance),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = if (summary.balance < 0) ExpenseColor else MaterialTheme.colorScheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("収入 ${yen(summary.income)}", style = MaterialTheme.typography.bodyMedium, color = IncomeColor)
            Text("支出 ${yen(summary.expense)}", style = MaterialTheme.typography.bodyMedium, color = ExpenseColor)
        }
    }
}

/** 給料日までのカウントダウン（1行） */
@Composable
internal fun PaydayCard(status: PaydayStatus) {
    AcrylicCard(CardPadding) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Payments, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            if (status.daysLeft == 0) {
                Text("今日は給料日", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                return@Row
            }
            Text("給料日まで ", style = MaterialTheme.typography.bodyMedium)
            Text("${status.daysLeft}日", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            status.perDay?.let { perDay ->
                Text(
                    signedYen(perDay),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (perDay < 0) ExpenseColor else MaterialTheme.colorScheme.onSurface,
                )
                Text("/日", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** カードの見出し（タイトル＋予算の設定アイコン） */
@Composable
private fun CardHeader(title: String, onOpenBudgets: () -> Unit) {
    Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        IconButton(onClick = onOpenBudgets) { Icon(Icons.Outlined.Tune, "予算の設定", Modifier.size(20.dp)) }
    }
}

/**
 * 1つの予算：アイコン・名前・残り／HP ゲージ／使用額 / 予算。
 * タップすると [replayPath]（例：昨日の終わり → 今朝 → 今）の動きを再生する。
 */
@Composable
private fun BudgetRow(
    target: BudgetTarget,
    remaining: Long,
    spent: Long,
    budget: Long,
    replayPath: List<Long>,
    carryover: Long = 0,
    transfer: Long = 0,
    /** 今日の予算は一番大事な数字なので大きく */
    emphasize: Boolean = false,
    /** 外からの再生の合図（1日1回の自動再生など）。変わるたびに再生する */
    autoReplay: Int = 0,
) {
    val hp = rememberHpState(remaining, budget)
    var taps by remember { mutableIntStateOf(0) }
    HpEffects(hp, remaining, budget, replayPath, replayToken = taps + autoReplay)
    val shown = hp.shownAmount
    val over = shown < 0
    Column(
        Modifier
            .clickable(onClickLabel = "回復の動きを再生") { taps++ }
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TargetBadge(target, size = 28.dp)
            Text(target.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            // 回復したときの「+¥…」：浮かび上がって消える
            val p = hp.gainProgress
            if (p < 1f && hp.gain > 0) {
                Text(
                    "+${yen(hp.gain)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = IncomeColor,
                    modifier = Modifier.graphicsLayer {
                        alpha = 1f - p
                        translationY = -12.dp.toPx() * p
                    },
                )
            }
            Text(
                if (over) "${yen(-shown)} オーバー" else "残り ${yen(shown)}",
                style = if (emphasize) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (over) ExpenseColor else MaterialTheme.colorScheme.onSurface,
            )
        }
        HpGauge(hp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${yen(spent)} / ${signedYen(budget)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            // 繰り越し・振替は小さなチップで
            if (carryover != 0L) AmountChip(plusMinusYen(carryover), carryover < 0)
            if (transfer != 0L) AmountChip("振替 " + plusMinusYen(transfer), transfer < 0)
        }
    }
}

@Composable
private fun AmountChip(text: String, negative: Boolean) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = if (negative) ExpenseColor else IncomeColor,
        modifier = Modifier
            .padding(start = 8.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** 週・月の予算（設定済みの対象ごと）。onTransfer があれば「予算を振り替える」ボタンを出す */
@Composable
internal fun PlainBudgetsCard(
    title: String,
    statuses: List<PlainBudgetStatus>,
    onTransfer: (() -> Unit)? = null,
    onOpenBudgets: () -> Unit,
) {
    AcrylicCard(CardPadding) {
        CardHeader(title, onOpenBudgets)
        statuses.forEachIndexed { i, st ->
            if (i > 0) Spacer(Modifier.height(BUDGET_ROW_GAP))
            // 週・月は「期間の始まり（満タン）→ 今」を再生する
            BudgetRow(st.target, st.remaining, st.spent, st.budget, listOf(st.budget, st.remaining), transfer = st.transfer)
        }
        TransferButtonOrSpacer(onTransfer)
    }
}

/** カードの下の「予算を振り替える」（無ければ余白だけ） */
@Composable
private fun TransferButtonOrSpacer(onTransfer: (() -> Unit)?) {
    if (onTransfer != null) {
        TextButton(onClick = onTransfer, modifier = Modifier.padding(start = 8.dp)) {
            Icon(Icons.Outlined.SwapVert, null, modifier = Modifier.size(18.dp))
            Text(" 予算を振り替える")
        }
    } else {
        Spacer(Modifier.height(16.dp))
    }
}

/** 今日の予算を、振替ダイアログ用の「予算と支出」にする */
private fun TargetStatus.asPlainStatus() = PlainBudgetStatus(target, status.todayBudget, status.spentToday, status.transfer)

/** 今日の予算（設定済みの対象ごと） */
@Composable
internal fun TodayCard(statuses: List<TargetStatus>, onTransfer: (() -> Unit)? = null, onOpenBudgets: () -> Unit) {
    AcrylicCard(CardPadding) {
        if (statuses.isEmpty()) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("今日の予算", style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                TextButton(onClick = onOpenBudgets) { Text("設定する") }
            }
            return@AcrylicCard
        }
        CardHeader("今日の予算", onOpenBudgets)
        // その日初めて表示したときは、昨日の終わりからの回復を自動で再生する
        val context = LocalContext.current
        var autoReplay by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) {
            if (HpReplayPrefs.takeDailyReplay(context, LocalDate.now())) autoReplay = 1
        }
        statuses.forEachIndexed { i, ts ->
            if (i > 0) Spacer(Modifier.height(BUDGET_ROW_GAP))
            val s = ts.status
            BudgetRow(
                ts.target, s.remaining, s.spentToday, s.todayBudget, s.replayPath, s.carryover, s.transfer,
                emphasize = true, autoReplay = autoReplay,
            )
        }
        TransferButtonOrSpacer(onTransfer)
    }
}
