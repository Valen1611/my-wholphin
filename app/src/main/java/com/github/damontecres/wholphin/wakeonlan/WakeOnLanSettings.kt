package com.github.damontecres.wholphin.wakeonlan

import android.content.Context
import androidx.annotation.StringRes
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.AppStringPreference
import com.github.damontecres.wholphin.preferences.WakeOnLanPreferences
import com.github.damontecres.wholphin.preferences.update
import com.github.damontecres.wholphin.ui.preferences.PreferenceGroup

/**
 * Fork: Wake-on-LAN settings, see FORK_NOTES.md
 *
 * Nothing here has a default value: the MAC address is entered in the app's settings and stored
 * only in the on-device preferences.
 */
private class WakeOnLanStringPreference(
    @StringRes title: Int,
    getter: (WakeOnLanPreferences) -> String,
    setter: WakeOnLanPreferences.Builder.(String) -> Unit,
    private val describe: (Context, String) -> String,
) : AppStringPreference<AppPreferences>(
        title = title,
        defaultValue = "",
        getter = { getter(it.wakeOnLanPreferences) },
        setter = { prefs, value ->
            prefs.update {
                wakeOnLanPreferences = wakeOnLanPreferences.toBuilder().apply { setter(value.trim()) }.build()
            }
        },
        summary = null,
    ) {
    override fun summary(
        context: Context,
        value: String?,
    ): String = describe(context, value.orEmpty())
}

private val WakeOnLanMac: AppStringPreference<AppPreferences> =
    WakeOnLanStringPreference(
        title = R.string.wol_mac_address,
        getter = { it.macAddress },
        setter = { macAddress = it },
        describe = { context, value ->
            when {
                value.isBlank() -> context.getString(R.string.wol_mac_address_not_set)
                MagicPacket.parseMac(value) == null -> context.getString(R.string.wol_mac_address_invalid)
                else -> value
            }
        },
    )

private val WakeOnLanBroadcast: AppStringPreference<AppPreferences> =
    WakeOnLanStringPreference(
        title = R.string.wol_broadcast_address,
        getter = { it.broadcastAddress },
        setter = { broadcastAddress = it },
        describe = { context, value ->
            when (val target = MagicPacket.parseTarget(value)) {
                null -> context.getString(R.string.wol_broadcast_address_invalid)
                else -> context.getString(R.string.wol_broadcast_address_summary, target.toString())
            }
        },
    )

val WakeOnLanPreferenceGroup =
    PreferenceGroup(
        title = R.string.wol_title,
        preferences = listOf(WakeOnLanMac, WakeOnLanBroadcast),
    )
