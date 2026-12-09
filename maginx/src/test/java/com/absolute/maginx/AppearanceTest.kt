package com.absolute.maginx

import com.absolute.maginx.ui.appearanceDark
import org.junit.Assert.*
import org.junit.Test

class AppearanceTest {
    @Test fun explicitPreferenceOverridesSystemAndSystemFollowsIt() {
        assertFalse(appearanceDark("light", true))
        assertTrue(appearanceDark("dark", false))
        assertTrue(appearanceDark("system", true))
        assertFalse(appearanceDark("system", false))
        assertFalse(appearanceDark("unknown", false))
    }
}
