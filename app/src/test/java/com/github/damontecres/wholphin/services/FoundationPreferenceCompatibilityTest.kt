package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.ExperimentalPreferences
import com.github.damontecres.wholphin.preferences.PlaybackOverrides
import com.github.damontecres.wholphin.preferences.PlaybackPreferences
import com.github.damontecres.wholphin.preferences.enabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FoundationPreferenceCompatibilityTest {
    @Test
    fun `existing serialized settings preserve values and new options default safely`() {
        val old =
            AppPreferences
                .newBuilder()
                .setSignInAutomatically(true)
                .putWatchlistViewOptions("sort", "date")
                .setPlaybackPreferences(
                    PlaybackPreferences
                        .newBuilder()
                        .setOverrides(PlaybackOverrides.newBuilder().setAc3Supported(true).setMaxResolution(1080)),
                ).setExperimentalPreferences(ExperimentalPreferences.newBuilder().setEnabled(true))
                .build()
        val restored = AppPreferences.parseFrom(old.toByteArray())
        assertEquals(true, restored.signInAutomatically)
        assertEquals("date", restored.watchlistViewOptionsMap["sort"])
        assertEquals(true, restored.playbackPreferences.overrides.ac3Supported)
        assertEquals(1080, restored.playbackPreferences.overrides.maxResolution)
        assertEquals(0, restored.playbackPreferences.overrides.avcLevel)
        assertEquals(0, restored.playbackPreferences.overrides.hevcLevel)
        assertFalse(restored.experimentalPreferences.directPlayInvalidDolbyVision)
        assertEquals("", restored.interfacePreferences.trailerApp)
    }

    @Test
    fun `experimental global switch continues to fence invalid Dolby Vision`() {
        val settings = ExperimentalPreferences.newBuilder().setDirectPlayInvalidDolbyVision(true).build()
        assertFalse(settings.enabled { directPlayInvalidDolbyVision })
    }
}
