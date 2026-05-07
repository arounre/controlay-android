package com.arounre.controlay.data.preferences

import android.content.Context
import androidx.core.content.edit

/**
 * Manages saving and retrieving user preferences, such as connection details,
 * using SharedPreferences.
 */
class UserPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_IP_ADDRESS = "ip_address"
        private const val KEY_PORT = "port"
    }

    fun saveConnectionDetails(ip: String, port: String) {
        prefs.edit {
            putString(KEY_IP_ADDRESS, ip)
                .putString(KEY_PORT, port)
        }
    }

    fun getIpAddress(default: String): String {
        return prefs.getString(KEY_IP_ADDRESS, default) ?: default
    }

    fun getPort(default: String): String {
        return prefs.getString(KEY_PORT, default) ?: default
    }

    fun saveSlotMapping(mapping: Map<Int, Int>) {
        prefs.edit {
            mapping.forEach { (local, network) ->
                putInt("mapped_slot_$local", network)
            }
        }
    }

    fun getSlotMapping(): Map<Int, Int> {
        return (0..3).associateWith { local ->
            prefs.getInt("mapped_slot_$local", local)
        }
    }
}