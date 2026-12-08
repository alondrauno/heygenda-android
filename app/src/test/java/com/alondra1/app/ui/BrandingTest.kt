package com.alondra1.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alondra1.app.TestApp
import com.alondra1.app.TestSupport
import com.alondra1.app.data.settings.ThemeMode
import com.alondra1.app.design.Brand
import com.alondra1.app.navigation.HeyGendaRoot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Branding in the app (D-029, AL1-SPEC-0026 BRAND-07, 09, 20): compact headers show the two-tone text wordmark and no
 * bird, in the platform's title size inside the 48 dp header row; "Hey" uses the primary text token and "Genda" the
 * accent-text (link) token of each theme. The approved bird stays on the welcome screen.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class, qualifiers = "w360dp-h640dp")
class BrandingTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun count(tag: String) = rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().size

    @Test fun welcomeShowsTheBirdWithItsName() {
        rule.setContent { HeyGendaRoot(TestSupport.container()) }
        rule.waitUntilAtLeastOneExists(hasTestTag("startEmpty"), 5_000)
        val bird = rule.onNodeWithTag("brandBird").fetchSemanticsNode()
        assertEquals(listOf("Hey Genda logo: a singing bird"), bird.config.getOrNull(SemanticsProperties.ContentDescription))
    }

    @Test fun compactHeadersShowTheTwoToneWordmarkAndNoBird() {
        val c = TestSupport.container()
        runBlocking { c.settings.setOnboardingComplete() }
        rule.setContent { HeyGendaRoot(c) }
        for (tab in listOf("My Day", "Planned", "Lists")) {
            rule.waitUntilAtLeastOneExists(hasTestTag("tab:$tab"), 5_000)
            rule.onNodeWithTag("tab:$tab").performClick()
            rule.waitUntilAtLeastOneExists(hasTestTag("wordmark"), 5_000)
            rule.waitForIdle()
            for ((mode, hey, genda) in listOf(
                Triple(ThemeMode.LIGHT, Brand.Text, Brand.Link),
                Triple(ThemeMode.DARK, Brand.TextDark, Brand.Accent),
            )) {
                runBlocking { c.settings.setTheme(mode) }
                rule.waitForIdle()
                assertEquals("$tab: one wordmark", 1, count("wordmark"))
                assertEquals("$tab: no bird in the header", 0, count("brandBird"))
                val node = rule.onNodeWithTag("wordmark").fetchSemanticsNode()
                val text = node.config.getOrNull(SemanticsProperties.Text)!!.single()
                assertEquals("Hey Genda", text.text)
                fun colorOf(word: String): Color {
                    val start = text.text.indexOf(word)
                    return text.spanStyles.single { it.start <= start && it.end >= start + word.length }.item.color
                }
                assertEquals("$tab $mode: Hey", hey, colorOf("Hey"))
                assertEquals("$tab $mode: Genda", genda, colorOf("Genda"))
                // The header row keeps its 48 dp height: the wordmark fits inside it.
                val height = node.boundsInRoot.height / rule.density.density
                assertTrue("$tab: wordmark is $height dp tall", height <= 48f)
            }
        }
    }

    @Test
    @Config(fontScale = 2.0f)
    fun theWordmarkFitsTheHeaderRowAtTheLargestFont() {
        val c = TestSupport.container()
        runBlocking { c.settings.setOnboardingComplete() }
        rule.setContent { HeyGendaRoot(c) }
        rule.waitUntilAtLeastOneExists(hasTestTag("wordmark"), 5_000)
        val height = rule.onNodeWithTag("wordmark").fetchSemanticsNode().boundsInRoot.height
        assertTrue("wordmark ${height / rule.density.density} dp", height <= with(rule.density) { 48.dp.toPx() })
    }
}
