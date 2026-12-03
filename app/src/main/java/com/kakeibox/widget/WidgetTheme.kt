package com.kakeibox.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider


/**
 * ウィジェットの文字・バーの色。ホーム画面の上でも読みやすいよう、ダークでは白と明るい赤などを使う。
 * （アプリ内の ExpenseColor などは MaterialTheme でライト／ダークを判定するため、ウィジェットでは使わない）
 */
object WidgetText {
    /** 金額・名前など */
    val main: ColorProvider = ColorProvider(day = Color(0xFF2B2326), night = Color.White)
    /** 補足（/ 2,400・月名） */
    val sub: ColorProvider = ColorProvider(day = Color(0xFF5C5157), night = Color.White.copy(alpha = 0.72f))
    /** 超過（マイナス） */
    val over: ColorProvider = ColorProvider(day = Color(0xFFC62828), night = Color(0xFFFF6B6B))
    /** バー：80%超 */
    val warn: ColorProvider = ColorProvider(day = Color(0xFFE0A100), night = Color(0xFFFFD54F))
    /** バー：通常 */
    val ok: ColorProvider = ColorProvider(day = Color(0xFF00897B), night = Color(0xFF7FD1C1))
    /** バーの下地 */
    val track: ColorProvider = ColorProvider(day = Color.Black.copy(alpha = 0.12f), night = Color.White.copy(alpha = 0.2f))

    /** 使用率に応じたバーの色 */
    fun bar(ratio: Float): ColorProvider = when {
        ratio >= 1f -> over
        ratio >= 0.8f -> warn
        else -> ok
    }
}

/** 縦1マス（コンパクト）と2マス以上の切り替え */
val WIDGET_SMALL = DpSize(110.dp, 40.dp)
val WIDGET_TALL = DpSize(110.dp, 90.dp)

/** 高さが足りないときはコンパクトな配置にする */
fun DpSize.isCompact(): Boolean = height < WIDGET_TALL.height

/** 今日の予算ウィジェットの配置 */
enum class BudgetWidgetLayout {
    /** 縦1マス（2〜3マス幅）：アイコン・金額・＋ を詰めて1行 */
    ROW,
    /** 縦1マス（4マス幅以上）：アイコンは左端、金額は右寄せ */
    ROW_WIDE,
    /** 3マス幅×2段など（4マス幅未満の横長）：名前・金額・バー */
    CARD,
    /** 正方形に近い（2×2・3×3）：ドーナツ */
    DONUT,
    /** 縦長（2×3）：名前の行＋ドーナツ */
    DONUT_LABELED,
    /** 4マス幅×2段以上：超過分をバーの段で積み上げる */
    STACK,
}

/**
 * 支出クイック入力の横1段：「11月」の欄の横幅（dp）。
 * 月と金額に使える幅（横幅 − 左右の余白24 − ＋の前の間隔8 − ＋28）を 3:7 に分けた 3 の側。
 */
fun quickRowMonthWidth(widthDp: Float): Float = ((widthDp - 24f - 8f - 28f) * 0.3f).coerceAtLeast(0f)

/**
 * 金額をできるだけ大きく出すための文字の大きさ（sp）。
 * [maxSp] から 2sp ずつ小さくして、[availableDp] に入る一番大きいものを返す（[minSp] より小さくはしない）。
 * 太字は数字の幅が少し広いので、見積もりを 1 割増しで見る。
 */
fun fitAmountSp(text: String, availableDp: Float, maxSp: Int, minSp: Int): Int {
    var sp = maxSp
    while (sp > minSp && estimateTextWidth(text, sp.toFloat()) * 1.1f > availableDp) sp -= 2
    return sp.coerceAtLeast(minSp)
}

/** 縦1マスで、アイコンの横に名前を出せる幅か（3マス幅以上） */
fun DpSize.rowShowsLabel(): Boolean = width >= 175.dp

/** 文字列のおおよその幅（dp）。全角は文字サイズと同じ、数字・記号はその割合で見積もる */
internal fun estimateTextWidth(text: String, sp: Float): Float =
    text.sumOf { c ->
        when {
            c.code >= 0x2E80 || c == '…' -> 1.0
            c.isDigit() -> 0.56
            c == ',' || c == '.' || c == ' ' -> 0.28
            c == '-' || c == '/' -> 0.35
            else -> 0.6
        }
    }.toFloat() * sp

/** 名前付きの1段で何を出すか */
data class RowFit(val label: String, val showSuffix: Boolean)

/**
 * 名前付きの1段（アイコン・名前・金額・＋）で、名前を優先して収める。
 * 入り切らなければまず「/ 予算」を省き、それでも足りなければ名前を「…」で詰める。
 *
 * @param available アイコン・＋・余白を除いた、名前と金額に使える幅（dp）
 */
fun fitRow(available: Float, label: String, amount: String, suffix: String): RowFit {
    val amountWidth = estimateTextWidth(amount, ROW_AMOUNT_SP)
    val labelWidth = estimateTextWidth(label, ROW_LABEL_SP)
    if (labelWidth + amountWidth + estimateTextWidth(suffix, ROW_SUFFIX_SP) <= available) return RowFit(label, true)
    if (labelWidth + amountWidth <= available) return RowFit(label, false)
    var cut = label
    while (cut.length > 1 && estimateTextWidth("$cut…", ROW_LABEL_SP) + amountWidth > available) cut = cut.dropLast(1)
    // 詰めても短くならない（2文字の名前など）ときはそのまま
    val shortened = "$cut…"
    return RowFit(if (cut == label || estimateTextWidth(shortened, ROW_LABEL_SP) >= labelWidth) label else shortened, false)
}

/** 名前付きの1段の文字サイズ（sp） */
const val ROW_LABEL_SP = 13f
const val ROW_AMOUNT_SP = 16f
const val ROW_SUFFIX_SP = 11f

/** 積み上げバーの中身。fills は各段の割合（0〜1）、more は最後の段が表す本数（収まったときは 0） */
data class StackedBars(val fills: List<Float>, val more: Int)

/**
 * 予算1本分を1段として、使った額を段に分ける（2段目以降は超過分）。
 * 段が [maxBars] に収まらないときは、最後の段を「残り more 本分」として満タンで表す。
 *
 * @param scale 1段の最大値（今日の予算）。0以下なら全部使い切り扱いの1段
 */
fun stackedBars(spent: Long, scale: Long, maxBars: Int): StackedBars {
    val max = maxBars.coerceAtLeast(1)
    if (scale <= 0) return StackedBars(listOf(1f), 0)
    val total = spent.coerceAtLeast(0).toDouble() / scale
    val needed = kotlin.math.ceil(total).toInt().coerceAtLeast(1)
    if (needed <= max) {
        return StackedBars(List(needed) { i -> (total - i).coerceIn(0.0, 1.0).toFloat() }, 0)
    }
    return StackedBars(List(max) { 1f }, needed - (max - 1))
}

/**
 * ウィジェットの実寸から配置を決める。
 * ランチャーによって1マスの実寸が違うので、マス数ではなく高さと縦横比で判定する。
 */
fun budgetWidgetLayout(size: DpSize): BudgetWidgetLayout = when {
    size.height < WIDGET_TALL.height ->
        if (size.width >= 250.dp) BudgetWidgetLayout.ROW_WIDE else BudgetWidgetLayout.ROW
    size.width >= 250.dp -> BudgetWidgetLayout.STACK
    size.height >= 100.dp && size.width < size.height * 1.5f ->
        if (size.height >= size.width * 1.3f) BudgetWidgetLayout.DONUT_LABELED else BudgetWidgetLayout.DONUT
    else -> BudgetWidgetLayout.CARD
}
