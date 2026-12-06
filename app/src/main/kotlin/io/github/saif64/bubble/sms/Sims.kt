package io.github.saif64.bubble.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.telephony.SubscriptionManager

/** One active SIM, labelled like the mockups: "SIM 1 · GP". [slot] counts from 1. */
data class Sim(
    val subId: Int,
    val slot: Int,
    val label: String,
)

class Sims(
    private val context: Context,
) {
    fun active(): List<Sim> {
        if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val infos = context.getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList.orEmpty()
        return infos.sortedBy { it.simSlotIndex }.map {
            Sim(it.subscriptionId, it.simSlotIndex + 1, "SIM ${it.simSlotIndex + 1} · ${it.carrierName}")
        }
    }

    fun defaultSubId(): Int = SmsManager.getDefaultSmsSubscriptionId()
}
