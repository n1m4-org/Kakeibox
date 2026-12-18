package com.kakeibox.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kakeibox.AppGraph
import com.kakeibox.data.Category
import com.kakeibox.data.DailyBudgetSetting
import com.kakeibox.data.AppSettings
import com.kakeibox.data.BudgetKind
import com.kakeibox.data.BudgetTarget
import com.kakeibox.data.PlainBudgetStatus
import com.kakeibox.data.BudgetTransfer
import com.kakeibox.data.TransferStats
import com.kakeibox.data.monthlyStatusesWithTransfers
import com.kakeibox.data.transferSummary
import com.kakeibox.data.Week
import com.kakeibox.data.plainBudgetStatuses
import com.kakeibox.data.TargetStatus
import com.kakeibox.data.computeTodayStatuses
import kotlinx.coroutines.flow.combine
import com.kakeibox.data.MonthSummary
import com.kakeibox.data.PaymentMethod
import com.kakeibox.data.PaydayStatus
import com.kakeibox.data.Period
import com.kakeibox.data.paydayStatus
import com.kakeibox.data.PeriodTotal
import com.kakeibox.data.YearReport
import com.kakeibox.data.periodTotals
import com.kakeibox.data.recentPeriods
import com.kakeibox.data.Recurring
import com.kakeibox.data.RecurringRunner
import com.kakeibox.data.SearchFilter
import com.kakeibox.data.Template
import com.kakeibox.BuildConfig
import com.kakeibox.update.ReleaseInfo
import com.kakeibox.update.Updater
import com.kakeibox.data.AppDatabase
import com.kakeibox.data.Categories
import com.kakeibox.data.CategoryConfig
import com.kakeibox.data.Today
import com.kakeibox.data.currentPeriodFlow
import com.kakeibox.data.dailySince
import com.kakeibox.data.todayStatusesFlow
import com.kakeibox.data.weeklyStatusesFlow
import com.kakeibox.notify.BudgetAlerts
import com.kakeibox.notify.Reminder
import com.kakeibox.data.search
import kotlinx.coroutines.flow.flowOf
import com.kakeibox.data.quickExpense
import com.kakeibox.data.Transaction
import com.kakeibox.data.TxType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = AppGraph.repository(app)

    /** レシートの品目が付いている記録の id（明細の一覧のアイコン用） */
    val txIdsWithItems: StateFlow<Set<Long>> = repo.observeTxIdsWithItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** 記録のレシートの品目 */
    fun itemsFor(txId: Long) = repo.observeItems(txId)
    private val budgetStore = AppGraph.budgetStore(app)
    private val settingsStore = AppGraph.settingsStore(app)

    val settings: StateFlow<AppSettings> = settingsStore.settings
    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val before = settingsStore.settings.value
        settingsStore.update(transform)
        val after = settingsStore.settings.value
        if (before.reminderEnabled != after.reminderEnabled || before.reminderMinutes != after.reminderMinutes) {
            Reminder.apply(getApplication())
        }
        if (!before.budgetAlertEnabled && after.budgetAlertEnabled) {
            viewModelScope.launch { BudgetAlerts.check(getApplication()) }
        }
        if (before.periodStartDay != after.periodStartDay) refreshWidgets()
    }

    /** 今日の日付（0:00 に切り替わる） */
    val today: StateFlow<LocalDate> = Today.date
    private val startDay = settingsStore.settings.map { it.periodStartDay }

    /** 今日を含む期間（日付・締め日の設定に追従） */
    val currentPeriod: StateFlow<Period> = currentPeriodFlow(today, startDay)
        .stateIn(viewModelScope, SharingStarted.Eagerly, settingsStore.currentPeriod())

    /** 表示中の期間（今の期間からのずれ） */
    private val _offset = MutableStateFlow(0L)
    val period: StateFlow<Period> = combine(currentPeriod, _offset) { p, off -> p.shift(off) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, settingsStore.currentPeriod())

    /** 表示中の期間の記録。読み込み中（期間を切り替えた直後も）は null */
    private val transactionsOrNull: StateFlow<List<Transaction>?> = period
        .flatMapLatest { p -> repo.observePeriod(p).map<List<Transaction>, List<Transaction>?> { it }.onStart { emit(null) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val transactions: StateFlow<List<Transaction>> = transactionsOrNull
        .map { it.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 明細・レポートの読み込みが終わったか（false の間はスケルトンを出す） */
    val periodLoaded: StateFlow<Boolean> = transactionsOrNull
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val summary: StateFlow<MonthSummary> = transactions
        .map { MonthSummary.from(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MonthSummary.EMPTY)

    val dailyBudget: StateFlow<Map<BudgetTarget, DailyBudgetSetting>> = budgetStore.daily
    val weeklyBudget: StateFlow<Map<BudgetTarget, Long>> = budgetStore.weekly
    val monthlyBudget: StateFlow<Map<BudgetTarget, Long>> = budgetStore.monthly

    /** 表示中の期間の、月予算の状況 */
    val monthlyStatuses: StateFlow<List<PlainBudgetStatus>> = period
        .flatMapLatest { p ->
            combine(repo.observeDailyExpense(p), budgetStore.monthly, budgetStore.transfers) { spent, budgets, transfers ->
                monthlyStatusesWithTransfers(budgets, transfers, p.startEpochDay, spent)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 今月（今の期間）の振替（日予算は期間内の日付、月予算はこの期間。新しい順） */
    val currentTransfers: StateFlow<List<BudgetTransfer>> = currentPeriod
        .flatMapLatest { p ->
            budgetStore.transfers.map { all ->
                all.filter {
                    when (it.kind) {
                        BudgetKind.DAILY -> it.periodStart in p.startEpochDay..p.endEpochDay
                        else -> it.periodStart == p.startEpochDay
                    }
                }.sortedByDescending { it.id }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 直近6か月の振替の集計（レポート用） */
    val transferStats: StateFlow<List<TransferStats>> = period
        .flatMapLatest { p ->
            budgetStore.transfers.map { transferSummary(it, p.start.minusMonths(5).toEpochDay()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _transferred = MutableSharedFlow<BudgetTransfer>(extraBufferCapacity = 1)
    /** 振替を追加した（スナックバーで知らせ、取り消せるようにする） */
    val transferred: SharedFlow<BudgetTransfer> = _transferred.asSharedFlow()

    /** 予算を [from] から [to] へ振り替える（日予算は今日、月予算は表示中の期間） */
    fun addTransfer(kind: BudgetKind, from: Category, to: Category, amount: Long): BudgetTransfer? {
        val date = if (kind == BudgetKind.DAILY) LocalDate.now() else period.value.start
        val t = budgetStore.addTransfer(kind, date, from, to, amount)
        if (t != null) {
            _transferred.tryEmit(t)
            viewModelScope.launch { BudgetAlerts.check(getApplication()) }
        }
        return t
    }

    fun removeTransfer(id: Long) = budgetStore.removeTransfer(id)

    /** 今週の週予算の状況 */
    val weeklyStatuses: StateFlow<List<PlainBudgetStatus>> =
        weeklyStatusesFlow(today, budgetStore.weekly) { w -> repo.observeDailyExpense(w.start, w.endInclusive) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 設定済みの対象ごとの今日の予算の状況 */
    val todayStatuses: StateFlow<List<TargetStatus>> =
        todayStatusesFlow(today, budgetStore.daily, budgetStore.transfers) { start, end -> repo.observeDailyExpense(start, end) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 給料日までの状況（今の期間の集計を使う。給料日未設定は null） */
    val paydayStatus: StateFlow<PaydayStatus?> = currentPeriod
        .flatMapLatest { p -> repo.observePeriod(p).map { MonthSummary.from(it) } }
        .let { current ->
            combine(current, settingsStore.settings, budgetStore.monthly, today) { summary, s, monthly, d ->
                if (s.payday == 0) null
                else paydayStatus(d, s.payday, s.paydayShiftWeekend, monthly[BudgetTarget.All], summary)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 前の期間の集計（前月比） */
    val previousSummary: StateFlow<MonthSummary> = period
        .flatMapLatest { p -> repo.observePeriod(p.previous()).map { MonthSummary.from(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MonthSummary.EMPTY)

    /** 表示中の期間までの直近12期間の推移 */
    val trend: StateFlow<List<PeriodTotal>> = period
        .flatMapLatest { p ->
            val periods = recentPeriods(p, 12)
            repo.observeRange(periods.first().start, p.endInclusive).map { periodTotals(it, periods) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** カレンダー（カレンダーどおりの月） */
    private val _calendarMonth = MutableStateFlow(YearMonth.now())
    val calendarMonth: StateFlow<YearMonth> = _calendarMonth.asStateFlow()
    /** カレンダーの月の記録。読み込み中は null */
    val calendarTransactions: StateFlow<List<Transaction>?> = _calendarMonth
        .flatMapLatest { m -> repo.observeRange(m.atDay(1), m.atEndOfMonth()).map<List<Transaction>, List<Transaction>?> { it }.onStart { emit(null) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun changeCalendarMonth(delta: Long) { _calendarMonth.value = _calendarMonth.value.plusMonths(delta) }
    fun calendarToday() { _calendarMonth.value = YearMonth.now() }

    /** 年間レポート */
    private val _year = MutableStateFlow(LocalDate.now().year)
    val yearReport: StateFlow<YearReport?> = combine(_year, startDay) { y, s -> y to s }
        .flatMapLatest { (y, startDay) ->
            val periods = YearReport.periodsOf(y, startDay)
            combine(repo.observeRange(periods.first().start, periods.last().endInclusive), today) { txs, d ->
                YearReport.build(y, startDay, txs, d)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun changeYear(delta: Int) { _year.value += delta }
    fun thisYear() { _year.value = LocalDate.now().year }

    /** 検索条件と結果 */
    private val _searchFilter = MutableStateFlow(SearchFilter())
    val searchFilter: StateFlow<SearchFilter> = _searchFilter.asStateFlow()
    val searchResults: StateFlow<List<Transaction>> = _searchFilter
        .flatMapLatest { f -> if (f.isEmpty) flowOf(emptyList()) else repo.observeAll().map { it.search(f) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun updateSearch(transform: (SearchFilter) -> SearchFilter) { _searchFilter.value = transform(_searchFilter.value) }

    /** クイック入力で保存した記録（取り消し用のSnackbar表示に使う） */
    private val _quickAdded = MutableSharedFlow<Transaction>(extraBufferCapacity = 1)
    val quickAdded: SharedFlow<Transaction> = _quickAdded.asSharedFlow()

    fun prevMonth() { _offset.value -= 1 }
    fun nextMonth() { _offset.value += 1 }
    fun thisMonth() { _offset.value = 0 }

    suspend fun find(id: Long): Transaction? = repo.findById(id)

    fun save(tx: Transaction) = viewModelScope.launch { repo.save(tx) }
    fun delete(tx: Transaction) = viewModelScope.launch { repo.delete(tx) }
    fun setBudget(kind: BudgetKind, target: BudgetTarget, value: Long) {
        budgetStore.set(kind, target, value)
        refreshWidgets()
    }

    /** 1日の予算を保存する。[fromPeriodStart] なら今の期間の初日から数える */
    fun setDailyBudget(target: BudgetTarget, value: Long, fromPeriodStart: Boolean) {
        val since = dailySince(value, budgetStore.daily.value[target], fromPeriodStart, LocalDate.now(), currentPeriod.value.start)
        budgetStore.setDaily(target, value, since)
        refreshWidgets()
        viewModelScope.launch { BudgetAlerts.check(getApplication()) }
    }

    private fun refreshWidgets() = viewModelScope.launch { AppGraph.refreshWidgets(getApplication()) }

    /** 今日の支出として保存する */
    private val templateDao = AppGraph.templateDao(app)
    val templates: StateFlow<List<Template>> = templateDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun saveTemplate(t: Template) = viewModelScope.launch { templateDao.upsert(t) }
    fun deleteTemplate(t: Template) = viewModelScope.launch { templateDao.delete(t) }

    private val recurringDao = AppGraph.recurringDao(app)
    val recurring: StateFlow<List<Recurring>> = recurringDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    suspend fun findRecurring(id: Long): Recurring? = recurringDao.find(id)

    /** 保存して、今日が記録日なら即登録する */
    fun saveRecurring(r: Recurring) = viewModelScope.launch {
        recurringDao.upsert(r)
        RecurringRunner.run(getApplication())
    }

    fun deleteRecurringById(id: Long) = viewModelScope.launch { recurringDao.find(id)?.let { recurringDao.delete(it) } }

    /** 起動時の自動確認：1日1回、新しい版があれば返す（なければ・失敗時は null） */
    suspend fun autoCheckUpdate(now: Long = System.currentTimeMillis()): ReleaseInfo? {
        val s = settingsStore.settings.value
        if (!s.autoUpdateCheck || now - s.lastUpdateCheck < 24 * 60 * 60 * 1000L) return null
        val info = runCatching { Updater.fetchLatest() }.getOrNull()
        settingsStore.update { it.copy(lastUpdateCheck = now) }
        return info?.takeIf { Updater.isNewer(it, BuildConfig.VERSION_CODE) }
    }

    /** カテゴリの設定（追加・並び順・非表示） */
    private val categoryStore = AppGraph.categoryStore(app)
    val categoryConfig: StateFlow<CategoryConfig> = Categories.config

    fun addCategory(label: String, type: TxType, color: Long, icon: String) =
        categoryStore.update { it.added(label, type, color, icon) }

    fun updateCategory(c: Category, label: String, color: Long, icon: String) {
        categoryStore.update { it.updated(c.key, label, color, icon) }
        refreshWidgets()
    }

    fun setCategoryHidden(c: Category, hidden: Boolean) = categoryStore.update { it.withHidden(c, hidden) }

    fun moveCategory(c: Category, delta: Int) = categoryStore.update { it.moved(c, delta) }

    /** 明細・テンプレート・定期の収支でカテゴリが使われている件数 */
    suspend fun categoryUsage(c: Category): Int {
        val db = AppDatabase.get(getApplication())
        return db.transactionDao().countByCategory(c.key) +
            db.templateDao().countByCategory(c.key) +
            db.recurringDao().countByCategory(c.key)
    }

    /** 使われていない追加カテゴリを削除する（そのカテゴリの予算も消す）。@return 削除できたら true */
    suspend fun deleteCategory(c: Category): Boolean {
        if (c.builtIn || categoryUsage(c) > 0) return false
        BudgetKind.entries.forEach { budgetStore.set(it, BudgetTarget.Of(c), 0) }
        categoryStore.update { it.removed(c.key) }
        refreshWidgets()
        return true
    }

    /** テンプレートで今日の記録をつける */
    fun addFromTemplate(t: Template, enteredAmount: Long) = viewModelScope.launch {
        addAndNotify(t.toTransaction(enteredAmount = enteredAmount))
    }

    fun quickAdd(amount: Long, category: Category, payment: PaymentMethod) = viewModelScope.launch {
        addAndNotify(quickExpense(amount, category, payment))
    }

    /** 保存して、取り消し用のSnackbarに通知する */
    private suspend fun addAndNotify(tx: Transaction) {
        val id = repo.save(tx)
        _quickAdded.emit(tx.copy(id = id))
    }
}
