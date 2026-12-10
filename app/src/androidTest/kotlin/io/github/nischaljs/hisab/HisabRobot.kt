package io.github.nischaljs.hisab

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

private const val WAIT_MS = 20_000L

class HisabRobot {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val app = instrumentation.targetContext.packageName

    fun launch() {
        val context = instrumentation.targetContext
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
    }

    fun waitFor(text: String): UiObject2 {
        val found = device.wait(Until.findObject(inApp(text)), WAIT_MS)
        assertNotNull("Expected to see \"$text\". On screen: ${onScreen()}", found)
        return found
    }

    // Only the app's own windows, so a notification showing the SMS text never counts.
    private fun inApp(text: String) = By.pkg(app).textContains(text)

    private fun onScreen(): String = device.findObjects(By.text(Pattern.compile(".+"))).joinToString(" | ") { runCatching { it.text }.getOrDefault("?") }

    fun typeText(text: String) {
        val field = device.wait(Until.findObject(By.pkg(app).clazz("android.widget.EditText")), WAIT_MS)
        assertNotNull("Expected a text field", field)
        field.text = text
    }

    fun waitUntilGone(text: String) {
        assertTrue("Expected \"$text\" to go away", device.wait(Until.gone(inApp(text)), WAIT_MS))
    }

    // The screen can redraw between finding and clicking, so find again and retry.
    fun tap(text: String) {
        repeat(3) { attempt ->
            try {
                device.waitForIdle()
                waitFor(text).click()
                return
            } catch (e: StaleObjectException) {
                if (attempt == 2) throw e
            }
        }
    }

    // A scroll can fling past the item, so the search goes down, then back up.
    fun scrollUntilVisible(text: String) {
        val target = By.pkg(app).text(text)
        val list = By.pkg(app).scrollable(true)
        repeat(12) { attempt ->
            if (device.hasObject(target)) return
            val scrollable = runCatching { device.findObject(list) }.getOrNull()
            val direction = if (attempt % 2 == 0) Direction.DOWN else Direction.UP
            if (scrollable == null) device.wait(Until.hasObject(list), 1_000)
            else runCatching { scrollable.scrollUntil(direction, Until.hasObject(target)) }
            device.waitForIdle()
        }
        waitFor(text)
    }
}
