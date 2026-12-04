package com.kakeibox.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kakeibox.ui.theme.ExpenseColor
import com.kakeibox.ui.theme.WarningColor
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

/** HP ゲージの色の段階 */
enum class HpLevel { OK, LOW, EMPTY }

/** 残りの割合 → 色の段階（2割未満で黄、0 で赤） */
fun hpLevel(ratio: Float): HpLevel = when {
    ratio <= 0f -> HpLevel.EMPTY
    ratio < 0.2f -> HpLevel.LOW
    else -> HpLevel.OK
}

/** 残りの金額 → ゲージの長さ（0〜1）。予算が 0 以下なら空 */
fun hpRatio(amount: Long, scale: Long): Float =
    if (scale > 0) (amount.toFloat() / scale).coerceIn(0f, 1f) else 0f

/** 回復のとき：残像が先に伸び、本体と金額はこれだけ遅れて追いかける */
const val HP_HEAL_DELAY_MS = 350L
const val HP_HEAL_MS = 800

/** 減るとき：本体はすぐ縮み、赤い残像がこれだけ遅れて縮む */
const val HP_DAMAGE_DELAY_MS = 400L
const val HP_DAMAGE_MS = 700
const val HP_COUNT_DOWN_MS = 500

/** 回復量「+¥…」が浮かんで消えるまで */
const val HP_GAIN_MS = 1400

/**
 * HP ゲージの動きの状態。ゲージの長さ（本体・残像）と、表示する金額をまとめて動かす。
 * [HpEffects] が値の変化と再生の合図を受けて動かす。
 */
@Stable
class HpState internal constructor(initialAmount: Long, scale: Long) {
    internal val main = Animatable(hpRatio(initialAmount, scale))
    internal val ghost = Animatable(hpRatio(initialAmount, scale))
    private val amountAnim = Animatable(initialAmount.toFloat())
    private val gainAnim = Animatable(1f)

    /** 減っている最中（残像を赤くする） */
    var damage by mutableStateOf(false)
        private set

    /** 直近の回復量 */
    var gain by mutableLongStateOf(0L)
        private set

    /** 表示する金額（カウントアップ／ダウン中の値） */
    val shownAmount: Long get() = amountAnim.value.roundToLong()

    /** 「+¥…」の進み具合（0 で出た瞬間、1 で消えた） */
    val gainProgress: Float get() = gainAnim.value

    /** 今の金額から [target] へ動かす（増えれば回復、減ればダメージの動き） */
    suspend fun moveTo(target: Long, scale: Long): Unit = coroutineScope {
        val to = hpRatio(target, scale)
        val from = shownAmount
        when {
            target > from -> {
                damage = false
                gain = target - from
                launch { gainAnim.snapTo(0f); gainAnim.animateTo(1f, tween(HP_GAIN_MS, easing = LinearEasing)) }
                ghost.snapTo(to)
                delay(HP_HEAL_DELAY_MS)
                launch { amountAnim.animateTo(target.toFloat(), tween(HP_HEAL_MS, easing = FastOutSlowInEasing)) }
                main.animateTo(to, tween(HP_HEAL_MS, easing = FastOutSlowInEasing))
            }
            target < from -> {
                damage = true
                main.snapTo(to)
                launch { amountAnim.animateTo(target.toFloat(), tween(HP_COUNT_DOWN_MS)) }
                delay(HP_DAMAGE_DELAY_MS)
                ghost.animateTo(to, tween(HP_DAMAGE_MS))
            }
            else -> {
                // 金額は同じで予算だけ変わった（振替など）
                main.snapTo(to)
                ghost.snapTo(to)
            }
        }
    }

    /** [path] の金額を順にたどる（最初の値へは一瞬で移る） */
    suspend fun play(path: List<Long>, scale: Long) {
        val first = path.firstOrNull() ?: return
        damage = false
        val r = hpRatio(first, scale)
        main.snapTo(r)
        ghost.snapTo(r)
        amountAnim.snapTo(first.toFloat())
        for (p in path.drop(1)) moveTo(p, scale)
    }
}

@Composable
fun rememberHpState(amount: Long, scale: Long): HpState = remember { HpState(amount, scale) }

/**
 * [amount]・[scale] が変わったらゲージを動かし、[replayToken] が変わったら [replayPath] を再生する。
 * 再生の最後は [amount] で終わるようにする。
 */
@Composable
fun HpEffects(state: HpState, amount: Long, scale: Long, replayPath: List<Long>, replayToken: Int) {
    var handled by remember { mutableIntStateOf(0) }
    LaunchedEffect(amount, scale, replayToken) {
        if (replayToken != handled) {
            handled = replayToken
            val path = if (replayPath.lastOrNull() == amount) replayPath else replayPath + amount
            state.play(path, scale)
        } else {
            state.moveTo(amount, scale)
        }
    }
}

/** 残りを表すゲージ（RPG の HP ゲージ風）。動きは [state] に従う */
@Composable
fun HpGauge(state: HpState, modifier: Modifier = Modifier) {
    HpBar(state.main.value, state.ghost.value, state.damage, modifier)
}

/** 動かない HP ゲージ（見本など） */
@Composable
fun HpGauge(ratio: Float, modifier: Modifier = Modifier) {
    val r = ratio.coerceIn(0f, 1f)
    HpBar(r, r, false, modifier)
}

@Composable
private fun HpBar(main: Float, ghost: Float, damage: Boolean, modifier: Modifier) {
    val level = hpLevel(main)
    val color = when (level) {
        HpLevel.OK -> MaterialTheme.colorScheme.primary
        HpLevel.LOW -> WarningColor
        HpLevel.EMPTY -> ExpenseColor
    }
    val track = if (level == HpLevel.EMPTY && ghost <= 0f) ExpenseColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant
    val ghostColor: Color = if (damage) ExpenseColor.copy(alpha = 0.5f) else color.copy(alpha = 0.4f)
    val shape = RoundedCornerShape(50)
    Box(modifier.fillMaxWidth().height(8.dp).clip(shape).background(track)) {
        if (ghost > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(ghost).clip(shape).background(ghostColor))
        if (main > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(main).clip(shape).background(color))
    }
}
