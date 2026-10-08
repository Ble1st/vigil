package de.ble1st.vigil.waechter

import android.app.admin.SecurityLog
import de.ble1st.vigil.kern.waechter.Sicherheitstag
import org.junit.Assert.assertEquals
import org.junit.Test

/** Die Nummern der Tag → Stufe-Tabelle in `:kern` stimmen mit `android.app.admin.SecurityLog` (SDK 37) überein. */
class SicherheitstagSdkTest {
    @Test
    fun `jede Nummer gleich der SDK-Konstante`() {
        val sdk = mapOf(
            SecurityLog.TAG_ADB_SHELL_CMD to Sicherheitstag.ADB_SHELL_CMD,
            SecurityLog.TAG_ADB_SHELL_INTERACTIVE to Sicherheitstag.ADB_SHELL_INTERACTIVE,
            SecurityLog.TAG_APP_PROCESS_START to Sicherheitstag.APP_PROCESS_START,
            SecurityLog.TAG_BACKUP_SERVICE_TOGGLED to Sicherheitstag.BACKUP_SERVICE_TOGGLED,
            SecurityLog.TAG_BLUETOOTH_CONNECTION to Sicherheitstag.BLUETOOTH_CONNECTION,
            SecurityLog.TAG_BLUETOOTH_DISCONNECTION to Sicherheitstag.BLUETOOTH_DISCONNECTION,
            SecurityLog.TAG_CAMERA_POLICY_SET to Sicherheitstag.CAMERA_POLICY_SET,
            SecurityLog.TAG_CERT_AUTHORITY_INSTALLED to Sicherheitstag.CERT_AUTHORITY_INSTALLED,
            SecurityLog.TAG_CERT_AUTHORITY_REMOVED to Sicherheitstag.CERT_AUTHORITY_REMOVED,
            SecurityLog.TAG_CERT_VALIDATION_FAILURE to Sicherheitstag.CERT_VALIDATION_FAILURE,
            SecurityLog.TAG_CRYPTO_SELF_TEST_COMPLETED to Sicherheitstag.CRYPTO_SELF_TEST_COMPLETED,
            SecurityLog.TAG_KEYGUARD_DISABLED_FEATURES_SET to Sicherheitstag.KEYGUARD_DISABLED_FEATURES_SET,
            SecurityLog.TAG_KEYGUARD_DISMISSED to Sicherheitstag.KEYGUARD_DISMISSED,
            SecurityLog.TAG_KEYGUARD_DISMISS_AUTH_ATTEMPT to Sicherheitstag.KEYGUARD_DISMISS_AUTH_ATTEMPT,
            SecurityLog.TAG_KEYGUARD_SECURED to Sicherheitstag.KEYGUARD_SECURED,
            SecurityLog.TAG_KEY_DESTRUCTION to Sicherheitstag.KEY_DESTRUCTION,
            SecurityLog.TAG_KEY_GENERATED to Sicherheitstag.KEY_GENERATED,
            SecurityLog.TAG_KEY_IMPORT to Sicherheitstag.KEY_IMPORT,
            SecurityLog.TAG_KEY_INTEGRITY_VIOLATION to Sicherheitstag.KEY_INTEGRITY_VIOLATION,
            SecurityLog.TAG_LOGGING_STARTED to Sicherheitstag.LOGGING_STARTED,
            SecurityLog.TAG_LOGGING_STOPPED to Sicherheitstag.LOGGING_STOPPED,
            SecurityLog.TAG_LOG_BUFFER_SIZE_CRITICAL to Sicherheitstag.LOG_BUFFER_SIZE_CRITICAL,
            SecurityLog.TAG_MAX_PASSWORD_ATTEMPTS_SET to Sicherheitstag.MAX_PASSWORD_ATTEMPTS_SET,
            SecurityLog.TAG_MAX_SCREEN_LOCK_TIMEOUT_SET to Sicherheitstag.MAX_SCREEN_LOCK_TIMEOUT_SET,
            SecurityLog.TAG_MEDIA_MOUNT to Sicherheitstag.MEDIA_MOUNT,
            SecurityLog.TAG_MEDIA_UNMOUNT to Sicherheitstag.MEDIA_UNMOUNT,
            SecurityLog.TAG_NFC_DISABLED to Sicherheitstag.NFC_DISABLED,
            SecurityLog.TAG_NFC_ENABLED to Sicherheitstag.NFC_ENABLED,
            SecurityLog.TAG_OS_SHUTDOWN to Sicherheitstag.OS_SHUTDOWN,
            SecurityLog.TAG_OS_STARTUP to Sicherheitstag.OS_STARTUP,
            SecurityLog.TAG_PACKAGE_INSTALLED to Sicherheitstag.PACKAGE_INSTALLED,
            SecurityLog.TAG_PACKAGE_UNINSTALLED to Sicherheitstag.PACKAGE_UNINSTALLED,
            SecurityLog.TAG_PACKAGE_UPDATED to Sicherheitstag.PACKAGE_UPDATED,
            SecurityLog.TAG_PASSWORD_CHANGED to Sicherheitstag.PASSWORD_CHANGED,
            SecurityLog.TAG_PASSWORD_COMPLEXITY_REQUIRED to Sicherheitstag.PASSWORD_COMPLEXITY_REQUIRED,
            SecurityLog.TAG_PASSWORD_COMPLEXITY_SET to Sicherheitstag.PASSWORD_COMPLEXITY_SET,
            SecurityLog.TAG_PASSWORD_EXPIRATION_SET to Sicherheitstag.PASSWORD_EXPIRATION_SET,
            SecurityLog.TAG_PASSWORD_HISTORY_LENGTH_SET to Sicherheitstag.PASSWORD_HISTORY_LENGTH_SET,
            SecurityLog.TAG_REMOTE_LOCK to Sicherheitstag.REMOTE_LOCK,
            SecurityLog.TAG_SYNC_RECV_FILE to Sicherheitstag.SYNC_RECV_FILE,
            SecurityLog.TAG_SYNC_SEND_FILE to Sicherheitstag.SYNC_SEND_FILE,
            SecurityLog.TAG_USER_RESTRICTION_ADDED to Sicherheitstag.USER_RESTRICTION_ADDED,
            SecurityLog.TAG_USER_RESTRICTION_REMOVED to Sicherheitstag.USER_RESTRICTION_REMOVED,
            SecurityLog.TAG_WIFI_CONNECTION to Sicherheitstag.WIFI_CONNECTION,
            SecurityLog.TAG_WIFI_DISCONNECTION to Sicherheitstag.WIFI_DISCONNECTION,
            SecurityLog.TAG_WIPE_FAILURE to Sicherheitstag.WIPE_FAILURE,
        )
        assertEquals(Sicherheitstag.entries.toSet(), sdk.values.toSet())
        sdk.forEach { (nummer, tag) -> assertEquals(tag.name, nummer, tag.nummer) }
    }
}
