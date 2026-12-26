package com.asido21.dailyroutine

internal fun progressLevel(day: DayProgress?): Int = when {
    day == null || day.required == 0 -> 0
    day.onTime == 0 -> 1
    day.perfect -> 4
    day.onTime * 2 < day.required -> 2
    else -> 3
}

