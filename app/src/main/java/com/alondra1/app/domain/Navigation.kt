package com.alondra1.app.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Navigation preferences of the Lists screen (AL1-SPEC-0024 §4), the same model as the web app's sidebar
 * (heygenda-web src/domain/navigation.ts): which smart views sit at the top ([pinned], in the person's order), which
 * are [hidden], whether "More views" is open, and whether the person's lists come before the pinned views. Kept on this
 * device (there is no preference sync in the backend). List and group order is not here: it is their own synced
 * `position`; a group's collapsed state is kept on the device with the group (ListGroupEntity.collapsed).
 */
data class NavPrefs(
    val pinned: List<SmartView> = DEFAULT_PINNED,
    val hidden: List<SmartView> = emptyList(),
    val moreOpen: Boolean = false,
    val listsFirst: Boolean = false,
) {
    /** Where a view appears. */
    enum class Place { TOP, MORE, HIDDEN }

    fun placeOf(view: SmartView): Place = when (view) {
        in pinned -> Place.TOP
        in hidden -> Place.HIDDEN
        else -> Place.MORE
    }

    companion object {
        val DEFAULT_PINNED = listOf(SmartView.MY_DAY, SmartView.IMPORTANT, SmartView.PLANNED)
    }
}

/** The web app's view ids (stored and compared across clients), in the standard order. */
val SmartView.navId: String
    get() = when (this) {
        SmartView.MY_DAY -> "myday"
        SmartView.IMPORTANT -> "important"
        SmartView.PLANNED -> "planned"
        SmartView.UPCOMING -> "upcoming"
        SmartView.OVERDUE -> "overdue"
        SmartView.ALL -> "all"
        SmartView.COMPLETED -> "completed"
        SmartView.UNSCHEDULED -> "unscheduled"
    }

object Navigation {
    private fun viewOf(id: String?): SmartView? = SmartView.entries.firstOrNull { it.navId == id }

    /** Accepts anything (old, partial or damaged settings) and returns valid preferences; unknown values fall back to defaults. */
    fun normalize(raw: String?): NavPrefs {
        val obj = raw?.let { runCatching { Json.parseToJsonElement(it) }.getOrNull() } as? JsonObject ?: return NavPrefs()
        fun views(e: JsonElement?): List<SmartView>? = (e as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.contentOrNull?.let(::viewOf) }?.distinct()
        val hidden = views(obj["hidden"]) ?: emptyList()
        val pinned = (views(obj["pinned"]) ?: NavPrefs.DEFAULT_PINNED).filter { it !in hidden }
        fun flag(name: String) = (obj[name] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true
        return NavPrefs(pinned = pinned, hidden = hidden, moreOpen = flag("moreOpen"), listsFirst = flag("listsFirst"))
    }

    /** The stored form: the web app's JSON fields (v, pinned, hidden, moreOpen, listsFirst). */
    fun encode(p: NavPrefs): String = buildJsonObject {
        put("v", 1)
        putJsonArray("pinned") { p.pinned.forEach { add(JsonPrimitive(it.navId)) } }
        putJsonArray("hidden") { p.hidden.forEach { add(JsonPrimitive(it.navId)) } }
        put("moreOpen", p.moreOpen)
        put("listsFirst", p.listsFirst)
    }.toString()

    /** Views under "More views": neither pinned nor hidden, in the standard order. */
    fun moreViews(p: NavPrefs): List<SmartView> = SmartView.entries.filter { it !in p.pinned && it !in p.hidden }

    fun pin(p: NavPrefs, v: SmartView): NavPrefs = if (v in p.pinned) p else p.copy(pinned = p.pinned + v, hidden = p.hidden - v)

    fun unpin(p: NavPrefs, v: SmartView): NavPrefs = p.copy(pinned = p.pinned - v)

    fun hide(p: NavPrefs, v: SmartView): NavPrefs = p.copy(pinned = p.pinned - v, hidden = if (v in p.hidden) p.hidden else p.hidden + v)

    fun show(p: NavPrefs, v: SmartView): NavPrefs = p.copy(hidden = p.hidden - v)

    /** Puts a view at the top, under More views or hidden (the Settings choice). */
    fun place(p: NavPrefs, v: SmartView, to: NavPrefs.Place): NavPrefs = when (to) {
        NavPrefs.Place.TOP -> pin(p, v)
        NavPrefs.Place.HIDDEN -> hide(p, v)
        NavPrefs.Place.MORE -> unpin(show(p, v), v)
    }

    fun movePinned(p: NavPrefs, v: SmartView, delta: Int): NavPrefs {
        val i = p.pinned.indexOf(v)
        val j = i + delta
        if (i < 0 || j < 0 || j >= p.pinned.size) return p
        val pinned = p.pinned.toMutableList()
        pinned[i] = pinned[j].also { pinned[j] = pinned[i] }
        return p.copy(pinned = pinned)
    }

    /** Back to the defaults (My Day, Important, Planned on top; nothing hidden; lists after the views). */
    fun reset(): NavPrefs = NavPrefs()

    /**
     * New positions after moving [id] within [ordered] (the items as shown, in one scope: the ungrouped lists, one
     * group's lists, or the groups) so that it ends up just before [beforeId] (null: at the end). Returns only the
     * items whose position changes, numbered 1..n in the new order, so a move writes as few records as possible.
     */
    fun positionsAfterMove(ordered: List<Pair<String, Double>>, id: String, beforeId: String?): List<Pair<String, Double>> {
        if (id == beforeId || ordered.none { it.first == id }) return emptyList()
        val rest = ordered.filter { it.first != id }
        val moved = ordered.first { it.first == id }
        val at = if (beforeId == null) rest.size else rest.indexOfFirst { it.first == beforeId }
        if (at < 0) return emptyList()
        val next = rest.subList(0, at) + moved + rest.subList(at, rest.size)
        return next.mapIndexedNotNull { i, (itemId, old) -> (i + 1.0).takeIf { it != old }?.let { itemId to it } }
    }

    /**
     * The id the item should be placed before to move it one step up (-1) or down (+1); [NO_MOVE] when it cannot move,
     * null for "at the end".
     */
    fun stepTarget(ordered: List<String>, id: String, delta: Int): String? {
        val i = ordered.indexOf(id)
        if (i < 0) return NO_MOVE
        if (delta < 0) return if (i == 0) NO_MOVE else ordered[i - 1]
        if (i == ordered.size - 1) return NO_MOVE
        return if (i + 2 < ordered.size) ordered[i + 2] else null
    }

    /** [stepTarget]'s "cannot move" answer (an id no item has). */
    const val NO_MOVE = "\u0000"
}
