package com.alondra1.app.domain

/**
 * Color tags (AL1-SPEC-0023 §6), the same rule as the other clients (heygenda-web src/domain/colorTags.ts; shared cases
 * in heygenda-backend contract/fixtures/color-tags-v1.json): a normal tag whose name, trimmed and compared
 * case-insensitively, exactly equals a palette name paints the task label; "grey" is "gray". Ordinary tags keep their
 * behavior. With several color tags the first in palette order wins, whatever order the tags arrived in. Presentation
 * only: color is never priority, state or permission, and the color name is always said or shown with it.
 */
enum class ColorTag(val label: String) {
    RED("Red"), ORANGE("Orange"), YELLOW("Yellow"), GREEN("Green"), TEAL("Teal"), CYAN("Cyan"), BLUE("Blue"),
    PURPLE("Purple"), PINK("Pink"), GRAY("Gray"), BLACK("Black");

    /** The canonical English name (the stable identifier across clients). */
    val id: String get() = name.lowercase()
}

object ColorTags {
    private val aliases = mapOf("grey" to ColorTag.GRAY)

    /** The palette color a tag name stands for, or null for an ordinary tag. */
    fun colorOf(tagName: String): ColorTag? {
        val key = tagName.trim().lowercase(java.util.Locale.ROOT)
        return ColorTag.entries.firstOrNull { it.id == key } ?: aliases[key]
    }

    /** The effective color of an item from its tag names: the first recognized color in palette order. */
    fun effective(tagNames: Iterable<String>): ColorTag? = tagNames.mapNotNull(::colorOf).minByOrNull { it.ordinal }
}
