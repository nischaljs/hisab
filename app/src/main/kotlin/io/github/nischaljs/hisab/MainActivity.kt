package io.github.nischaljs.hisab

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import io.github.nischaljs.hisab.lock.LockScreen
import io.github.nischaljs.hisab.lock.canLock
import io.github.nischaljs.hisab.lock.unlock
import io.github.nischaljs.hisab.ui.HisabTheme
import io.github.nischaljs.hisab.ui.LocalResumeCount
import io.github.nischaljs.hisab.ui.LocalTour
import io.github.nischaljs.hisab.ui.TourOverlay
import io.github.nischaljs.hisab.ui.TourState
import io.github.nischaljs.hisab.ui.TourStep
import io.github.nischaljs.hisab.ui.activity.ActivityScreen
import io.github.nischaljs.hisab.ui.budgets.BudgetsScreen
import io.github.nischaljs.hisab.ui.entry.AddEntrySheet
import io.github.nischaljs.hisab.ui.entry.EntrySheet
import io.github.nischaljs.hisab.ui.home.HomeScreen
import io.github.nischaljs.hisab.intake.READING_RULES
import io.github.nischaljs.hisab.intake.startInboxScan
import io.github.nischaljs.hisab.ui.settings.SettingsScreen
import io.github.nischaljs.hisab.ui.summary.MonthSummaryPage
import io.github.nischaljs.hisab.ui.setup.SetupScreen
import io.github.nischaljs.hisab.ui.tourTarget
import kotlinx.coroutines.delay

private const val RELOCK_AFTER_MS = 60_000L

private enum class Tab(val label: Int, @DrawableRes val icon: Int) {
    Home(R.string.tab_home, R.drawable.ic_home),
    Activity(R.string.tab_activity, R.drawable.ic_list),
    Budgets(R.string.tab_budgets, R.drawable.ic_budget),
    Settings(R.string.tab_settings, R.drawable.ic_settings),
}

class MainActivity : FragmentActivity() {

    private var locked by mutableStateOf(false)
    private var resumes by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        relockIfAway()
        locked = lockWanted() && !hisab.unlocked
        if (savedInstanceState == null) {
            hisab.intake.tidy()
            if (hisab.prefs.inboxScanned && hisab.prefs.readingRules < READING_RULES) startInboxScan(this)
        }
        setContent {
            HisabTheme {
                CompositionLocalProvider(LocalResumeCount provides resumes) {
                    var onboarded by rememberSaveable { mutableStateOf(hisab.prefs.onboarded) }
                    when {
                        locked -> {
                            LaunchedEffect(Unit) { askToUnlock() }
                            LockScreen(::askToUnlock)
                        }
                        !onboarded -> SetupScreen {
                            hisab.prefs.onboarded = true
                            onboarded = true
                        }
                        else -> AppShell()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) hisab.leftAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        relockIfAway()
        if (lockWanted() && !hisab.unlocked) locked = true
    }

    private fun relockIfAway() {
        val leftAt = hisab.leftAt
        if (leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > RELOCK_AFTER_MS) hisab.unlocked = false
        hisab.leftAt = 0
    }

    private fun lockWanted() = hisab.prefs.lockEnabled && canLock()

    private fun askToUnlock() = unlock(getString(R.string.lock_title)) {
        hisab.unlocked = true
        locked = false
    }
}

private val TOUR = listOf(
    TourStep("review", R.string.tour_review_title, R.string.tour_review_body),
    TourStep("spent", R.string.tour_spent_title, R.string.tour_spent_body),
    TourStep("add", R.string.tour_add_title, R.string.tour_add_body),
    TourStep("tabs", R.string.tour_tabs_title, R.string.tour_tabs_body),
)

@Composable
private fun AppShell() {
    val app = LocalContext.current.hisab
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var openEntry by rememberSaveable { mutableStateOf<Long?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var summaryMonthsAgo by rememberSaveable { mutableStateOf<Int?>(null) }
    var touring by remember { mutableStateOf(false) }
    val tour = remember { TourState() }
    BackHandler(enabled = summaryMonthsAgo != null) { summaryMonthsAgo = null }

    LaunchedEffect(tab) {
        if (tab == Tab.Home && !app.prefs.tourSeen) {
            delay(700)
            tour.step = 0
            touring = true
        }
    }

    CompositionLocalProvider(LocalTour provides tour) {
        Box(Modifier.fillMaxSize()) {
            Scaffold(
                bottomBar = {
                    NavigationBar(Modifier.tourTarget("tabs")) {
                        Tab.entries.forEach { item ->
                            NavigationBarItem(
                                selected = tab == item,
                                onClick = {
                                    tab = item
                                    summaryMonthsAgo = null
                                },
                                icon = { Icon(painterResource(item.icon), null) },
                                label = { Text(stringResource(item.label)) },
                            )
                        }
                    }
                },
                floatingActionButton = {
                    if (summaryMonthsAgo == null && (tab == Tab.Home || tab == Tab.Activity)) {
                        FloatingActionButton(onClick = { adding = true }, modifier = Modifier.tourTarget("add")) {
                            Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_title))
                        }
                    }
                },
            ) { padding ->
                val direction = LocalLayoutDirection.current
                val content = PaddingValues(
                    start = padding.calculateStartPadding(direction),
                    end = padding.calculateEndPadding(direction),
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + 88.dp,
                )
                val openSummary: (Int) -> Unit = { summaryMonthsAgo = it }
                val shownSummary = summaryMonthsAgo
                if (shownSummary != null) {
                    MonthSummaryPage(content, shownSummary) { summaryMonthsAgo = null }
                } else when (tab) {
                    Tab.Home -> HomeScreen(content, onOpenEntry = { openEntry = it }, onSeeAll = { tab = Tab.Activity }, onOpenSummary = openSummary)
                    Tab.Activity -> ActivityScreen(content, onOpenEntry = { openEntry = it }, onOpenSummary = openSummary)
                    Tab.Budgets -> BudgetsScreen(content)
                    Tab.Settings -> SettingsScreen(content, onShowTour = {
                        app.prefs.tourSeen = false
                        tab = Tab.Home
                    })
                }
            }
            if (touring && tab == Tab.Home && summaryMonthsAgo == null) {
                TourOverlay(tour, TOUR) {
                    touring = false
                    app.prefs.tourSeen = true
                }
            }
        }
    }

    openEntry?.let { EntrySheet(it) { openEntry = null } }
    if (adding) AddEntrySheet { adding = false }
}
