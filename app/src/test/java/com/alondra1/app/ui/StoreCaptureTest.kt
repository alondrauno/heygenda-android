package com.alondra1.app.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alondra1.app.AppContainer
import com.alondra1.app.HeyGendaApp
import com.alondra1.app.MainActivity
import com.alondra1.app.TestApp
import com.alondra1.app.TestSupport
import com.alondra1.app.cloud.discovery.BuildEnvironment
import com.alondra1.app.data.settings.BackgroundCatalog
import com.alondra1.app.data.settings.BackgroundSettings
import com.alondra1.app.data.settings.ThemeMode
import com.alondra1.app.navigation.HeyGendaRoot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * Google Play phone screenshots, prepared only (AL1-SPEC-0026 BRAND-13, BRAND-16; never uploaded by this repository):
 * the real app UI drawn by Robolectric on a 360×640 dp phone at xxhdpi, so each picture is 1080×1920 px (9:16, the
 * size Google Play recommends), in the light and the dark theme, with the shared synthetic dataset and the approved
 * mountain background (as MarketingCaptureTest). Prod flavor only (no DEV badge); skipped in the dev flavor.
 *
 * Written to `app/build/outputs/store/phone/android-<screen>-<theme>-en.png` (uploaded by CI in the reports artifact):
 * `./gradlew testProdDebugUnitTest --tests "com.alondra1.app.ui.Store*" --rerun`.
 *
 * Not captured, because the Android app does not have them without a cloud account: Shared lists and Plan for me need
 * a signed-in Hey Genda account; Mail and Notes are not Android modules.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class, qualifiers = "w360dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StoreCaptureTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val container get() = (rule.activity.application as HeyGendaApp).container
    private fun idle(ms: Long = 100) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun waitFor(tag: String) = try {
        rule.waitUntil(10_000) { idle(); rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }
    } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
        throw AssertionError("timed out waiting for the node tagged '$tag'", e)
    }

    private fun tap(tag: String) { waitFor(tag); rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick); rule.waitForIdle() }

    private fun scrollTo(list: String, tag: String) {
        waitFor(list)
        rule.waitUntil(10_000) { idle(); runCatching { rule.onNodeWithTag(list).performScrollToNode(hasTestTag(tag)) }.isSuccess }
        waitFor(tag)
    }

    private fun openList() { tap("tab:Lists"); scrollTo("destinations", "list:Summer vacation"); tap("list:Summer vacation"); waitFor("task:Check passports") }

    @Test fun myDay() = shoot("my-day") { waitFor("task:Read two chapters of my book") }
    @Test fun planned() = shoot("planned") { tap("tab:Planned"); waitFor("task:Buy groceries for the week") }
    @Test fun calendarMonth() = shoot("calendar-month", calendar = true) { tap("tab:Planned"); waitFor("dayHeading") }
    @Test fun calendarAgenda() = shoot("calendar-agenda", calendar = true, agenda = true) { tap("tab:Planned"); waitFor("agenda") }
    @Test fun lists() = shoot("lists") { tap("tab:Lists"); waitFor("list:Summer vacation") }
    @Test fun list() = shoot("list") { openList() }
    @Test fun taskDetails() = shoot("task-details") { openList(); scrollTo("taskList", "task:Make a packing list"); tap("task:Make a packing list"); waitFor("taskTitle") }
    @Test fun taskCreation() = shoot("task-creation") {
        openList(); tap("composer"); waitFor("quickAdd")
        rule.onNodeWithTag("quickAdd").performTextInput("Buy a travel adapter")
    }
    @Test fun settings() = shoot("settings") {
        waitFor("tab:My Day")
        rule.onNodeWithContentDescription("Account and settings").performSemanticsAction(SemanticsActions.OnClick)
        waitFor("tagSettings")
    }

    private fun shoot(screen: String, calendar: Boolean = false, agenda: Boolean = false, open: () -> Unit) {
        assumeFalse("store screenshots come from the prod flavor (no DEV badge)", BuildEnvironment.isDev)
        SyntheticDataset.seed(container)
        runBlocking {
            container.settings.setBackground(BackgroundSettings(image = BackgroundCatalog.DEFAULT))
            container.settings.setPlannedCalendar(calendar)
            container.settings.setCalendarAgenda(agenda)
        }
        open()
        for ((mode, theme) in listOf(ThemeMode.LIGHT to "light", ThemeMode.DARK to "dark")) {
            runBlocking { container.settings.setTheme(mode) }
            if (screen != "settings") waitFor("workspace-background") // the picture is decoded off the main thread
            idle(600); rule.waitForIdle()
            storeShot(rule.activity, "android-$screen-$theme-en")
        }
    }
}

/** The welcome screen of the first run (no data yet), with the approved bird. */
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class, qualifiers = "w360dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StoreWelcomeCaptureTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun welcome() {
        assumeFalse("store screenshots come from the prod flavor (no DEV badge)", BuildEnvironment.isDev)
        val c: AppContainer = TestSupport.container()
        rule.setContent { HeyGendaRoot(c) }
        for ((mode, theme) in listOf(ThemeMode.LIGHT to "light", ThemeMode.DARK to "dark")) {
            runBlocking { c.settings.setTheme(mode) }
            rule.waitUntil(10_000) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
                rule.onAllNodes(hasTestTag("brandBird")).fetchSemanticsNodes().isNotEmpty()
            }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600)); rule.waitForIdle()
            storeShot(rule.activity, "android-welcome-$theme-en")
        }
    }
}

private fun storeShot(activity: Activity, name: String) {
    val view = activity.window.decorView
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    activity.runOnUiThread { view.draw(Canvas(bitmap)) }
    shadowOf(Looper.getMainLooper()).idle()
    assertEquals("$name: Google Play phone size", 1080 to 1920, bitmap.width to bitmap.height)
    val dir = File("build/outputs/store/phone").apply { mkdirs() }
    File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
}
