package io.github.nischaljs.hisab

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith

// Run by scripts/e2e.sh after setup. The system file picker is not driven here.
@RunWith(AndroidJUnit4::class)
class ExportTest {

    private val robot = HisabRobot()

    @Test
    fun warnsBeforeExportingToCsv() {
        robot.launch()
        robot.tap("Settings")
        robot.scrollUntilVisible("Export to CSV")
        robot.tap("Export to CSV")
        robot.waitFor("This file is not encrypted")
        robot.tap("Cancel")
        robot.waitUntilGone("This file is not encrypted")
        robot.waitFor("Export to CSV")
    }
}
