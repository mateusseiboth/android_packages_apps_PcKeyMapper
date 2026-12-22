package org.lineageos.pckeymapper

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * The games that have a profile, for the game hub (PcGames): content://org.lineageos.pckeymapper.profiles/packages
 * lists their package names (column "package"), so the hub also shows the games that never set Android's game
 * category. Read only, behind the signature permission READ_PROFILES.
 */
class ProfilesProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? {
        if (uri.pathSegments != listOf(PACKAGES)) return null
        val cursor = MatrixCursor(COLUMNS)
        KeyMapperStore.get(context!!).profiles.value.keys.sorted().forEach { cursor.addRow(arrayOf(it)) }
        return cursor
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    private companion object {
        const val PACKAGES = "packages"
        val COLUMNS = arrayOf("package")
    }
}
