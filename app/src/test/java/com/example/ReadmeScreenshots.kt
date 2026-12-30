package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.OpenFinanceDatabase
import com.example.data.preferences.AccentPalette
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.FinanceRepository
import com.example.ui.screens.activity.ActivityScreen
import com.example.ui.screens.activity.ActivityViewModel
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.home.HomeViewModel
import com.example.ui.screens.insights.InsightsScreen
import com.example.ui.screens.insights.InsightsViewModel
import com.example.ui.screens.planning.PlanningScreen
import com.example.ui.screens.planning.PlanningViewModel
import com.example.ui.theme.OpenFinanceTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the main screens with the built-in demo data (no personal data) and saves PNGs to
 * app/build/readme-screenshots/, which are copied into docs/screenshots for the README.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi", application = Application::class)
class ReadmeScreenshots {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var db: OpenFinanceDatabase
    private lateinit var repo: FinanceRepository
    private lateinit var prefs: UserPreferencesRepository

    @Before
    fun setup() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OpenFinanceDatabase::class.java).allowMainThreadQueries().build()
        prefs = UserPreferencesRepository(context)
        repo = FinanceRepository(db.dao(), prefs, db)
        repo.ensureDefaultCategories()
        repo.loadDemoData()
    }

    @After
    fun teardown() = Unit // see ExampleRobolectricTest.teardown

    private fun shoot(name: String, dark: Boolean = false, content: @Composable () -> Unit, before: () -> Unit = {}) {
        compose.setContent {
            OpenFinanceTheme(darkTheme = dark, dynamicColor = false, accentPalette = AccentPalette.EMERALD_TEAL) { content() }
        }
        compose.waitForIdle()
        before()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        val out = File("build/readme-screenshots").apply { mkdirs() }
        File(out, "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun home() {
        val vm = HomeViewModel(repo, prefs)
        shoot("home", content = { HomeScreen(viewModel = vm, onNavigateToActivity = {}, onNavigateToInsights = {}, onNavigateToPlanning = {}, onNavigateToSettings = {}) })
    }

    @Test fun homeDark() {
        val vm = HomeViewModel(repo, prefs)
        shoot("home-dark", dark = true, content = { HomeScreen(viewModel = vm, onNavigateToActivity = {}, onNavigateToInsights = {}, onNavigateToPlanning = {}, onNavigateToSettings = {}) })
    }

    @Test fun activity() {
        val vm = ActivityViewModel(repo, prefs)
        shoot("activity", content = { ActivityScreen(viewModel = vm) })
    }

    @Test fun insights() {
        val vm = InsightsViewModel(repo, prefs, com.example.data.ai.ByokAiService())
        shoot("insights", content = { InsightsScreen(viewModel = vm) })
    }

    @Test fun planningCards() {
        val vm = PlanningViewModel(repo, prefs)
        shoot("planning-cards", content = { PlanningScreen(viewModel = vm) }) { compose.onNodeWithTag("planning_hub").performScrollToNode(hasText("utilization", substring = true)); compose.onAllNodes(hasText("utilization", substring = true)).onFirst().performClick() }
    }

    @Test fun planningLoans() {
        val vm = PlanningViewModel(repo, prefs)
        shoot("planning-loans", content = { PlanningScreen(viewModel = vm) }) { compose.onNodeWithTag("planning_hub").performScrollToNode(hasText("EMI ", substring = true)); compose.onAllNodes(hasText("EMI ", substring = true)).onFirst().performClick() }
    }
}
