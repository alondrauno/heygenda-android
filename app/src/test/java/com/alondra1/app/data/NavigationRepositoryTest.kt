package com.alondra1.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alondra1.app.TestSupport
import com.alondra1.app.domain.NavPrefs
import com.alondra1.app.domain.Navigation
import com.alondra1.app.domain.SmartView
import com.alondra1.app.features.todo.ListScopes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Moving lists and groups (synced `position` and group) and keeping the view preferences (AL1-SPEC-0024 §4.2). */
@RunWith(AndroidJUnit4::class)
class NavigationRepositoryTest {
    private val recorded = mutableSetOf<String>()
    private val c = com.alondra1.app.AppContainer(
        db = TestSupport.memoryDb(), time = com.alondra1.app.core.FixedTimeSource(TestSupport.clockAt("2026-11-23T10:00:00")),
        reminders = com.alondra1.app.data.notifications.RecordingReminderScheduler(), settings = TestSupport.settings(),
        changes = object : com.alondra1.app.data.sync.ChangeRecorder {
            override suspend fun recorded(entityType: com.alondra1.app.data.sync.EntityType, entityId: String) { recorded += entityId }
        },
    )

    private suspend fun names(groupId: String? = null) = c.todo.observeLists().first().filter { it.groupId == groupId && !it.isDefault }.map { it.name }
    private fun queued(): Set<String> = recorded

    @Test fun reordersListsAndMovesThemIntoAndOutOfGroupsKeepingEverythingElse() = runBlocking<Unit> {
        c.todo.ensureDefaultList()
        val a = c.todo.createList("A"); val b = c.todo.createList("B"); val cc = c.todo.createList("C")
        c.todo.addTask("Inside A", listId = a.id)
        c.todo.moveList(cc.id, null, a.id)
        assertEquals(listOf("C", "A", "B"), names())

        val g = c.todo.createGroup("Home")
        c.todo.moveList(a.id, g.id, null)
        val moved = c.todo.observeLists().first().first { it.id == a.id }
        assertEquals(g.id, moved.groupId)
        assertEquals("A", moved.name)
        assertTrue("queued for sync", a.id in queued())
        assertEquals(listOf("Inside A"), c.todo.observeTasks().first().filter { it.listId == a.id }.map { it.title })

        c.todo.moveList(b.id, g.id, a.id)
        assertEquals(listOf("B", "A"), names(g.id))
        c.todo.moveList(b.id, null, null)
        assertEquals(listOf("C", "B"), names())
        // A group id that does not exist moves the list out of groups instead of hiding it.
        c.todo.moveList(a.id, "missing", null)
        assertNull(c.todo.observeLists().first().first { it.id == a.id }.groupId)
    }

    @Test fun reordersGroups() = runBlocking<Unit> {
        val x = c.todo.createGroup("X"); c.todo.createGroup("Y"); val z = c.todo.createGroup("Z")
        c.todo.moveGroup(z.id, x.id)
        assertEquals(listOf("Z", "X", "Y"), c.todo.observeGroups().first().map { it.name })
        assertTrue(z.id in queued())
        c.todo.moveGroup(z.id, null)
        assertEquals(listOf("X", "Y", "Z"), c.todo.observeGroups().first().map { it.name })
    }

    @Test fun theDefaultListStaysFirstAndNothingStepsAboveIt() = runBlocking<Unit> {
        val tasks = c.todo.ensureDefaultList()
        val a = c.todo.createList("A"); c.todo.createList("B")
        val g = c.todo.createGroup("G")
        val lists = c.todo.observeLists().first()
        val scopes = ListScopes(lists, c.todo.observeGroups().first())
        assertEquals(listOf(tasks.id, a.id), scopes.ungrouped.take(2).map { it.id })
        assertFalse(scopes.canStep(lists.first { it.id == tasks.id }, 1))
        assertFalse(scopes.canStep(lists.first { it.id == a.id }, -1))
        assertTrue(scopes.canStep(lists.first { it.id == a.id }, 1))
        assertTrue(scopes.inGroup(g.id).isEmpty())
    }

    @Test fun viewPreferencesAreKeptAndUnknownStoredValuesFallBackToDefaults() = runBlocking<Unit> {
        assertEquals(NavPrefs(), c.settings.settings.first().nav)
        c.settings.updateNav { Navigation.hide(Navigation.pin(it, SmartView.OVERDUE), SmartView.IMPORTANT).copy(moreOpen = true) }
        val kept = c.settings.settings.first().nav
        assertEquals(listOf(SmartView.MY_DAY, SmartView.PLANNED, SmartView.OVERDUE), kept.pinned)
        assertEquals(listOf(SmartView.IMPORTANT), kept.hidden)
        assertTrue(kept.moreOpen)
        c.settings.updateNav { Navigation.reset() }
        assertEquals(NavPrefs(), c.settings.settings.first().nav)
    }
}
