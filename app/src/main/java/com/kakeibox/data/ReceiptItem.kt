package com.kakeibox.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * レシートの品目（商品名と値段）。レシート読み取りで記録したときに、その記録（[txId]）に付ける。
 *
 * 記録の保存は REPLACE（行の削除→挿入）のため、外部キーのカスケード削除は使わない
 * （使うと記録を編集するたびに品目が消える）。記録を削除するときに [ReceiptItemDao.deleteFor] で消す。
 *
 * @param price レシートに印字された金額（円）。値引き・割引はマイナス
 */
@Entity(tableName = "receipt_items", indices = [Index("txId")])
data class ReceiptItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val txId: Long,
    val position: Int,
    val name: String,
    val price: Long,
)

@Dao
interface ReceiptItemDao {
    @Insert
    suspend fun insertAll(items: List<ReceiptItem>)

    @Query("SELECT * FROM receipt_items WHERE txId = :txId ORDER BY position")
    fun observeFor(txId: Long): Flow<List<ReceiptItem>>

    @Query("DELETE FROM receipt_items WHERE txId = :txId")
    suspend fun deleteFor(txId: Long)

    @Query("SELECT * FROM receipt_items ORDER BY txId, position")
    suspend fun all(): List<ReceiptItem>

    @Query("DELETE FROM receipt_items")
    suspend fun deleteAll()

    /** 品目のある記録の id（明細の一覧でアイコンを出す） */
    @Query("SELECT DISTINCT txId FROM receipt_items")
    fun observeTxIdsWithItems(): Flow<List<Long>>
}

/** 品目の合計と、記録の金額との差（税・端数など） */
data class ItemsSummary(val itemsTotal: Long, val difference: Long)

fun summarizeItems(items: List<ReceiptItem>, amount: Long): ItemsSummary {
    val total = items.sumOf { it.price }
    return ItemsSummary(total, amount - total)
}
