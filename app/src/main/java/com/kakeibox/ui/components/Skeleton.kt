package com.kakeibox.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kakeibox.ui.theme.Spacing

/**
 * 読み込み中に、内容が出る場所へ置く灰色の枠（スケルトン）。
 * 画面全体のぐるぐるではなく、これから出る形を先に見せて待ち時間を短く感じさせる。
 */
@Composable
fun SkeletonBox(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(Spacing.xs)) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val a by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Reverse),
        label = "alpha",
    )
    Box(modifier.alpha(a).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), shape))
}

/** 文字1行ぶんの枠 */
@Composable
fun SkeletonLine(width: Dp, height: Dp = 12.dp) = SkeletonBox(Modifier.width(width).height(height))

/** 明細の行（アイコン・カテゴリとメモ・金額）の形 */
@Composable
fun SkeletonTransactionRow() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        SkeletonBox(Modifier.size(40.dp), CircleShape)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            SkeletonLine(80.dp, 16.dp)
            SkeletonLine(140.dp)
        }
        SkeletonLine(64.dp, 16.dp)
    }
}

/** 予算の行（アイコン・名前・残り／バー／金額）の形 */
@Composable
fun SkeletonBudgetRow() {
    Column(Modifier.padding(horizontal = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            SkeletonBox(Modifier.size(28.dp), CircleShape)
            SkeletonLine(64.dp, 16.dp)
            Box(Modifier.weight(1f))
            SkeletonLine(96.dp, 20.dp)
        }
        SkeletonBox(Modifier.fillMaxWidth().height(8.dp), RoundedCornerShape(50))
        SkeletonLine(120.dp)
    }
}

/** 見出しと、予算の行 [rows] 個の形 */
@Composable
fun SkeletonBudgetCard(rows: Int = 2) {
    Column(Modifier.fillMaxWidth().padding(vertical = Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
        Box(Modifier.padding(horizontal = Spacing.l)) { SkeletonLine(72.dp) }
        repeat(rows) { SkeletonBudgetRow() }
    }
}

/** レポートのドーナツとカテゴリの行の形 */
@Composable
fun SkeletonReport() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        SkeletonBox(Modifier.size(180.dp), CircleShape)
        SkeletonLine(120.dp)
        repeat(3) { SkeletonTransactionRow() }
    }
}
