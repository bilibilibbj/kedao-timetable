package com.kedao.timetable

import com.kedao.timetable.data.AppSettings
import com.kedao.timetable.notify.LiveUpdates
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveUpdatesTest {
    @Test
    fun `promotion requires Android 16 opt in and a system allowance`() {
        assertFalse(LiveUpdates.shouldRequestPromotion(35, liveUpdatesEnabled = true, systemAllowsPromotion = true))
        assertFalse(LiveUpdates.shouldRequestPromotion(36, liveUpdatesEnabled = false, systemAllowsPromotion = true))
        assertFalse(LiveUpdates.shouldRequestPromotion(36, liveUpdatesEnabled = true, systemAllowsPromotion = false))
        assertTrue(LiveUpdates.shouldRequestPromotion(36, liveUpdatesEnabled = true, systemAllowsPromotion = true))
        assertTrue(LiveUpdates.shouldRequestPromotion(37, liveUpdatesEnabled = true, systemAllowsPromotion = true))
    }

    @Test
    fun `live updates are opted in by default for supported devices`() {
        assertTrue(AppSettings().liveUpdatesEnabled)
    }
}
