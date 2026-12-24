package com.jamesashley.agentjones.core

import java.time.LocalDateTime

/** The world's clock as the chat and the lapse show it. */
object Clock {
    private val DAY_EN = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
    private val DAY_ZH = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    private val MONTH_EN = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")

    fun parse(iso: String): LocalDateTime = LocalDateTime.parse(iso)

    /** "TUE 9 MAR · 21:47:05" or "3月9日 周二 · 21:47:05" ([seconds] false drops the seconds). */
    fun format(t: LocalDateTime, chinese: Boolean, seconds: Boolean = true): String {
        val time = if (seconds) "%02d:%02d:%02d".format(t.hour, t.minute, t.second) else "%02d:%02d".format(t.hour, t.minute)
        val dow = t.dayOfWeek.value - 1
        return if (chinese) "${t.monthValue}月${t.dayOfMonth}日 ${DAY_ZH[dow]} · $time"
        else "${DAY_EN[dow]} ${t.dayOfMonth} ${MONTH_EN[t.monthValue - 1]} · $time"
    }

    /** "10 days 11 h 26 min" or "10 天 11 小时 26 分钟". */
    fun span(minutes: Long, chinese: Boolean): String {
        val d = minutes / (24 * 60); val h = (minutes / 60) % 24; val m = minutes % 60
        return if (chinese) "$d 天 $h 小时 $m 分钟"
        else "$d ${if (d == 1L) "day" else "days"}  $h h  $m min"
    }
}
