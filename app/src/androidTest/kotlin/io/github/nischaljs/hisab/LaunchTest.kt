package io.github.nischaljs.hisab

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LaunchTest {

    private val robot = HisabRobot()

    @Test
    fun onboardsToEmptyHome() {
        robot.launch()
        robot.tap("Get started")
        robot.tap("Skip for now")
        robot.waitFor("No entries yet")
        robot.waitFor("Cash")
        robot.tap("Skip")
        robot.waitUntilGone("Skip")
    }
}
