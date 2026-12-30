package com.github.damontecres.wholphin.ui.discover

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenActionRowTest {
    @Test
    fun absoluteFirstRowUsesWindowOffsetAndCurrentColumns() {
        for (columns in listOf(1, 3, 6, 8)) {
            assertTrue(isAbsoluteFirstRow(0, 0, columns))
            assertTrue(isAbsoluteFirstRow(0, columns - 1, columns))
            assertFalse(isAbsoluteFirstRow(0, columns, columns))
            assertTrue(isAbsoluteFirstRow(columns - 1, 0, columns))
            assertFalse(isAbsoluteFirstRow(columns - 1, 1, columns))
            assertFalse(isAbsoluteFirstRow(columns * 20, 0, columns))
        }
        assertFalse(isAbsoluteFirstRow(-1, 0, 6))
        assertFalse(isAbsoluteFirstRow(0, -1, 6))
        assertFalse(isAbsoluteFirstRow(0, 0, 0))
        assertFalse(isAbsoluteFirstRow(Int.MAX_VALUE, Int.MAX_VALUE, 6))
    }

    @Test
    fun revealIsIdempotentAndGridTransferCollapsesOnlyAfterPendingIsCancelled() {
        val row = HiddenActionRowState()
        assertFalse(row.visible)
        row.gridFocusChanged(true)
        assertTrue(row.reveal())
        assertTrue(row.reveal())
        assertTrue(row.visible)
        row.gridFocusChanged(true)
        assertTrue(row.visible)
        row.cancelPending()
        assertFalse(row.visible)
    }

    @Test
    fun emptyStateCanExposeControlsAndGridFocusHidesThem() {
        val row = HiddenActionRowState()
        row.showWithoutTransfer()
        assertTrue(row.visible)
        row.rowFocusChanged(true)
        assertTrue(row.hasFocus)
        row.rowFocusChanged(false)
        row.gridFocusChanged(true)
        assertFalse(row.visible)
    }

    @Test
    fun arrivingResultsDoNotDismissControlsBeingUsed() {
        val row = HiddenActionRowState()
        row.showWithoutTransfer()
        row.rowFocusChanged(true)
        row.rowFocusChanged(false) // A menu or dialog has taken focus.
        row.contentAvailable()
        assertTrue(row.visible)
        row.gridFocusChanged(true)
        assertFalse(row.visible)
    }

    @Test
    fun arrivingResultsCollapseUnattendedEmptyState() {
        val row = HiddenActionRowState()
        row.showWithoutTransfer()
        row.contentAvailable()
        assertFalse(row.visible)
    }
}
