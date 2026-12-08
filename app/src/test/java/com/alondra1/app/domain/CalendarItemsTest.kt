package com.alondra1.app.domain

import com.alondra1.app.TestSupport
import com.alondra1.app.features.calendar.CalendarState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** A day's items in Planned's month and agenda (AL1-SPEC-0023 §5.3, §6): a stable order and the effective color tag. */
class CalendarItemsTest {
    private val day = LocalDate.of(2026, 12, 8)
    private fun state(tasks: List<com.alondra1.app.data.local.TaskEntity>, tags: Map<String, List<String>> = emptyMap()) =
        CalendarState(YearMonth.of(2026, 12), day, day, firstDay = DayOfWeek.MONDAY, tasks = tasks, zone = TestSupport.ZONE, taskTags = tags)

    @Test fun openFirstThenAllDayThenByTimeThenStably() {
        val tasks = listOf(
            TestSupport.task(id = "e", title = "Done", due = day, completed = true),
            TestSupport.task(id = "d", title = "At 9", due = day, dueTime = LocalTime.of(9, 0)),
            TestSupport.task(id = "c", title = "At 8", due = day, dueTime = LocalTime.of(8, 0)),
            TestSupport.task(id = "b", title = "All day b", due = day),
            TestSupport.task(id = "a", title = "All day a", due = day),
            TestSupport.task(id = "x", title = "Tomorrow", due = day.plusDays(1)),
            TestSupport.task(id = "u", title = "Undated"),
        )
        val order = listOf("All day a", "All day b", "At 8", "At 9", "Done")
        assertEquals(order, state(tasks).itemsOn(day).tasks.map { it.title })
        assertEquals(order, state(tasks.reversed()).itemsOn(day).tasks.map { it.title })
    }

    @Test fun theColorTagIsTheFirstInPaletteOrderAndOrdinaryTagsDoNotPaint() {
        val t = TestSupport.task(id = "t", due = day)
        val s = state(listOf(t), mapOf("t" to listOf("urgent", "Blue", "red")))
        assertEquals(ColorTag.RED to "red", s.colorOf(t))
        assertNull(state(listOf(t), mapOf("t" to listOf("urgent", "blueberry"))).colorOf(t))
        assertNull(state(listOf(t)).colorOf(t))
    }
}
