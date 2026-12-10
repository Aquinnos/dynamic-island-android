package com.example.dynamicisland.ui.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppFilterLogicTest {

    private val apps = listOf(
        InstalledAppItem(packageName = "com.example.messenger", label = "Messenger"),
        InstalledAppItem(packageName = "com.example.maps", label = "Maps"),
        InstalledAppItem(packageName = "com.example.clock", label = "Clock"),
        InstalledAppItem(packageName = "com.slack.android", label = "slack"),
    )

    @Test
    fun `empty query returns every app sorted by label`() {
        val result = filterAndSortApps(apps, query = "", blockedPackages = emptySet())

        assertEquals(
            listOf("Clock", "Maps", "Messenger", "slack"),
            result.map { it.label },
        )
    }

    @Test
    fun `search by label is case insensitive`() {
        val result = filterAndSortApps(apps, query = "MESS", blockedPackages = emptySet())

        assertEquals(listOf("Messenger"), result.map { it.label })
    }

    @Test
    fun `search by package name works`() {
        val result = filterAndSortApps(apps, query = "maps", blockedPackages = emptySet())

        assertEquals(listOf("Maps"), result.map { it.label })
    }

    @Test
    fun `search trims surrounding whitespace`() {
        val result = filterAndSortApps(apps, query = "  clock  ", blockedPackages = emptySet())

        assertEquals(listOf("Clock"), result.map { it.label })
    }

    @Test
    fun `sort is case insensitive with package tie break`() {
        val sameLabel = listOf(
            InstalledAppItem(packageName = "com.zeta", label = "Notes"),
            InstalledAppItem(packageName = "com.alpha", label = "notes"),
        )

        val result = filterAndSortApps(sameLabel, query = "", blockedPackages = emptySet())

        assertEquals(listOf("com.alpha", "com.zeta"), result.map { it.packageName })
    }

    @Test
    fun `blocked apps stay visible so they can be unmuted`() {
        // Wyciszona aplikacja musi zostac na liscie - inaczej uzytkownik nie moglby jej odciszyc.
        val result = filterAndSortApps(
            apps,
            query = "",
            blockedPackages = setOf("com.example.messenger"),
        )

        assertTrue(result.any { it.packageName == "com.example.messenger" })
    }

    @Test
    fun `toggleBlockedPackage adds and removes entries`() {
        val muted = toggleBlockedPackage(emptySet(), "com.example.chat")
        assertTrue("com.example.chat" in muted)

        val unmuted = toggleBlockedPackage(muted, "com.example.chat")
        assertFalse("com.example.chat" in unmuted)
        assertTrue(unmuted.isEmpty())
    }

    @Test
    fun `toggleBlockedPackage leaves other entries untouched`() {
        val muted = toggleBlockedPackage(setOf("com.example.chat"), "com.example.maps")

        assertEquals(setOf("com.example.chat", "com.example.maps"), muted)
    }
}