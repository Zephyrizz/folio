package com.folio.feature.timeline

import com.folio.core.database.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NightModeSwitchTest {

    @Test
    fun `turning on while system is dark follows system`() {
        assertEquals(ThemeMode.SYSTEM, nextThemeMode(ThemeMode.LIGHT, systemDark = true))
    }

    @Test
    fun `turning on while system is light forces dark`() {
        assertEquals(ThemeMode.DARK, nextThemeMode(ThemeMode.LIGHT, systemDark = false))
        assertEquals(ThemeMode.DARK, nextThemeMode(ThemeMode.SYSTEM, systemDark = false))
    }

    @Test
    fun `turning off while dark is showing forces light`() {
        assertEquals(ThemeMode.LIGHT, nextThemeMode(ThemeMode.DARK, systemDark = false))
        assertEquals(ThemeMode.LIGHT, nextThemeMode(ThemeMode.DARK, systemDark = true))
        assertEquals(ThemeMode.LIGHT, nextThemeMode(ThemeMode.SYSTEM, systemDark = true))
    }

    @Test
    fun `follow-system notification triggers only when switching to SYSTEM`() {
        assertTrue(shouldNotifyNightModeFollowSystem(ThemeMode.LIGHT, systemDark = true))
        assertFalse(shouldNotifyNightModeFollowSystem(ThemeMode.LIGHT, systemDark = false))
        assertFalse(shouldNotifyNightModeFollowSystem(ThemeMode.DARK, systemDark = true))
        assertFalse(shouldNotifyNightModeFollowSystem(ThemeMode.SYSTEM, systemDark = true))
    }
}
