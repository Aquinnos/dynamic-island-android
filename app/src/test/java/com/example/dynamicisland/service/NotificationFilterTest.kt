package com.example.dynamicisland.service

import android.app.Notification
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationFilterTest {

    private val own = "com.example.dynamicisland"

    @Test
    fun `system ui notifications are ignored`() {
        // Nothing OS po podlaczeniu ladowarki wysyla "Charging assistant" z System UI;
        // wyspa ma juz natywny baner baterii, wiec duplikat tylko zasmieca pigulke.
        assertTrue(
            shouldIgnoreNotification(
                packageName = "com.android.systemui",
                ownPackageName = own,
                flags = 0,
                category = null,
            ),
        )
    }

    @Test
    fun `own notifications are ignored`() {
        assertTrue(shouldIgnoreNotification(own, own, flags = 0, category = null))
    }

    @Test
    fun `ongoing and group summary notifications are ignored`() {
        assertTrue(
            shouldIgnoreNotification(
                packageName = "com.example.chat",
                ownPackageName = own,
                flags = Notification.FLAG_ONGOING_EVENT,
                category = null,
            ),
        )
        assertTrue(
            shouldIgnoreNotification(
                packageName = "com.example.chat",
                ownPackageName = own,
                flags = Notification.FLAG_GROUP_SUMMARY,
                category = null,
            ),
        )
    }

    @Test
    fun `media transport notifications are ignored`() {
        assertTrue(
            shouldIgnoreNotification(
                packageName = "com.example.music",
                ownPackageName = own,
                flags = 0,
                category = Notification.CATEGORY_TRANSPORT,
            ),
        )
    }

    @Test
    fun `google play store notifications are ignored`() {
        // Aktualizacje aplikacji ze sklepu nie maja pokazywac sie jako banery wyspy.
        assertTrue(
            shouldIgnoreNotification(
                packageName = PLAY_STORE_PACKAGE,
                ownPackageName = own,
                flags = 0,
                category = null,
            ),
        )
        assertTrue(
            shouldIgnoreNotification(
                packageName = "com.android.vending",
                ownPackageName = own,
                flags = 0,
                category = Notification.CATEGORY_PROGRESS,
            ),
        )
    }

    @Test
    fun `blocked package notification is ignored`() {
        assertTrue(
            shouldIgnoreNotification(
                packageName = "com.example.chat",
                ownPackageName = own,
                flags = 0,
                category = null,
                blockedPackages = setOf("com.example.chat"),
            ),
        )
    }

    @Test
    fun `other packages still show when one package is blocked`() {
        assertFalse(
            shouldIgnoreNotification(
                packageName = "com.example.mail",
                ownPackageName = own,
                flags = 0,
                category = null,
                blockedPackages = setOf("com.example.chat"),
            ),
        )
    }

    @Test
    fun `blocked packages do not bypass system filters`() {
        // Wyciszenie nie moze przywrocic powiadomien System UI ani Sklepu Play.
        assertTrue(
            shouldIgnoreNotification(
                packageName = SYSTEM_UI_PACKAGE,
                ownPackageName = own,
                flags = 0,
                category = null,
                blockedPackages = emptySet(),
            ),
        )
        assertTrue(
            shouldIgnoreNotification(
                packageName = PLAY_STORE_PACKAGE,
                ownPackageName = own,
                flags = 0,
                category = null,
                blockedPackages = emptySet(),
            ),
        )
    }

    @Test
    fun `regular app notification is shown`() {
        assertFalse(
            shouldIgnoreNotification(
                packageName = "com.example.chat",
                ownPackageName = own,
                flags = 0,
                category = null,
            ),
        )
    }
}