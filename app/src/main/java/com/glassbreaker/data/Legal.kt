package com.glassbreaker.data

import android.content.Intent
import android.net.Uri
import com.glassbreaker.engine.Game

/**
 * Publisher details shown in the in-app privacy policy. They must match the developer name on the
 * Google Play listing and docs/privacy-policy.html, which is published at [POLICY_URL].
 */
object Legal {
    const val DEVELOPER = "[DEVELOPER NAME]"
    const val CONTACT = "[CONTACT EMAIL]"
    const val POLICY_URL = "https://dheeraj-toolantu.github.io/ShadowPlay/privacy-policy.html"

    /** In-app privacy policy text (Google Play requires the policy, or a link to it, inside the app). */
    val summary = listOf(
        "Glass Breaker is published by $DEVELOPER. Privacy contact: $CONTACT",
        "We do not collect, transmit, sell or share any personal data. The game works fully offline and has no internet access, accounts, ads, analytics or tracking.",
        "Your progress (coins, unlocks, settings, scores) is stored only in the app's private storage on this phone. Android's own device backup may include it in your Google backup.",
        "The only permission is vibration, used for haptics. Delete your data any time with Settings → Reset progress, or by uninstalling.",
    )

    /** Opens the full policy in the browser. Returns false when no browser can open it. */
    fun openPolicy(): Boolean = try {
        Game.appContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(POLICY_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) {
        false
    }
}
