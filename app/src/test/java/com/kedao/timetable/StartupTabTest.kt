package com.kedao.timetable

import com.kedao.timetable.data.AppSettings
import com.kedao.timetable.data.StartupTab
import com.kedao.timetable.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class StartupTabTest {
    @Test
    fun `startup page defaults to timetable`() {
        assertEquals(StartupTab.TIMETABLE, AppSettings().startupTab)
    }

    @Test
    fun `startup page can be set to today without changing appearance`() {
        val settings = AppSettings(startupTab = StartupTab.TODAY)
        assertEquals(StartupTab.TODAY, settings.startupTab)
        assertEquals(ThemeMode.SYSTEM, settings.themeMode)
    }

    @Test
    fun `startup page maps to the matching main tab`() {
        assertEquals(MainTab.TIMETABLE, StartupTab.TIMETABLE.toMainTab())
        assertEquals(MainTab.TODAY, StartupTab.TODAY.toMainTab())
    }
}
