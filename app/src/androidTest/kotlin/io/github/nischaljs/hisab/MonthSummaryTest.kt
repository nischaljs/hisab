package io.github.nischaljs.hisab

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

// Run by scripts/e2e.sh after LearningFlowTest: Rs 450 in Momo, Rs 1,200 and Rs 75 in Other spending, and an eSewa load.
@RunWith(AndroidJUnit4::class)
class MonthSummaryTest {

    private val robot = HisabRobot()

    @Test
    fun showsThisMonthFromActivity() {
        robot.launch()
        robot.tap("Activity")
        robot.tap("Month summary")
        robot.waitFor("Spending by category")
        robot.waitFor("Rs 1,725")
        robot.scrollUntilVisible("Momo")
        robot.waitFor("Rs 450")
        robot.waitFor("26%")
        robot.scrollUntilVisible("Other spending")
        robot.waitFor("Rs 1,275")
        robot.waitUntilGone("eSewa")
        robot.waitUntilGone("Income by category")
    }
}
