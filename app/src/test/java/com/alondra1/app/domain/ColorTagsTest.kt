package com.alondra1.app.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

/** Color tags (AL1-SPEC-0023 §6) against the shared cases (heygenda-backend contract/fixtures/color-tags-v1.json, mirrored). */
class ColorTagsTest {
    private val fixture = Json.parseToJsonElement(
        javaClass.classLoader!!.getResource("color-tags-v1/color-tags-v1.json")!!.readText(),
    ).jsonObject

    private fun color(e: kotlinx.serialization.json.JsonElement?): String? = if (e == null || e is JsonNull) null else e.jsonPrimitive.content

    @Test fun thePaletteAndItsOrderAreTheSharedOnes() {
        assertEquals(fixture["palette"]!!.jsonArray.map { it.jsonPrimitive.content }, ColorTag.entries.map { it.id })
    }

    @Test fun tagNamesMatchExactlyAfterTrimmingAndIgnoringCase() {
        for (case in fixture["names"]!!.jsonArray) {
            val name = case.jsonObject["name"]!!.jsonPrimitive.content
            assertEquals("'$name'", color(case.jsonObject["color"]), ColorTags.colorOf(name)?.id)
        }
    }

    @Test fun theFirstColorInPaletteOrderWinsWhateverTheTagOrder() {
        for (case in fixture["tasks"]!!.jsonArray) {
            val tags = case.jsonObject["tags"]!!.jsonArray.map { it.jsonPrimitive.content }
            assertEquals(tags.toString(), color(case.jsonObject["color"]), ColorTags.effective(tags)?.id)
            assertEquals(tags.toString(), color(case.jsonObject["color"]), ColorTags.effective(tags.reversed())?.id)
        }
    }
}
