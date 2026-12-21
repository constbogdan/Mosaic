package com.github.damontecres.wholphin.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardPreferencesMigrationTest {
    @Test
    fun freshDefaultsAndMissingFieldMigrationAgree() {
        val fresh = AppPreferencesSerializer().defaultValue
        val old =
            fresh
                .toBuilder()
                .setInterfacePreferences(
                    fresh.interfacePreferences
                        .toBuilder()
                        .clearCardInterfacePreferences()
                        .setTrailerApp("player"),
                ).build()
        val migrated = AppPreferences.parseFrom(old.toByteArray()).withCardPreferencesDefaults()
        assertEquals(fresh.interfacePreferences.cardInterfacePreferences, migrated.interfacePreferences.cardInterfacePreferences)
        assertEquals("player", migrated.interfacePreferences.trailerApp)
        assertEquals(old.playbackPreferences, migrated.playbackPreferences)
        assertEquals(old.discoverViewOptionsMap, migrated.discoverViewOptionsMap)
        assertEquals(migrated, migrated.withCardPreferencesDefaults())
    }

    @Test
    fun explicitlyDisabledSettingsRemainDisabledAfterSerialization() {
        val disabled = CardInterfacePreferences.getDefaultInstance()
        val original =
            AppPreferencesSerializer()
                .defaultValue
                .toBuilder()
                .setInterfacePreferences(
                    InterfacePreferences.newBuilder().setCardInterfacePreferences(disabled).setTrailerApp("player"),
                ).build()
        val migrated = AppPreferences.parseFrom(original.toByteArray()).withCardPreferencesDefaults()
        assertTrue(migrated.interfacePreferences.hasCardInterfacePreferences())
        assertFalse(migrated.interfacePreferences.cardInterfacePreferences.favoriteIndicator)
        assertTrue(
            migrated.interfacePreferences.cardInterfacePreferences.watchedIndicatorList
                .isEmpty(),
        )
        assertEquals("player", migrated.interfacePreferences.trailerApp)
        assertEquals(original, migrated)
    }
}
