package com.asido21.dailyroutine

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ProgressRulesTest {
    private fun day(count: Int, required: Int = 5) =
        DayProgress(LocalDate.of(2026, 12, 26), required, count, count, 0, 0, required - count)

    @Test fun intensityDistinguishesNoPlanAndLowCompletion() {
        assertEquals(0, progressLevel(null))
        assertEquals(0, progressLevel(day(0, 0)))
        assertEquals(1, progressLevel(day(0)))
        assertEquals(2, progressLevel(day(2)))
        assertEquals(3, progressLevel(day(3)))
        assertEquals(4, progressLevel(day(5)))
    }
}
