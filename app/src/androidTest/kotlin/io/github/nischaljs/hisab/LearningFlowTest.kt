package io.github.nischaljs.hisab

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

// Run by scripts/e2e.sh after setup, once the second SMS is sent.
@RunWith(AndroidJUnit4::class)
class LearningFlowTest {

    private val robot = HisabRobot()

    @Test
    fun readsSecondMessageAutomatically() {
        robot.launch()
        robot.waitFor("SALEWA SHOP")
        robot.waitFor("Rs 9,050.50")
    }
}
