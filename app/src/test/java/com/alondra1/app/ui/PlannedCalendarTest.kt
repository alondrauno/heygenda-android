package com.alondra1.app.ui

import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alondra1.app.HeyGendaApp
import com.alondra1.app.MainActivity
import com.alondra1.app.TestApp
import com.alondra1.app.domain.TagRules
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Planned's month and agenda (AL1-SPEC-0023 §5–§6, AL1-SPEC-0024 §6.1–6.2, §6.4) on a phone: task labels in the month
 * cells with "+N" when they do not fit, a color tag on its task (never on the day), the agenda with more on request,
 * and the calendar and its mode remembered on this device.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class, qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlannedCalendarTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = (rule.activity.application as HeyGendaApp).container
    private fun waitUntil(condition: () -> Boolean) = rule.waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        condition()
    }
    private fun exists(tag: String) = rule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(tag: String) = waitUntil { exists(tag) }

    private fun openCalendar() {
        waitFor("tab:Planned"); rule.onNodeWithTag("tab:Planned").performSemanticsAction(SemanticsActions.OnClick)
        waitFor("plannedCalendar")
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        rule.onNodeWithTag("plannedCalendar").performSemanticsAction(SemanticsActions.OnClick)
        waitFor("monthTitle")
    }

    @Test fun monthCellsShowLabelsWithOverflowAndTheColorTagPaintsOnlyItsTask() {
        val today = container.time.today()
        runBlocking {
            val red = container.todo.addTask("Pay rent", dueDate = today)
            listOf("Call bank", "Buy stamps", "Water plants").forEach { container.todo.addTask(it, dueDate = today) }
            val tag = container.tags.create("Red")
            container.tags.setTag(TagRules.TASK, listOf(red.id), tag.id, true)
        }
        openCalendar()
        waitFor("day:$today")
        // The cell is one stop for screen readers: its date and counts (its labels are drawn, the titles are in the day's list).
        waitUntil { rule.onNodeWithTag("day:$today").fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single().endsWith("today, 4 tasks") }
        // Two labels fit a phone cell: one task label, then "+3" for the other three.
        assertEquals(1, com.alondra1.app.features.calendar.labelsShown(4, 2))
        assertEquals(2, com.alondra1.app.features.calendar.labelsShown(2, 2))
        assertEquals(0, com.alondra1.app.features.calendar.labelsShown(3, 1))
        // The day's list below the grid: the red task carries its color tag; the others are neutral.
        rule.onNodeWithTag("calendarList").performScrollToNode(hasTestTag("calTask:Pay rent"))
        waitFor("colorTag:Red")
        assertTrue(rule.onAllNodes(hasTestTag("colorTag:Red"), useUnmergedTree = true).fetchSemanticsNodes().size == 1)
        // The calendar is remembered for Planned.
        assertTrue(runBlocking { container.settings.settings.first().plannedCalendar })
    }

    @Test fun theAgendaIsRememberedAndShowsMoreOnRequest() {
        val today = container.time.today()
        runBlocking {
            container.todo.addTask("Soon", dueDate = today.plusDays(1))
            container.todo.addTask("Much later", dueDate = today.plusDays(100))
        }
        openCalendar()
        waitFor("calendarOptions"); rule.onNodeWithTag("calendarOptions").performSemanticsAction(SemanticsActions.OnClick)
        waitFor("calendarMode:AGENDA"); rule.onNodeWithTag("calendarMode:AGENDA").performSemanticsAction(SemanticsActions.OnClick)
        waitFor("agendaDay:${today.plusDays(1)}")
        assertTrue(runBlocking { container.settings.settings.first().calendarAgenda })
        assertTrue("beyond the first two months", !exists("agendaDay:${today.plusDays(100)}"))
        rule.onNodeWithTag("agenda").performScrollToNode(hasTestTag("agendaMore"))
        rule.onNodeWithTag("agendaMore").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithTag("agenda").performScrollToNode(hasTestTag("agendaDay:${today.plusDays(100)}"))
        waitFor("agendaDay:${today.plusDays(100)}")
    }
}
