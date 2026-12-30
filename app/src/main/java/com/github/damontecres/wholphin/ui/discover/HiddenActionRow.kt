package com.github.damontecres.wholphin.ui.discover

import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.github.damontecres.wholphin.ui.tryRequestFocus

/** Presentation-only coordination; dataset identity and navigation remain with the caller. */
internal class HiddenActionRowState {
    var visible by mutableStateOf(false)
        private set
    var hasFocus by mutableStateOf(false)
        private set
    private var pendingFocus by mutableStateOf(false)
    private var targetReady by mutableStateOf(false)
    private var gridHasFocus = false
    private var rowEngaged = false

    fun reveal(): Boolean {
        if (!visible || (!hasFocus && !pendingFocus)) {
            if (!visible) targetReady = false
            visible = true
            pendingFocus = true
        }
        return true
    }

    fun showWithoutTransfer() {
        visible = true
    }

    fun targetReady() {
        targetReady = true
    }

    fun cancelPending() {
        if (pendingFocus && gridHasFocus) visible = false
        pendingFocus = false
    }

    fun gridFocusChanged(focused: Boolean) {
        gridHasFocus = focused
        if (focused && !pendingFocus) {
            rowEngaged = false
            visible = false
        }
    }

    fun rowFocusChanged(focused: Boolean) {
        hasFocus = focused
        if (focused) rowEngaged = true
    }

    fun contentAvailable() {
        if (!rowEngaged && !pendingFocus) visible = false
    }

    @Composable
    fun TransferWhenReady(
        requester: FocusRequester,
        isActive: Boolean,
    ) {
        LaunchedEffect(pendingFocus, targetReady, requester, isActive) {
            if (!isActive) {
                cancelPending()
            } else if (pendingFocus && targetReady) {
                pendingFocus = false
                requester.tryRequestFocus()
            }
        }
    }

    fun modifier(
        grid: FocusRequester,
        hasPoster: Boolean,
    ): Modifier =
        Modifier
            .onFocusChanged { rowFocusChanged(it.hasFocus) }
            .focusGroup()
            .onPreviewKeyEvent {
                it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown &&
                    hasPoster && grid.tryRequestFocus()
            }
}

@Composable
internal fun rememberHiddenActionRow(
    owner: Any?,
    query: Any?,
): HiddenActionRowState {
    val state = remember(owner) { HiddenActionRowState() }
    LaunchedEffect(query) { state.cancelPending() }
    return state
}

/** Absolute dataset position, without iterating or loading a virtual pager. */
internal fun isAbsoluteFirstRow(
    positionOffset: Int,
    localIndex: Int,
    columns: Int,
): Boolean =
    positionOffset >= 0 && localIndex >= 0 && columns > 0 &&
        positionOffset.toLong() + localIndex.toLong() < columns.toLong()
