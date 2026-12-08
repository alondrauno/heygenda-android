package com.alondra1.app.domain

import com.alondra1.app.domain.SmartView.ALL
import com.alondra1.app.domain.SmartView.COMPLETED
import com.alondra1.app.domain.SmartView.IMPORTANT
import com.alondra1.app.domain.SmartView.MY_DAY
import com.alondra1.app.domain.SmartView.OVERDUE
import com.alondra1.app.domain.SmartView.PLANNED
import com.alondra1.app.domain.SmartView.UNSCHEDULED
import com.alondra1.app.domain.SmartView.UPCOMING
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Navigation preferences (AL1-SPEC-0024 §4), the same cases as heygenda-web test/navigation.test.ts. */
class NavigationTest {
    @Test fun defaultsToMyDayImportantAndPlannedWithTheRestUnderMoreViewsInTheStandardOrder() {
        val p = NavPrefs()
        assertEquals(listOf(MY_DAY, IMPORTANT, PLANNED), p.pinned)
        assertEquals(listOf(UPCOMING, OVERDUE, ALL, COMPLETED, UNSCHEDULED), Navigation.moreViews(p))
        assertFalse(p.moreOpen)
        assertFalse(p.listsFirst)
        assertEquals(listOf("myday", "important", "planned", "upcoming", "overdue", "all", "completed", "unscheduled"), SmartView.entries.map { it.navId })
    }

    @Test fun normalizesOldPartialOrDamagedSettingsWithoutLosingValidChoices() {
        assertEquals(NavPrefs(), Navigation.normalize(null))
        assertEquals(NavPrefs(), Navigation.normalize("x"))
        assertEquals(NavPrefs(), Navigation.normalize("\"text\""))
        assertEquals(NavPrefs(), Navigation.normalize("[1,2]"))
        val n = Navigation.normalize("""{"pinned":["planned","nope","planned","myday","overdue"],"hidden":["overdue",3],"width":9999,"collapsed":["g1"],"moreOpen":true}""")
        assertEquals(listOf(PLANNED, MY_DAY), n.pinned) // unknown and duplicate removed, a hidden view is not also pinned
        assertEquals(listOf(OVERDUE), n.hidden)
        assertTrue(n.moreOpen)
        assertEquals(emptyList<SmartView>(), Navigation.normalize("""{"pinned":[]}""").pinned) // an explicit empty choice is kept
        assertFalse(Navigation.normalize("""{"moreOpen":"true","listsFirst":1}""").let { it.moreOpen || it.listsFirst })
    }

    @Test fun storesTheWebAppsFieldsAndReadsThemBack() {
        val p = NavPrefs(pinned = listOf(PLANNED, UPCOMING), hidden = listOf(COMPLETED), moreOpen = true, listsFirst = true)
        val stored = Navigation.encode(p)
        assertEquals("""{"v":1,"pinned":["planned","upcoming"],"hidden":["completed"],"moreOpen":true,"listsFirst":true}""", stored)
        assertEquals(p, Navigation.normalize(stored))
    }

    @Test fun pinsUnpinsHidesRestoresAndReordersViews() {
        var p = Navigation.pin(NavPrefs(), UPCOMING)
        assertEquals(listOf(MY_DAY, IMPORTANT, PLANNED, UPCOMING), p.pinned)
        p = Navigation.movePinned(p, UPCOMING, -1)
        assertEquals(listOf(MY_DAY, IMPORTANT, UPCOMING, PLANNED), p.pinned)
        assertSame(p, Navigation.movePinned(p, MY_DAY, -1))
        assertSame(p, Navigation.movePinned(p, PLANNED, 1))
        p = Navigation.hide(p, IMPORTANT)
        assertFalse(IMPORTANT in p.pinned)
        assertFalse(IMPORTANT in Navigation.moreViews(p))
        assertEquals(NavPrefs.Place.HIDDEN, p.placeOf(IMPORTANT))
        p = Navigation.show(p, IMPORTANT)
        assertTrue(IMPORTANT in Navigation.moreViews(p))
        p = Navigation.unpin(p, MY_DAY)
        assertEquals(MY_DAY, Navigation.moreViews(p)[0])
        p = Navigation.pin(Navigation.hide(p, ALL), ALL)
        assertFalse(ALL in p.hidden)
        assertEquals(NavPrefs.Place.TOP, p.placeOf(ALL))
        // The Settings choice.
        p = Navigation.place(p, ALL, NavPrefs.Place.MORE)
        assertEquals(NavPrefs.Place.MORE, p.placeOf(ALL))
        p = Navigation.place(Navigation.place(p, ALL, NavPrefs.Place.HIDDEN), ALL, NavPrefs.Place.MORE)
        assertEquals(NavPrefs.Place.MORE, p.placeOf(ALL))
        assertEquals(NavPrefs(), Navigation.reset())
    }

    @Test fun computesTheFewestPositionChangesForAMove() {
        val xs = listOf("a" to 1.0, "b" to 2.0, "c" to 3.0)
        assertEquals(listOf("c" to 1.0, "a" to 2.0, "b" to 3.0), Navigation.positionsAfterMove(xs, "c", "a"))
        assertEquals(listOf("b" to 1.0, "c" to 2.0, "a" to 3.0), Navigation.positionsAfterMove(xs, "a", null))
        assertEquals(emptyList<Pair<String, Double>>(), Navigation.positionsAfterMove(xs, "b", "c"))
        assertEquals(emptyList<Pair<String, Double>>(), Navigation.positionsAfterMove(xs, "zz", "a"))
        assertEquals(emptyList<Pair<String, Double>>(), Navigation.positionsAfterMove(xs, "a", "missing"))
        val ids = xs.map { it.first }
        assertEquals("a", Navigation.stepTarget(ids, "b", -1))
        assertEquals("c", Navigation.stepTarget(ids, "a", 1))
        assertEquals(null, Navigation.stepTarget(ids, "b", 1))
        assertEquals(Navigation.NO_MOVE, Navigation.stepTarget(ids, "a", -1))
        assertEquals(Navigation.NO_MOVE, Navigation.stepTarget(ids, "c", 1))
        assertEquals(Navigation.NO_MOVE, Navigation.stepTarget(ids, "zz", 1))
    }
}
