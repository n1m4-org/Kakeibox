package com.kakeibox.ui.theme

import androidx.compose.ui.unit.dp

/**
 * 余白の値。すべて 4 の倍数にそろえる（SpacingTest で確かめる）。
 * 近いもの同士は小さく、別のまとまりとの間は大きく（近接の原則）。
 */
object Spacing {
    /** 文字とバーなど、ひとまとまりの中 */
    val xs = 4.dp
    /** アイコンと文字、チップ同士 */
    val s = 8.dp
    /** 行の中の要素の間 */
    val m = 12.dp
    /** 画面・カードの左右の余白 */
    val l = 16.dp
    /** 項目（カテゴリなど）の間、見出しの上 */
    val xl = 20.dp
    /** 大きな区切り */
    val xxl = 24.dp
}
