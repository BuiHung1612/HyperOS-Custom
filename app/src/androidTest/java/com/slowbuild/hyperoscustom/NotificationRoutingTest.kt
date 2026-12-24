package com.slowbuild.hyperoscustom

import android.app.Notification
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationRoutingTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val google = SettingsGuard.GMS
    private val revanced = SettingsGuard.MICROG
    @Test fun actualAndroidPendingIntentsAreAppSpecificAndStable() {
        val g = NotificationRouting.pending(context, google)
        val r = NotificationRouting.pending(context, revanced)
        val home = NotificationRouting.pending(context, null)
        assertNotEquals(g, r)
        assertNotEquals(g, home)
        assertNotEquals(r, home)
        assertEquals(g, NotificationRouting.pending(context, google))
        assertEquals(r, NotificationRouting.pending(context, revanced))
    }
    @Test fun alertContentAndPendingIntentMatchTheExactPackage() {
        val g = AutostartAlert.build(context, google, true)
        val r = AutostartAlert.build(context, revanced, true)
        val gText = g.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        val rText = r.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertTrue(gText.contains(google))
        assertFalse(gText.contains(revanced))
        assertTrue(rText.contains(revanced))
        assertFalse(rText.contains(google))
        assertEquals(NotificationRouting.pending(context, google), g.contentIntent)
        assertEquals(NotificationRouting.pending(context, revanced), r.contentIntent)
        assertNotEquals(g.contentIntent, r.contentIntent)
    }
    @Test fun targetConsumedExactlyOnceWithoutFallback() {
        val intent = NotificationRouting.settingsIntent(context, revanced)
        // A stale legacy extra cannot redirect an explicitly routed notification.
        intent.putExtra("open_target_settings", google)
        assertEquals(revanced, NotificationRouting.consumeTarget(intent))
        assertNull(NotificationRouting.consumeTarget(intent))
        assertNull(NotificationRouting.consumeTarget(Intent()))
        assertEquals(google, NotificationRouting.consumeTarget(Intent().putExtra("open_target_settings", google)))
    }
    @Test fun dashboardIntentIsAnExplicitOneTimeNavigation() {
        val intent = NotificationRouting.dashboardIntent(context)
        intent.putExtra("open_target_settings", google)
        assertTrue(NotificationRouting.consumeDashboard(intent))
        assertFalse(NotificationRouting.consumeDashboard(intent))
        assertNull(NotificationRouting.consumeTarget(intent))
    }
}
