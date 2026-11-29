package com.kakeibox.data

import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * 収支データへの窓口。
 * @param onChanged 保存・削除のあとに呼ばれる（ウィジェット更新など）
 */
class TransactionRepository(
    private val dao: TransactionDao,
    private val itemDao: ReceiptItemDao? = null,
    private val onChanged: suspend () -> Unit = {},
) {
    fun observePeriod(period: Period): Flow<List<Transaction>> =
        dao.observeBetween(period.startEpochDay, period.endEpochDay)

    suspend fun periodExpense(period: Period): Long =
        dao.sumExpenseBetween(period.startEpochDay, period.endEpochDay)

    fun observePeriodExpense(period: Period): Flow<Long> =
        dao.observeSumExpenseBetween(period.startEpochDay, period.endEpochDay)

    /** 期間内の日別・カテゴリ別支出 */
    fun observeDailyExpense(period: Period): Flow<List<DayCategoryTotal>> =
        dao.observeDailyExpense(period.startEpochDay, period.endEpochDay)

    fun observeDailyExpense(startDay: LocalDate, endDay: LocalDate): Flow<List<DayCategoryTotal>> =
        dao.observeDailyExpense(startDay.toEpochDay(), endDay.toEpochDay())

    suspend fun countOn(date: LocalDate): Int = dao.countOn(date.toEpochDay())

    suspend fun dailyExpense(start: LocalDate, endInclusive: LocalDate): List<DayCategoryTotal> =
        dao.dailyExpense(start.toEpochDay(), endInclusive.toEpochDay())

    suspend fun dailyExpense(period: Period): List<DayCategoryTotal> =
        dao.dailyExpense(period.startEpochDay, period.endEpochDay)

    fun observeRange(start: LocalDate, endInclusive: LocalDate): Flow<List<Transaction>> =
        dao.observeBetween(start.toEpochDay(), endInclusive.toEpochDay())

    fun observeAll(): Flow<List<Transaction>> = dao.observeAll()
    suspend fun all(): List<Transaction> = dao.all()

    suspend fun findById(id: Long) = dao.findById(id)

    /** 保存して採番されたIDを返す */
    suspend fun save(tx: Transaction): Long = dao.upsert(tx).also { onChanged() }

    /** 記録とレシートの品目を保存する（品目は記録の id に付ける） */
    suspend fun saveWithItems(tx: Transaction, items: List<Pair<String, Long>>): Long {
        val id = dao.upsert(tx)
        itemDao?.let { d ->
            d.deleteFor(id)
            if (items.isNotEmpty()) {
                d.insertAll(items.mapIndexed { i, (name, price) -> ReceiptItem(txId = id, position = i, name = name, price = price) })
            }
        }
        onChanged()
        return id
    }

    /** 記録のレシートの品目 */
    fun observeItems(txId: Long): Flow<List<ReceiptItem>> = itemDao?.observeFor(txId) ?: kotlinx.coroutines.flow.flowOf(emptyList())

    /** 品目のある記録の id */
    fun observeTxIdsWithItems(): Flow<Set<Long>> =
        itemDao?.observeTxIdsWithItems()?.let { f -> kotlinx.coroutines.flow.flow { f.collect { emit(it.toSet()) } } }
            ?: kotlinx.coroutines.flow.flowOf(emptySet())

    /** まとめて追加（CSVの取り込み） */
    suspend fun insertAll(txs: List<Transaction>) {
        dao.insertAll(txs)
        onChanged()
    }

    suspend fun delete(tx: Transaction) {
        dao.delete(tx)
        itemDao?.deleteFor(tx.id)
        onChanged()
    }
}
