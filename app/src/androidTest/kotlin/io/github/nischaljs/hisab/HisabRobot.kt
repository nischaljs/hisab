package io.github.nischaljs.hisab

import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

private const val WAIT_MS = 20_000L

class HisabRobot {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)

    fun launch() {
        val context = instrumentation.targetContext
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
    }

    fun waitFor(text: String): UiObject2 {
        val found = device.wait(Until.findObject(By.textContains(text)), WAIT_MS)
        assertNotNull("Expected to see \"$text\"", found)
        return found
    }

    fun waitUntilGone(text: String) {
        assertTrue("Expected \"$text\" to go away", device.wait(Until.gone(By.textContains(text)), WAIT_MS))
    }

    fun tap(text: String) = waitFor(text).click()

    fun scrollToEnd() {
        runCatching { UiScrollable(UiSelector().scrollable(true)).scrollToEnd(5) }
        device.waitForIdle()
    }
}
