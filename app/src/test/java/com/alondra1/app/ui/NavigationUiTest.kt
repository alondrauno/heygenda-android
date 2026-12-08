package com.alondra1.app.ui

import android.os.Looper
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alondra1.app.HeyGendaApp
import com.alondra1.app.MainActivity
import com.alondra1.app.TestApp
import com.alondra1.app.domain.SmartView
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * The Lists screen, personal lists first (AL1-SPEC-0024 §4, §11 navigation): the three default views before My lists,
 * More views collapsed after the lists, views pinned, hidden and restored in Settings, lists moved into a group by the
 * menu, a group collapsed and kept so, and a group removed only after asking.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class, qualifiers = "w411dp-h891dp")
class NavigationUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = (rule.activity.application as HeyGendaApp).container
    private fun waitUntil(condition: () -> Boolean) = rule.waitUntil(10_000) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        condition()
    }
    private fun exists(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(tag: String) = waitUntil { exists(tag) }
    private fun waitGone(tag: String) = waitUntil { !exists(tag) }
    /** Through the accessibility click: Robolectric can drop an injected tap during a menu or screen transition. */
    private fun tap(tag: String) {
        waitFor(tag)
        rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }
    private fun scrollTo(tag: String) {
        waitUntil { runCatching { rule.onNodeWithTag("destinations").performScrollToNode(hasTestTag(tag)) }.isSuccess }
    }
    private fun top(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top
    private fun lists() { tap("tab:Lists"); waitFor("destinations") }

    @Test fun theThreeDefaultViewsComeFirstAndMoreViewsIsCollapsedAfterTheLists() {
        runBlocking { container.todo.createList("Shopping") }
        lists()
        waitFor("list:Shopping")
        val order = listOf("smart:My Day", "smart:Important", "smart:Planned", "myLists", "list:Shopping").map(::top)
        assertEquals(order.sorted(), order)
        listOf("Upcoming", "Overdue", "All Tasks", "Completed", "Unscheduled").forEach { assertFalse(it, exists("smart:$it")) }
        scrollTo("moreViews")
        assertTrue(top("moreViews") > top("list:Shopping"))
        tap("moreViews")
        waitFor("smart:Upcoming")
        scrollTo("smart:Unscheduled")
        // Opening More views is remembered.
        assertTrue(runBlocking { container.settings.settings.first().nav.moreOpen })
    }

    @Test fun viewsArePinnedHiddenAndRestoredInSettings() {
        lists()
        // Pin Upcoming from More views.
        scrollTo("moreViews"); tap("moreViews")
        scrollTo("smart:Upcoming"); tap("options:Upcoming"); tap("action:Pin to top")
        waitUntil { runBlocking { container.settings.settings.first().nav.pinned.last() == SmartView.UPCOMING } }
        // Hide Important.
        rule.onNodeWithTag("destinations").performScrollToNode(hasTestTag("smart:Important"))
        tap("options:Important"); tap("action:Hide")
        waitGone("smart:Important")
        // Settings → Navigation brings it back.
        tap("options:Planned"); tap("action:Customize navigation…")
        waitFor("navigationSettingsScreen")
        tap("place:Important"); tap("placeChoice:TOP")
        waitUntil { runBlocking { SmartView.IMPORTANT in container.settings.settings.first().nav.pinned } }
        waitFor("resetNavigation"); rule.onNodeWithTag("resetNavigation").performScrollTo(); tap("resetNavigation"); tap("confirmReset")
        waitUntil { runBlocking { container.settings.settings.first().nav == com.alondra1.app.domain.NavPrefs() } }
    }

    @Test fun aListMovesIntoAGroupByTheMenuAndTheGroupCollapsesAndIsRemovedOnlyAfterAsking() {
        val (list, group) = runBlocking { container.todo.createList("Fitness") to container.todo.createGroup("Personal") }
        lists()
        waitFor("list:Fitness")
        tap("options:Fitness"); tap("action:Move to group…"); tap("moveTo:Personal")
        waitUntil { runBlocking { container.todo.observeLists().first().first { it.id == list.id }.groupId == group.id } }
        waitFor("group:Personal")
        assertTrue(top("list:Fitness") > top("group:Personal"))
        // Collapse: the list is hidden and the collapse is kept.
        tap("group:Personal")
        waitGone("list:Fitness")
        assertTrue(runBlocking { container.todo.observeGroups().first().single().collapsed })
        // Removing the group asks first and keeps its list.
        tap("options:Personal"); tap("action:Remove group (keeps its lists)")
        waitFor("confirmRemoveGroup")
        assertTrue(exists("group:Personal"))
        tap("confirmRemoveGroup")
        waitGone("group:Personal")
        waitFor("list:Fitness")
    }
}
