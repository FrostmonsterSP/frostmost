package pro.depworks.frostmost.ui.main

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import pro.depworks.frostmost.ui.compose.FrostSpacing
import pro.depworks.frostmost.ui.compose.FrostSurfaceColors

/**
 * Pulling the page down updates every subscription, like a page of a browser. Nothing on the page moves: only the mark
 * in [colors] comes out from under the top bar, and stays while [updating], whoever has started that.
 */
@Composable
internal fun HomePullToUpdate(
    enabled: Boolean,
    updating: Boolean,
    colors: FrostSurfaceColors,
    onUpdate: () -> Unit,
    content: @Composable () -> Unit,
) {
    val state = rememberPullToRefreshState()
    // The page has no scroll, and this is none: it consumes nothing and only hands the drag over to the pull.
    val drag = rememberScrollableState { 0f }
    Box(
        Modifier
            .fillMaxSize()
            .pullToRefresh(isRefreshing = updating, state = state, enabled = enabled, onRefresh = onUpdate)
            .scrollable(drag, Orientation.Vertical, enabled = enabled),
    ) {
        content()
        PullToRefreshDefaults.Indicator(
            state = state,
            isRefreshing = updating,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .padding(top = FrostSpacing.touchTarget + FrostSpacing.s),
            containerColor = colors.container,
            color = colors.content,
        )
    }
}
