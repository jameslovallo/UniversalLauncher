package com.example.ui.screens

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.up
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.MainActivity
import com.example.data.local.AppDatabase
import com.example.data.model.GameItem
import com.example.data.model.GameType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end check for the app-drawer letter rail in the default text-list layout:
 * opening the drawer and tapping a letter must jump the LazyColumn to that section.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xhdpi")
class DashboardLetterRailListTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun seedDatabase() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        // Clear prefs so favorites_layout falls back to TEXT (the reported mode).
        app.getSharedPreferences("nexus_launcher_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val db = AppDatabase.getDatabase(app)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
            val dao = db.gameDao()
            for (letter in 'A'..'P') {
                for (i in 1..2) {
                    val id = "app_${letter}_$i"
                    dao.insertGame(
                        GameItem(
                            id = id,
                            title = "$letter App $i",
                            type = GameType.INSTALLED_APP,
                            isGame = false,
                            packageName = "com.example.$id"
                        )
                    )
                }
            }
            // A few favorites so the home page has content; they are excluded from the drawer.
            for (i in 1..4) {
                dao.insertGame(
                    GameItem(
                        id = "fav_$i",
                        title = "Zeta Favorite $i",
                        type = GameType.INSTALLED_APP,
                        isGame = false,
                        isFavorite = true,
                        favoriteOrder = i - 1,
                        packageName = "com.example.fav$i"
                    )
                )
            }
        }
    }

    @Test
    fun `tapping a rail letter jumps the text app list to that section`() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        composeRule.waitForIdle()

        // Swipe up from favorites to the complete app list.
        composeRule.onNodeWithTag("apps_vertical_pager").performTouchInput { swipeUp() }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("apps_alphabet_rail").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("app_row_app_A_1").assertIsDisplayed()
        composeRule.onNodeWithTag("alphabet_rail_letter_M").assertIsDisplayed()
        composeRule.onNodeWithTag("alphabet_rail_letter_M").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        // The M section is now on screen and the top of the alphabet is off-screen above.
        composeRule.onNodeWithTag("app_letter_header_M").assertIsDisplayed()
        composeRule.onNodeWithTag("app_row_app_M_1").assertIsDisplayed()
        composeRule.onNodeWithTag("app_row_app_A_1").assertIsNotDisplayed()
    }
}
