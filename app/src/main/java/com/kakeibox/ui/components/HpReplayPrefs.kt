package com.kakeibox.ui.components

import android.content.Context
import java.time.LocalDate

/** 「今日の予算」の回復の自動再生を 1 日 1 回にするための記録 */
object HpReplayPrefs {
    private const val PREFS = "kakeibox_ui"
    private const val KEY_DAY = "hp_replay_day"

    /** 最後に自動再生した日が [today] より前なら再生する */
    fun shouldReplay(lastDay: String?, today: LocalDate): Boolean =
        lastDay == null || runCatching { LocalDate.parse(lastDay) < today }.getOrDefault(true)

    /** 今日まだ自動再生していなければ記録して true を返す */
    fun takeDailyReplay(context: Context, today: LocalDate): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!shouldReplay(prefs.getString(KEY_DAY, null), today)) return false
        prefs.edit().putString(KEY_DAY, today.toString()).apply()
        return true
    }
}
