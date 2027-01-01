package io.github.saif64.bubble.hidden

import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.provider.Settings
import android.widget.Toast
import io.github.saif64.bubble.R

/** The phone has a PIN, pattern or password, so there is something to lock Hidden with. */
internal fun hasScreenLock(context: Context) = context.getSystemService(KeyguardManager::class.java).isDeviceSecure

/** Android's page for choosing a screen lock. */
internal fun openLockSettings(context: Context) {
    val enroll =
        Intent(Settings.ACTION_BIOMETRIC_ENROLL)
            .putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, Authenticators.DEVICE_CREDENTIAL)
    for (intent in listOf(enroll, Intent(Settings.ACTION_SECURITY_SETTINGS))) {
        try {
            return context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            // Not on this phone: try the next page.
        }
    }
}

/** Android's own fingerprint, face or PIN prompt. Cancelled, it just goes away. */
internal fun Activity.askToUnlock(onUnlocked: () -> Unit) {
    BiometricPrompt
        .Builder(this)
        .setTitle(getString(R.string.hidden_unlock_title))
        .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
        .build()
        .authenticate(
            CancellationSignal(),
            mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onUnlocked()
            },
        )
}

/** Whether a screen may show: [Loading] until it is known if its chat is hidden, so nothing shows too early. */
enum class Access { Open, Locked, Loading }

/** Hides a chat or a message, and says where it went: it just vanishes otherwise. */
internal fun hideChat(
    context: Context,
    action: () -> Unit,
) {
    action()
    Toast.makeText(context, R.string.hidden_done, Toast.LENGTH_LONG).show()
}
