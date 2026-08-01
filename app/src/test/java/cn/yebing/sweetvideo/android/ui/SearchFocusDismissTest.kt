package cn.yebing.sweetvideo.android.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFocusDismissTest {
    private val searchBounds = Rect(
        left = 200f,
        top = 20f,
        right = 800f,
        bottom = 100f
    )

    @Test
    fun tappingOutsideFocusedSearchDismissesIt() {
        assertTrue(
            shouldDismissSearchFocus(
                searchFocused = true,
                searchBounds = searchBounds,
                tapPosition = Offset(500f, 300f)
            )
        )
    }

    @Test
    fun tappingInsideSearchKeepsItFocused() {
        assertFalse(
            shouldDismissSearchFocus(
                searchFocused = true,
                searchBounds = searchBounds,
                tapPosition = Offset(500f, 60f)
            )
        )
    }

    @Test
    fun unfocusedOrUnmeasuredSearchNeedsNoDismissal() {
        assertFalse(
            shouldDismissSearchFocus(
                searchFocused = false,
                searchBounds = searchBounds,
                tapPosition = Offset.Zero
            )
        )
        assertFalse(
            shouldDismissSearchFocus(
                searchFocused = true,
                searchBounds = null,
                tapPosition = Offset.Zero
            )
        )
    }
}
