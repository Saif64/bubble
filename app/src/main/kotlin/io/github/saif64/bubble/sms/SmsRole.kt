package io.github.saif64.bubble.sms

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent

/** Whether Bubble is the phone's SMS app, and the system prompt that makes it so. */
object SmsRole {
    fun isHeld(context: Context): Boolean = context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_SMS)

    fun requestIntent(context: Context): Intent =
        context.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_SMS)
}
