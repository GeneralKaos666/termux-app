package com.termux.shared.termux.notification

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.termux.shared.settings.preferences.SharedPreferenceUtils
import com.termux.shared.termux.TermuxConstants
import com.termux.shared.termux.settings.preferences.TermuxPreferenceConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class TermuxNotificationUtilsTest {

    @Test
    fun notificationIdsArePersistedForOtherProcesses() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = TermuxConstants.TERMUX_DEFAULT_PREFERENCES_FILE_BASENAME_WITHOUT_EXTENSION
        val multiProcess = SharedPreferenceUtils.getPrivateAndMultiProcessSharedPreferences(context, name)
        multiProcess.edit()
            .putInt(
                TermuxPreferenceConstants.TERMUX_APP.KEY_LAST_NOTIFICATION_ID,
                TermuxPreferenceConstants.TERMUX_APP.DEFAULT_VALUE_KEY_LAST_NOTIFICATION_ID,
            )
            .commit()

        val first = TermuxNotificationUtils.getNextNotificationId(context)
        assertEquals(
            first,
            multiProcess.getInt(TermuxPreferenceConstants.TERMUX_APP.KEY_LAST_NOTIFICATION_ID, -1),
        )
        val second = TermuxNotificationUtils.getNextNotificationId(context)
        assertNotEquals(first, second)
        assertEquals(
            second,
            multiProcess.getInt(TermuxPreferenceConstants.TERMUX_APP.KEY_LAST_NOTIFICATION_ID, -1),
        )
    }
}
