package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.unit.dp
import com.example.data.model.GameItem
import com.example.data.model.GameType
import com.example.ui.theme.FavoritesLayout
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.roundToInt

/**
 * Coverage for the app-drawer letter rail: tapping a letter must scroll whichever
 * list/grid backs the current layout mode.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class LetterRailScrollTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleApps(): List<GameItem> = buildList {
        for (letter in 'A'..'Z') {
            for (i in 1..3) {
                val id = "app_${letter}_$i"
                add(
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
    }

    @Test
    fun `letter rail scrolls the text list to the selected section`() {
        val entries = buildAppListEntries(sampleApps())
        val target = entries.indexOfFirst { it is AppListEntry.Letter && it.letter == "M" }
        val firstSectionIndex = entries.indexOfFirst { it is AppListEntry.Letter && it.letter == "A" }
        lateinit var listState: androidx.compose.foundation.lazy.LazyListState
        var selectedLetter: String? = null
        var fourInPx = 0
        var expectedTopMarginPx = 0
        val testHeight = 800.dp

        composeRule.setContent {
            MaterialTheme {
                val state = rememberLazyListState()
                listState = state
                val gridState = rememberLazyGridState()
                val scope = rememberCoroutineScope()
                fourInPx = with(LocalDensity.current) {
                    LETTER_RAIL_BOTTOM_GAP_DP.dp.toPx().roundToInt()
                }
                expectedTopMarginPx = with(LocalDensity.current) {
                    (testHeight - LETTER_RAIL_BOTTOM_GAP_DP.dp).coerceAtLeast(0.dp)
                        .toPx()
                        .roundToInt()
                }
                Box(modifier = Modifier.size(width = 400.dp, height = testHeight)) {
                    AppsAlphabeticalList(
                        entries = entries,
                        focusedItemId = null,
                        layout = FavoritesLayout.TEXT,
                        showFocusEffects = false,
                        listState = state,
                        gridState = gridState,
                        showAlphabetRail = true,
                        onAppClick = {},
                        onAppLongClick = {},
                        onLetterSelected = { letter ->
                            selectedLetter = letter
                            val index = entries.indexOfFirst {
                                it is AppListEntry.Letter && it.letter == letter
                            }
                            if (index >= 0) scope.launch {
                                state.scrollToItem(
                                    index + 1,
                                    letterRailScrollOffset(
                                        state.layoutInfo.viewportSize.height,
                                        fourInPx
                                    )
                                )
                            }
                        }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val initialFirstSection = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.index == firstSectionIndex + 1
        }
        assertTrue("A section should start at the letter-rail margin", initialFirstSection != null)
        val listTopPx = composeRule.onNodeWithTag("apps_list")
            .fetchSemanticsNode().boundsInRoot.top.roundToInt()
        assertEquals(expectedTopMarginPx, listTopPx + initialFirstSection!!.offset)
        composeRule.onNodeWithTag("alphabet_rail_letter_M").assertIsDisplayed()
        composeRule.onNodeWithTag("alphabet_rail_letter_M").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        assertEquals("M", selectedLetter)
        val sectionHeader = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.index == target + 1
        }
        assertTrue(
            "M section not visible; first=${listState.firstVisibleItemIndex}, " +
                "offset=${listState.firstVisibleItemScrollOffset}, " +
                "visible=${listState.layoutInfo.visibleItemsInfo.map { it.index }}",
            sectionHeader != null
        )
        assertEquals(expectedTopMarginPx, listTopPx + sectionHeader!!.offset)
        val itemAboveSection = listState.layoutInfo.visibleItemsInfo.lastOrNull {
            it.index in 1..target
        }
        assertTrue("Items above M should remain visible", itemAboveSection != null)
        assertTrue(itemAboveSection!!.offset < sectionHeader.offset)

        composeRule.onNodeWithTag("alphabet_rail_letter_Z").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        assertEquals("Z", selectedLetter)
        val finalAppIndex = entries.indexOfFirst {
            it is AppListEntry.App && it.item.id == "app_Z_3"
        }
        val finalApp = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.index == finalAppIndex + 1
        }
        assertTrue("The last app must remain reachable", finalApp != null)
        assertTrue(finalApp!!.offset + finalApp.size <= listState.layoutInfo.viewportSize.height)

        composeRule.onNodeWithTag("alphabet_rail_letter_A").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        assertEquals("A", selectedLetter)
        val firstSection = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.index == firstSectionIndex + 1
        }
        assertTrue(
            "A section should be visible; indices=${listState.layoutInfo.visibleItemsInfo.map { it.index }}",
            firstSection != null
        )
        assertEquals(expectedTopMarginPx, listTopPx + firstSection!!.offset)
    }

    @Test
    fun `letter rail keeps late letters tappable in a short window`() {
        val entries = buildAppListEntries(sampleApps())
        var selectedLetter: String? = null

        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.size(width = 400.dp, height = 500.dp)) {
                    AppsAlphabeticalList(
                        entries = entries,
                        focusedItemId = null,
                        layout = FavoritesLayout.TEXT,
                        showFocusEffects = false,
                        listState = rememberLazyListState(),
                        gridState = rememberLazyGridState(),
                        showAlphabetRail = true,
                        onAppClick = {},
                        onAppLongClick = {},
                        onLetterSelected = { selectedLetter = it }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // The rail compresses its spacing to fit; the final letter must still be reachable.
        composeRule.onNodeWithTag("alphabet_rail_letter_Z").assertIsDisplayed()
        composeRule.onNodeWithTag("alphabet_rail_letter_Z").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        assertEquals("Z", selectedLetter)
    }

    @Test
    fun `letter rail scrolls the icon grid to the selected section`() {
        val entries = buildAppListEntries(sampleApps())
        val target = entries.indexOfFirst { it is AppListEntry.Letter && it.letter == "M" }
        val firstSectionIndex = entries.indexOfFirst { it is AppListEntry.Letter && it.letter == "A" }
        lateinit var gridState: LazyGridState
        var selectedLetter: String? = null
        var fourInPx = 0
        var expectedTopMarginPx = 0
        val testHeight = 800.dp

        composeRule.setContent {
            MaterialTheme {
                val listState = rememberLazyListState()
                val state = rememberLazyGridState()
                gridState = state
                val scope = rememberCoroutineScope()
                fourInPx = with(LocalDensity.current) {
                    LETTER_RAIL_BOTTOM_GAP_DP.dp.toPx().roundToInt()
                }
                expectedTopMarginPx = with(LocalDensity.current) {
                    (testHeight - LETTER_RAIL_BOTTOM_GAP_DP.dp).coerceAtLeast(0.dp)
                        .toPx()
                        .roundToInt()
                }
                Box(modifier = Modifier.size(width = 400.dp, height = testHeight)) {
                    AppsAlphabeticalList(
                        entries = entries,
                        focusedItemId = null,
                        layout = FavoritesLayout.ICONS,
                        showFocusEffects = false,
                        listState = listState,
                        gridState = state,
                        showAlphabetRail = true,
                        onAppClick = {},
                        onAppLongClick = {},
                        onLetterSelected = { letter ->
                            selectedLetter = letter
                            val index = entries.indexOfFirst {
                                it is AppListEntry.Letter && it.letter == letter
                            }
                            if (index >= 0) scope.launch {
                                state.scrollToItem(
                                    index + 1,
                                    letterRailScrollOffset(
                                        state.layoutInfo.viewportSize.height,
                                        fourInPx
                                    )
                                )
                            }
                        }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val initialFirstSection = gridState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.index == firstSectionIndex + 1
        }
        assertTrue("A section should start at the letter-rail margin", initialFirstSection != null)
        val gridTopPx = composeRule.onNodeWithTag("apps_grid")
            .fetchSemanticsNode().boundsInRoot.top.roundToInt()
        assertEquals(expectedTopMarginPx, gridTopPx + initialFirstSection!!.offset.y)
        composeRule.onNodeWithTag("alphabet_rail_letter_M").assertIsDisplayed()
        composeRule.onNodeWithTag("alphabet_rail_letter_M").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        assertEquals("M", selectedLetter)
        val sectionHeader = gridState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.index == target + 1
        }
        assertTrue(
            "M section not visible; first=${gridState.firstVisibleItemIndex}, " +
                "offset=${gridState.firstVisibleItemScrollOffset}, " +
                "visible=${gridState.layoutInfo.visibleItemsInfo.map { it.index }}",
            sectionHeader != null
        )
        assertEquals(expectedTopMarginPx, gridTopPx + sectionHeader!!.offset.y)
        val itemAboveSection = gridState.layoutInfo.visibleItemsInfo.lastOrNull {
            it.index in 1..target
        }
        assertTrue("Items above M should remain visible", itemAboveSection != null)
        assertTrue(itemAboveSection!!.offset.y < sectionHeader.offset.y)

        composeRule.onNodeWithTag("alphabet_rail_letter_Z").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        assertEquals("Z", selectedLetter)
        val finalAppIndex = entries.indexOfFirst {
            it is AppListEntry.App && it.item.id == "app_Z_3"
        }
        val finalApp = gridState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.index == finalAppIndex + 1
        }
        assertTrue("The last app must remain reachable", finalApp != null)
        assertTrue(
            finalApp!!.offset.y + finalApp.size.height <= gridState.layoutInfo.viewportSize.height
        )

        composeRule.onNodeWithTag("alphabet_rail_letter_A").performTouchInput {
            down(center)
            up()
        }
        composeRule.waitForIdle()

        assertEquals("A", selectedLetter)
        val firstSection = gridState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.index == firstSectionIndex + 1
        }
        assertTrue(
            "A section should be visible; indices=${gridState.layoutInfo.visibleItemsInfo.map { it.index }}",
            firstSection != null
        )
        assertEquals(expectedTopMarginPx, gridTopPx + firstSection!!.offset.y)
    }
}
