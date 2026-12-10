package io.github.nischaljs.hisab

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.nischaljs.hisab.calendar.BikramSambat
import java.time.LocalDate
import org.junit.Test
import org.junit.runner.RunWith

// Run by scripts/e2e.sh after setup; each test follows the SMS it needs.
@RunWith(AndroidJUnit4::class)
class LearningFlowTest {

    private val robot = HisabRobot()

    @Test
    fun readsSecondMessageAutomatically() {
        robot.launch()
        robot.waitFor("SALEWA SHOP")
        robot.waitFor("−Rs 1,200")
    }

    @Test
    fun savesClearMessageWithoutAsking() {
        robot.launch()
        robot.waitFor("−Rs 75")
        robot.waitUntilGone("Check 1 message")
    }

    @Test
    fun walletLoadIsATransferNotSpending() {
        robot.launch()
        robot.waitFor("eSewa Load")
        robot.waitFor("−Rs 500")
        robot.waitFor("Rs 1,725")
        robot.waitUntilGone("Check 1 message")
    }

    @Test
    fun showsMonthInBikramSambat() {
        val today = BikramSambat.fromGregorian(LocalDate.now())!!
        robot.launch()
        robot.waitFor("Spent in ${BikramSambat.monthName(today.month)} ${today.year}")
    }
}
