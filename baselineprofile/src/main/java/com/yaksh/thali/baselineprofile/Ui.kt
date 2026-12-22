package com.yaksh.thali.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

/** The app under test. The plugin passes it as `targetAppId`; the fallback is the release id. */
internal val TARGET_PACKAGE: String =
    InstrumentationRegistry.getArguments().getString("targetAppId") ?: "com.yaksh.thali"

/*
 * Selectors, all from the app's own strings (no test tags in the app):
 * - Onboarding's top bar has a "Skip" TextButton (ui/onboarding/OnboardingScreen.kt).
 * - Tabs are drawn as Text(" ${label}") with a leading space, so text is matched loosely; on a
 *   narrow screen an unselected tab shows only its icon, with the label as contentDescription
 *   (ui/ThaliApp.kt, Tab: "Today", "History", "You").
 * - Today's input bar is the screen's only text field: Compose reports it as an EditText.
 *   Its send button's description is "Log it" (ui/today/InputBar.kt).
 * - With no model (an AVD has no Nano and no keys) sending opens the food search sheet, titled
 *   "Add a food" (ui/item/ItemSheet.kt, AddFoodSheet).
 */
private fun tabText(label: String): BySelector = By.text(Pattern.compile("\\s*" + Pattern.quote(label)))

internal fun MacrobenchmarkScope.findTab(label: String): UiObject2? =
    device.findObject(tabText(label)) ?: device.findObject(By.desc(label))

/** Waits for either onboarding or the tab bar. First run (no prefs at all): taps Skip. */
internal fun MacrobenchmarkScope.passOnboarding() {
    val deadline = System.currentTimeMillis() + 15_000
    while (System.currentTimeMillis() < deadline) {
        device.findObject(By.text("Skip"))?.let { skip ->
            skip.click()
            device.wait(Until.hasObject(tabText("Today")), 5_000)
            return
        }
        if (findTab("Today") != null) return
        Thread.sleep(200)
    }
    error("Neither onboarding nor the tab bar appeared")
}

/** Today: type a meal, send it, close the search sheet it opens if there's no model. */
internal fun MacrobenchmarkScope.logAMeal() {
    val field = device.wait(Until.findObject(By.clazz("android.widget.EditText")), 5_000) ?: return
    field.click()
    device.waitForIdle()
    field.text = "2 roti, dal tadka"
    device.waitForIdle()
    val send = device.wait(Until.findObject(By.desc("Log it")), 2_000)
    if (send != null) send.click() else device.pressEnter()

    // No model: the sentence becomes a search. A real parse (Nano or a key) shows no sheet instead.
    if (device.wait(Until.hasObject(By.text("Add a food")), 5_000) == true) {
        // Let the search for "roti dal tadka" run and its results draw.
        Thread.sleep(1_000)
        device.waitForIdle()
        // The first Back may only hide the keyboard. Never press Back once the sheet is gone: on
        // Today that would leave the app.
        repeat(3) {
            if (!device.hasObject(By.text("Add a food"))) return@repeat
            device.pressBack()
            device.wait(Until.gone(By.text("Add a food")), 1_500)
        }
    } else {
        device.waitForIdle()
    }
}

/** Opens a tab and scrolls through it, if it scrolls. */
internal fun MacrobenchmarkScope.visitTab(label: String) {
    val tab = device.wait(Until.findObject(tabText(label)), 3_000) ?: findTab(label) ?: return
    tab.click()
    device.waitForIdle()
    Thread.sleep(500)
    val list = device.wait(Until.findObject(By.scrollable(true)), 2_000) ?: return
    // Keeps the gesture clear of the system's back-swipe edges and the floating tab bar.
    list.setGestureMargin(device.displayWidth / 5)
    list.fling(Direction.DOWN)
    device.waitForIdle()
    list.fling(Direction.UP)
    device.waitForIdle()
}
