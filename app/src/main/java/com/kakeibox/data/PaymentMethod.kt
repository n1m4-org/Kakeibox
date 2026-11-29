package com.kakeibox.data

/** 支払い方法（収入の場合は受け取り方法） */
/**
 * 支払い方法。
 * @param label 正式な名前（一覧・設定）
 * @param shortLabel 狭い所（クイック入力のチップなど）に出す短い名前
 */
enum class PaymentMethod(val label: String, val shortLabel: String) {
    CASH("現金", "現金"),
    CREDIT("クレジットカード", "カード"),
    EMONEY("電子マネー", "電子マネー"),
    QR("QRコード決済", "QR決済"),
    BANK("銀行・口座振替", "口座振替"),
    OTHER("その他", "その他");

    companion object {
        fun fromName(name: String?): PaymentMethod = entries.firstOrNull { it.name == name } ?: CASH
    }
}
