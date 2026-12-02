package org.lineageos.pckeymapper

import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/** Switches the app's own accessibility service on and off (the app holds WRITE_SECURE_SETTINGS). */
object ServiceEnabler {
    fun isEnabled(context: Context): Boolean {
        val own = componentOf(context)
        return readEntries(context).any { ComponentName.unflattenFromString(it) == own }
    }

    fun enable(context: Context) {
        if (isEnabled(context)) return
        val entries = readEntries(context) + componentOf(context).flattenToString()
        write(context, entries)
        Settings.Secure.putInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
    }

    fun disable(context: Context) {
        val own = componentOf(context)
        write(context, readEntries(context).filter { ComponentName.unflattenFromString(it) != own })
    }

    private fun write(context: Context, entries: List<String>) {
        Settings.Secure.putString(
            context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, entries.joinToString(":"),
        )
    }

    private fun readEntries(context: Context): List<String> =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(":").filter { it.isNotBlank() }

    private fun componentOf(context: Context) = ComponentName(context, KeyMapperService::class.java)
}
