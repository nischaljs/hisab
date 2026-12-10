package io.github.nischaljs.hisab

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

// Run by scripts/e2e.sh, which sends the first bank SMS between these two tests.
@RunWith(AndroidJUnit4::class)
class SetupTest {

    private val robot = HisabRobot()

    @Test
    fun opensOnWelcome() {
        robot.launch()
        robot.waitFor("Everything stays on this phone")
    }

    @Test
    fun walksSetupAndTeachesFirstMessage() {
        robot.launch()
        robot.tap("Next")
        robot.tap("Allow SMS access")
        robot.waitFor("Here is what Hisab found")
        robot.tap("Next")
        robot.waitFor("Track payments from")
        robot.tap("Yes, track it")
        robot.waitFor("Your categories")
        // Until the list loads, the add buttons sit at the top and move down when it does.
        robot.waitFor("Food & dining")
        robot.scrollUntilVisible("+ New spending category")
        robot.tap("+ New spending category")
        robot.typeText("Momo")
        robot.tap("Save")
        robot.scrollUntilVisible("Looks good")
        robot.tap("Looks good")
        robot.waitFor("Is this right?")
        robot.waitFor("BHATBHATENI")
        robot.tap("Yes, that is right")
        robot.waitFor("What was it for?")
        robot.scrollUntilVisible("Momo")
        robot.tap("Momo")
        robot.waitFor("Learned")
        robot.tap("Next")
        robot.tap("Later")
        robot.waitFor("All set")
        robot.tap("Open Hisab")
        robot.tap("Skip")
        robot.waitUntilGone("Skip")
        robot.waitFor("−Rs 450")
    }
}
