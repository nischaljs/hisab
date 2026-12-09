package io.github.nischaljs.hisab

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

// Run by scripts/e2e.sh, which sends each SMS to the emulator before the matching test.
@RunWith(AndroidJUnit4::class)
class LearningFlowTest {

    private val robot = HisabRobot()

    @Test
    fun confirmsFirstMessage() {
        robot.launch()
        robot.waitFor("Check 1 message")
        robot.scrollUntilVisible("Save")
        robot.tap("Save")
        robot.waitUntilGone("Check 1 message")
        robot.waitFor("−Rs 450")
    }

    @Test
    fun readsSecondMessageAutomatically() {
        robot.launch()
        robot.waitFor("SALEWA SHOP")
        robot.waitFor("Rs 9,050.50")
    }
}
