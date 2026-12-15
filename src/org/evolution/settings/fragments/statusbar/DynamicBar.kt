/*
 * SPDX-FileCopyrightText: crDroid Android Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.evolution.settings.fragments.statusbar

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat
import com.android.internal.logging.nano.MetricsProto
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import org.json.JSONArray

class DynamicBar : SettingsPreferenceFragment() {

    private val resolver: ContentResolver
        get() = requireContext().contentResolver

    private val handler = Handler(Looper.getMainLooper())
    private var settingsObserver: ContentObserver? = null

    // Khop pref event_* trong dynamic_bar.xml (khong co privacy UI)
    private val eventTypeIds = listOf(
        "screen_recording",
        "audio_recording",
        "media",
        "call",
        "notification",
        "timer",
        "stopwatch",
        "alarm",
        "charging",
        "bluetooth",
        "hotspot",
        "ringer",
        "vpn",
        "clipboard",
        "torch",
        "casting",
        "promoted_ongoing",
        "sports",
        "app_switch",
        "biometric_unlock",
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        addPreferencesFromResource(R.xml.dynamic_bar)

        // Keyguard / music pill / battery: android:dependency trong XML
        setupEventToggles()
        updateCompactNotificationVisibility()
        registerObserver()
    }

    override fun onDestroy() {
        super.onDestroy()
        settingsObserver?.let { resolver.unregisterContentObserver(it) }
    }

    private fun setupEventToggles() {
        val disabledEvents = getDisabledEvents()

        for (typeId in eventTypeIds) {
            val pref = findPreference<SwitchPreferenceCompat>("event_$typeId") ?: continue
            pref.isChecked = typeId !in disabledEvents
            pref.setOnPreferenceChangeListener { _, newValue ->
                val enabled = newValue as Boolean
                toggleEvent(typeId, enabled)
                if (typeId == "notification") {
                    updateCompactNotificationVisibility()
                }
                true
            }
        }
    }

    private fun getDisabledEvents(): Set<String> {
        // null = chua ghi -> mac dinh ROM; "" = user bat het event
        val json = Settings.Secure.getStringForUser(
            resolver, SETTINGS_KEY_EVENTS, UserHandle.USER_CURRENT
        ) ?: return DEFAULT_DISABLED_EVENTS

        if (json.isBlank()) return emptySet()

        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapTo(mutableSetOf()) { arr.getString(it) }
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun toggleEvent(typeId: String, enabled: Boolean) {
        val current = getDisabledEvents()
        val updated = if (enabled) current - typeId else current + typeId
        val json = if (updated.isEmpty()) "" else JSONArray(updated.toList()).toString()
        Settings.Secure.putStringForUser(
            resolver, SETTINGS_KEY_EVENTS, json, UserHandle.USER_CURRENT
        )
    }

    private fun updateCompactNotificationVisibility() {
        val compactPref = findPreference<Preference>(SETTINGS_KEY_COMPACT_NOTIFICATIONS)
        val notifPref = findPreference<SwitchPreferenceCompat>("event_notification")
        compactPref?.isVisible = notifPref?.isChecked == true
    }

    private fun registerObserver() {
        settingsObserver = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                if (uri?.lastPathSegment != SETTINGS_KEY_EVENTS) return
                val disabledEvents = getDisabledEvents()
                for (typeId in eventTypeIds) {
                    val pref = findPreference<SwitchPreferenceCompat>("event_$typeId")
                    pref?.isChecked = typeId !in disabledEvents
                }
                updateCompactNotificationVisibility()
            }
        }

        resolver.registerContentObserver(
            Settings.Secure.getUriFor(SETTINGS_KEY_EVENTS),
            false, settingsObserver!!
        )
    }

    override fun getMetricsCategory(): Int {
        return MetricsProto.MetricsEvent.EVOLVER
    }

    companion object {
        private const val SETTINGS_KEY_ENABLED = Settings.Secure.AX_DYNAMIC_BAR_ENABLED
        private const val SETTINGS_KEY_CHIP_STYLE = "ax_dynamic_bar_chip_style"
        private const val SETTINGS_KEY_KEYGUARD_ENABLED =
            Settings.Secure.AX_DYNAMIC_BAR_KEYGUARD_ENABLED
        private const val SETTINGS_KEY_KEYGUARD_MUSIC_PILL = "ax_dynamic_bar_keyguard_music_pill"
        private const val SETTINGS_KEY_EVENTS = Settings.Secure.AX_DYNAMIC_BAR_EVENTS
        private const val SETTINGS_KEY_COMPACT_NOTIFICATIONS =
            Settings.Secure.AX_DYNAMIC_BAR_COMPACT_NOTIFICATIONS
        private const val SETTINGS_KEY_BATTERY_CHIP_MODE =
            Settings.Secure.AX_DYNAMIC_BAR_KEYGUARD_BATTERY_CHIP_MODE

        // Mac dinh ROM = thiet lap pdx237 tren may
        private const val DEFAULT_ENABLED = 1
        private const val DEFAULT_CHIP_STYLE = 0
        private const val DEFAULT_KEYGUARD_ENABLED = 1
        private const val DEFAULT_KEYGUARD_MUSIC_PILL = 1
        private const val DEFAULT_COMPACT_NOTIFICATIONS = 1
        private const val DEFAULT_BATTERY_CHIP_MODE = 2 // Always show
        private val DEFAULT_DISABLED_EVENTS = setOf(
            "biometric_unlock",
            "app_switch",
            "torch",
            "clipboard",
            "vpn",
            "ringer",
            "hotspot",
            "bluetooth",
            "charging",
            "sports",
        )

        @JvmStatic
        fun reset(context: Context) {
            val resolver = context.contentResolver
            Settings.Secure.putIntForUser(
                resolver, SETTINGS_KEY_ENABLED, DEFAULT_ENABLED,
                UserHandle.USER_CURRENT
            )
            Settings.Secure.putIntForUser(
                resolver, SETTINGS_KEY_CHIP_STYLE, DEFAULT_CHIP_STYLE,
                UserHandle.USER_CURRENT
            )
            Settings.Secure.putIntForUser(
                resolver, SETTINGS_KEY_KEYGUARD_ENABLED, DEFAULT_KEYGUARD_ENABLED,
                UserHandle.USER_CURRENT
            )
            Settings.Secure.putIntForUser(
                resolver, SETTINGS_KEY_KEYGUARD_MUSIC_PILL, DEFAULT_KEYGUARD_MUSIC_PILL,
                UserHandle.USER_CURRENT
            )
            Settings.Secure.putIntForUser(
                resolver, SETTINGS_KEY_COMPACT_NOTIFICATIONS, DEFAULT_COMPACT_NOTIFICATIONS,
                UserHandle.USER_CURRENT
            )
            Settings.Secure.putIntForUser(
                resolver, SETTINGS_KEY_BATTERY_CHIP_MODE, DEFAULT_BATTERY_CHIP_MODE,
                UserHandle.USER_CURRENT
            )
            Settings.Secure.putStringForUser(
                resolver,
                SETTINGS_KEY_EVENTS,
                JSONArray(DEFAULT_DISABLED_EVENTS.toList()).toString(),
                UserHandle.USER_CURRENT
            )
        }
    }
}
