package com.github.damontecres.wholphin.ui.glass.home

import android.app.Application
import android.content.pm.ActivityInfo
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.test.core.app.ApplicationProvider
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.data.model.HomeRowViewOptions
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.test.TestActivity
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.glass.GlassInput
import com.github.damontecres.wholphin.ui.glass.GlassScrollState
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.mockk.mockk
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.UUID

/**
 * Home's shelves on a TV-sized screen (1920 x 1080 px, so one Apple px is one real px): moving
 * along a shelf recomposes no other shelf, the shelf's own spring keeps the focused tile inside
 * the screen's edges, a row dropping out leaves the shelves below with their own focus, a loading row is already the loaded shelf's height, and a failed row's
 * Try Again reloads and passes focus on to the tiles that arrive.
 */
@HiltAndroidTest
@Config(application = HiltTestApplication::class, sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
@RunWith(RobolectricTestRunner::class)
class HomeShelvesUiTest {
    @get:Rule(order = 0)
    var hiltRule = HiltAndroidRule(this)

    // From https://github.com/robolectric/robolectric/pull/4736#issuecomment-1831034882
    @get:Rule(order = 1)
    val addActivityToRobolectricRule =
        object : TestWatcher() {
            override fun starting(description: Description?) {
                super.starting(description)
                val appContext: Application = ApplicationProvider.getApplicationContext()
                val activityInfo =
                    ActivityInfo().apply {
                        name = TestActivity::class.java.name
                        packageName = appContext.packageName
                    }
                shadowOf(appContext.packageManager).addOrUpdateActivity(activityInfo)
            }
        }

    @get:Rule(order = 2)
    val composeTestRule = createAndroidComposeRule<TestActivity>()

    private val compositions = IntArray(10)
    private val countComposition: (Int) -> Unit = { compositions[it]++ }
    private var position = RowColumn(-1, -1)
    private val rows =
        mutableStateOf<List<HomeRowLoadingState>>(List(4) { r -> shelf(r, List(8) { c -> film(r, c) }) })

    private fun film(
        row: Int,
        col: Int,
    ) = BaseItem(BaseItemDto(id = UUID.randomUUID(), name = "Row $row Item $col", type = BaseItemKind.MOVIE))

    private fun episode(
        row: Int,
        col: Int,
    ) = BaseItem(
        BaseItemDto(
            id = UUID.randomUUID(),
            name = "Episode",
            seriesName = "Row $row Item $col",
            type = BaseItemKind.EPISODE,
            parentIndexNumber = 1,
            indexNumber = col + 1,
        ),
    )

    private fun shelf(
        row: Int,
        items: List<BaseItem>,
        rowType: HomeRowConfig? = null,
    ) = HomeRowLoadingState.Success(StringStringProvider("Row $row"), items, rowType = rowType)

    @After
    fun tearDown() {
        setGlassDebugOff(emptySet())
    }

    /** GLASS_DEBUG's switch list, set as the broadcast would. */
    @Suppress("UNCHECKED_CAST")
    private fun setGlassDebugOff(names: Set<String>) {
        val field = GlassDebug::class.java.getDeclaredField("off\$delegate").apply { isAccessible = true }
        (field.get(GlassDebug) as MutableState<Set<String>>).value = names
    }

    private fun showHome(
        firstFocus: String? = "Row 0 Item 0",
        loadingShape: (Int) -> HomeLoadingShape = { HomeLoadingShape.Poster },
        onRetryRows: (() -> Unit)? = null,
        scrollState: GlassScrollState = GlassScrollState(),
    ) {
        val imageUrls = ImageUrlService(mockk())
        composeTestRule.setContent {
            WholphinTheme {
                CompositionLocalProvider(
                    LocalImageUrlService provides imageUrls,
                    LocalHomeShelfProbe provides countComposition,
                ) {
                    GlassHomeContent(
                        homeRows = rows.value,
                        slides = emptyList(),
                        position = { position },
                        onFocusPosition = { position = it },
                        onClickItem = { _, _ -> },
                        onLongClickItem = { _, _ -> },
                        onHeroPlay = {},
                        onHeroOpen = {},
                        onHeroFavorite = {},
                        onScrolledChange = {},
                        modifier = Modifier.fillMaxSize(),
                        scrollState = scrollState,
                        loadingShape = loadingShape,
                        onRetryRows = onRetryRows,
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        // Start where the remote would have left focus.
        if (firstFocus != null) {
            composeTestRule.onNodeWithContentDescription(firstFocus).requestFocus()
            composeTestRule.waitForIdle()
        }
    }

    private fun titleTop(row: Int): Float = composeTestRule.onNodeWithText("Row $row").getUnclippedBoundsInRoot().top.value

    @OptIn(ExperimentalTestApi::class)
    private fun press(key: Key) {
        composeTestRule.onNode(isFocused()).performKeyInput { pressKey(key) }
        composeTestRule.waitForIdle()
    }

    private fun assertFocused(
        row: Int,
        col: Int,
    ) {
        composeTestRule.onNodeWithContentDescription("Row $row Item $col").assertIsFocused()
    }

    @Test
    fun movingAlongAShelf_recomposesNoOtherShelf() {
        showHome()
        assertFocused(0, 0)
        assertTrue("every shelf composed", compositions.take(4).all { it >= 1 })

        compositions.fill(0)
        press(Key.DirectionRight)
        press(Key.DirectionRight)

        assertFocused(0, 2)
        assertEquals(RowColumn(0, 2), position)
        for (row in 1..3) {
            assertEquals("shelf $row recompositions", 0, compositions[row])
        }
    }

    @Test
    fun shelfSpring_keepsTheFocusedTileInsideTheEdges() {
        rows.value = List(2) { r -> shelf(r, List(16) { c -> film(r, c) }) }
        showHome()
        // Single presses past the right edge: the row springs each new tile just inside it.
        repeat(10) { press(Key.DirectionRight) }
        assertFocused(0, 10)
        assertInsideEdges(0, 10)

        // A held arrow's repeats come faster than the row settles; none of them is lost.
        holdArrow(true)
        try {
            @OptIn(ExperimentalTestApi::class)
            composeTestRule.onNode(isFocused()).performKeyInput { repeat(4) { pressKey(Key.DirectionRight) } }
            composeTestRule.waitForIdle()
        } finally {
            holdArrow(false)
        }
        assertFocused(0, 14)
        assertInsideEdges(0, 14)

        // And back past the left edge.
        repeat(12) { press(Key.DirectionLeft) }
        assertFocused(0, 2)
        assertInsideEdges(0, 2)
    }

    /** Tells the app's key tracker a direction key is (or is no longer) auto-repeating. */
    private fun holdArrow(held: Boolean) {
        GlassInput.onKey(
            android.view.KeyEvent(0L, 0L, android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_RIGHT, if (held) 1 else 0),
        )
    }

    /** The tile lies within the screen's 80 px side margins (one Apple px is one px here). */
    private fun assertInsideEdges(
        row: Int,
        col: Int,
    ) {
        val b = composeTestRule.onNodeWithContentDescription("Row $row Item $col").fetchSemanticsNode().boundsInRoot
        assertTrue("tile $col starts at ${b.left}", b.left >= 79f)
        assertTrue("tile $col ends at ${b.right}", b.right <= 1841f)
    }

    @Test
    fun rowDroppingOut_leavesTheShelvesBelowTheirOwnFocus() {
        showHome()
        press(Key.DirectionDown)
        assertFocused(1, 0)
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        press(Key.DirectionRight)
        assertFocused(2, 2)

        // Row 1's last item goes (watched, or removed from Continue Watching).
        rows.value = rows.value.toMutableList().also { it[1] = shelf(1, emptyList()) }
        composeTestRule.waitForIdle()

        assertFocused(2, 2)
        assertEquals(RowColumn(2, 2), position)
    }

    @Test
    fun loadingRow_hasTheLoadedShelfsHeight() {
        // Next Up still loading over a row of posters.
        rows.value = listOf(HomeRowLoadingState.Loading(StringStringProvider("Row 0")), shelf(1, List(8) { film(1, it) }))
        showHome(firstFocus = null, loadingShape = { if (it == 0) HomeLoadingShape.Landscape else HomeLoadingShape.Poster })
        val before = titleTop(1)

        rows.value = rows.value.toMutableList().also { it[0] = shelf(0, List(8) { episode(0, it) }, HomeRowConfig.NextUp(viewOptions = HomeRowViewOptions())) }
        composeTestRule.waitForIdle()

        // Up Next tiles describe themselves with the episode too.
        composeTestRule.onNodeWithContentDescription("Row 0 Item 0, S1, E1").assertExists()
        assertEquals("the shelf below doesn't move", before, titleTop(1), 0.5f)
    }

    @Test
    fun tryAgain_retriesAndHandsFocusToTheLoadedRow() {
        var retries = 0
        rows.value = rows.value.toMutableList().also { it[0] = HomeRowLoadingState.Error(StringStringProvider("Row 0")) }
        showHome(firstFocus = "Try Again", onRetryRows = { retries++ })
        composeTestRule.onNodeWithText("Couldn't load this row.").assertExists()
        composeTestRule.onNodeWithContentDescription("Try Again").assertIsFocused()

        press(Key.DirectionCenter)
        assertEquals(1, retries)

        rows.value = rows.value.toMutableList().also { it[0] = shelf(0, List(8) { film(0, it) }) }
        composeTestRule.waitForIdle()

        assertFocused(0, 0)
    }

    @Test
    fun deferredRows_arriveInTheSpaceKeptForThem() {
        setGlassDebugOff(setOf("homedefer"))
        rows.value = List(10) { r -> shelf(r, List(8) { film(r, it) }) }
        val scroll = GlassScrollState()
        composeTestRule.mainClock.autoAdvance = false
        showHome(firstFocus = null, scrollState = scroll)

        // First frame: the shelves down to two below the first; the rest are spaces.
        assertEquals(List(10) { it <= 2 }, compositions.map { it > 0 })
        val pageHeight = scroll.content

        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()

        assertTrue("every shelf composed", compositions.all { it >= 1 })
        assertEquals("the spaces were each shelf's exact height", pageHeight, scroll.content)
    }
}

