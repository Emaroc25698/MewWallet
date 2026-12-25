package com.mewwallet.app.domain.usecase

import java.time.LocalDate
import kotlin.random.Random

/** Where a random daily plan started. Kept in app_settings as "startDay|savedAtStart", so it travels with a backup. */
data class DailyPlan(val startDay: Long, val savedAtStart: Long) {
    override fun toString() = "$startDay|$savedAtStart"
    companion object {
        fun key(goalId: Long) = "daily_$goalId"
        fun parse(s: String?): DailyPlan? = s?.split('|')?.takeIf { it.size == 2 }?.let { p -> DailyPlan(p[0].toLongOrNull() ?: return null, p[1].toLongOrNull() ?: return null) }
    }
}

/** One draw per day. It is stored the moment it is drawn, so reopening the app never changes it. */
data class DailyDraw(val day: Long, val amount: Long, val saved: Boolean) {
    override fun toString() = "$day|$amount|${if (saved) 1 else 0}"
    companion object {
        fun key(goalId: Long) = "draw_$goalId"
        fun parse(s: String?): DailyDraw? = s?.split('|')?.takeIf { it.size == 3 }?.let { p -> DailyDraw(p[0].toLongOrNull() ?: return null, p[1].toLongOrNull() ?: return null, p[2] == "1") }
    }
}

object DailySaving {
    private const val BAHT = 100L

    fun daysLeft(today: Long, end: Long): Long = (end - today + 1).coerceAtLeast(1)

    /** Half to one and a half times the average, in whole baht. */
    fun range(remaining: Long, days: Long): LongRange {
        val avg = remaining.coerceAtLeast(0).toDouble() / days.coerceAtLeast(1) / BAHT
        val lo = kotlin.math.floor(avg * .5).toLong().coerceAtLeast(1)
        return lo * BAHT..kotlin.math.ceil(avg * 1.5).toLong().coerceAtLeast(lo) * BAHT
    }

    /**
     * Draws today's amount. Saving every drawn amount reaches the target exactly on the last day.
     * [usual] is the range the plan started with; it is kept for as long as the target can still be met inside it,
     * and after missed days the range simply follows the new average.
     */
    fun draw(remaining: Long, days: Long, usual: LongRange, random: Random = Random.Default): Long {
        if (remaining <= 0) return 0
        if (days <= 1) return remaining
        val now = range(remaining, days); var lo = now.first; var hi = now.last
        val rest = days - 1
        val a = maxOf(lo, usual.first, remaining - rest * usual.last); val b = minOf(hi, usual.last, remaining - rest * usual.first)
        if (remaining / days in usual && a <= b) { lo = a; hi = b }
        val first = (lo + BAHT - 1) / BAHT; val last = (hi / BAHT).coerceAtLeast(first)
        return (random.nextLong(first, last + 1) * BAHT).coerceAtMost(remaining)
    }

    /** A kinder end date when missed days have pushed the daily amount well above the usual one. Null when not needed. */
    fun gentlerEnd(remaining: Long, today: Long, end: Long, usualAverage: Long): Long? {
        if (remaining <= 0 || usualAverage <= 0 || remaining / daysLeft(today, end) <= usualAverage * 3 / 2) return null
        return today + (remaining + usualAverage - 1) / usualAverage - 1
    }

    fun oneYear(today: LocalDate): LocalDate = today.plusYears(1).minusDays(1)
}

data class DailyState(val goal: GoalState, val plan: DailyPlan, val today: Long, val draw: DailyDraw?) {
    private val end = goal.goal.targetDay ?: today
    val remaining = (goal.goal.targetSatang - goal.saved).coerceAtLeast(0)
    val daysLeft = DailySaving.daysLeft(today, end)
    private val planned = (goal.goal.targetSatang - plan.savedAtStart).coerceAtLeast(0)
    private val planDays = DailySaving.daysLeft(plan.startDay, end)
    val usual = DailySaving.range(planned, planDays)
    val savedToday get() = draw?.saved == true
    val gentlerEnd: Long? = DailySaving.gentlerEnd(remaining, today, end, planned / planDays)
}
