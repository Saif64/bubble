package io.github.saif64.bubble.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DeletionWindowTest {
    @Test
    fun newInstall_neverDeletes() = assertEquals(0, deletionWindow(null, null, null, legacyDefault = 24))

    @Test
    fun v100WindowNeverAgreedTo_becomesNever() = assertEquals(0, deletionWindow(null, 24, false, legacyDefault = 24))

    @Test
    fun v100WindowAgreedTo_keepsWorking() = assertEquals(168, deletionWindow(null, 168, true, legacyDefault = 24))

    @Test
    fun v100AgreedWithTheDefaultWindow_keepsTheDefault() = assertEquals(30, deletionWindow(null, null, true, legacyDefault = 30))

    @Test
    fun aWindowChosenSince_wins() = assertEquals(0, deletionWindow(0, 24, true, legacyDefault = 24))
}
