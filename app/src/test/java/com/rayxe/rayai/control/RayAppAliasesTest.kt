package com.rayxe.rayai.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RayAppAliasesTest {
    @Test fun tiktokHasThaiEnglishAndLiteAliases() {
        assertTrue(RayAppAliases.packagesFor("TikTok").contains("com.zhiliaoapp.musically"))
        assertTrue(RayAppAliases.packagesFor("ติ๊กต็อก").contains("com.zhiliaoapp.musically"))
        assertTrue(RayAppAliases.packagesFor("TikTok Lite").contains("com.zhiliaoapp.musically.go"))
    }

    @Test fun knownAppsMatchLocalizedLabelsAndPackages() {
        assertTrue(RayAppAliases.score("ติ๊กต็อก", "TikTok", "com.zhiliaoapp.musically") > 0)
        assertTrue(RayAppAliases.score("Roblox", "Roblox", "com.roblox.client") > 0)
        assertTrue(RayAppAliases.score("ยูทูบ", "YouTube", "com.google.android.youtube") > 0)
    }

    @Test fun genericAppNamesStillMatchWithoutAnAliasProfile() {
        assertTrue(RayAppAliases.score("My App", "My App", "org.example.app") > 0)
        assertEquals(0, RayAppAliases.score("TikTok", "Calculator", "com.android.calculator2"))
    }
}
