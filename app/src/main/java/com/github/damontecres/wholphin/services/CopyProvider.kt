package com.github.damontecres.wholphin.services

import android.Manifest
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import androidx.core.content.edit
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.sqlite.db.SupportSQLiteDatabase
import com.github.damontecres.wholphin.data.AppDatabase
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.HdrOverrideMode
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Copies Glassfin's settings to another TV, over adb only (the DUMP permission, which apps can't get):
 * `adb shell content call --uri content://app.glasshome.glassfin.copy --method export`, and
 * `--method import --arg DATA` on the other one. Servers and profiles go without their sign-ins
 * (and PINs), so each TV signs in as itself. Close the app after an import.
 */
class CopyProvider : ContentProvider() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Stores {
        fun database(): AppDatabase

        fun appPreferences(): DataStore<AppPreferences>

        fun keyValues(): DataStore<Preferences>
    }

    override fun call(
        method: String,
        arg: String?,
        extras: Bundle?,
    ): Bundle {
        val context = context!!.applicationContext
        context.enforceCallingOrSelfPermission(Manifest.permission.DUMP, "adb only")
        val out = Bundle()
        try {
            val stores = EntryPointAccessors.fromApplication(context, Stores::class.java)
            when {
                method == "export" -> out.putString("data", pack(read(context, stores).toString()))
                method == "import" && arg != null -> out.putString("done", write(context, stores, JSONObject(unpack(arg))))
            }
        } catch (ex: Exception) {
            Timber.e(ex, "Settings copy failed")
            out.putString("error", ex.javaClass.simpleName)
        }
        return out
    }

    private fun read(
        context: Context,
        stores: Stores,
    ): JSONObject =
        runBlocking {
            val db = stores.database().openHelper.readableDatabase
            JSONObject()
                .put("version", db.version)
                .put("preferences", Base64.encodeToString(stores.appPreferences().data.first().toByteArray(), Base64.NO_WRAP))
                .put(
                    "values",
                    JSONObject().apply {
                        stores.keyValues().data.first().asMap().forEach { (key, value) -> if (value is String) put(key.name, value) }
                    },
                ).put("sounds", sounds(context).getBoolean(NAV_SOUNDS, false))
                .put(
                    "homes",
                    JSONObject().apply { homes(context).listFiles()?.forEach { put(it.name, it.readText()) } },
                ).put("tables", JSONObject().apply { tables(db).forEach { put(it, rows(db, it)) } })
        }

    private fun write(
        context: Context,
        stores: Stores,
        from: JSONObject,
    ): String =
        runBlocking {
            stores.appPreferences().updateData {
                forAnotherTv(AppPreferences.parseFrom(Base64.decode(from.getString("preferences"), Base64.DEFAULT)))
            }
            val values = from.getJSONObject("values")
            stores.keyValues().edit { all -> values.keys().forEach { all[stringPreferencesKey(it)] = values.getString(it) } }
            sounds(context).edit(true) { putBoolean(NAV_SOUNDS, from.getBoolean("sounds")) }
            val homes = from.getJSONObject("homes")
            homes.keys().forEach { name ->
                if (File(name).name == name) File(homes(context).apply { mkdirs() }, name).writeText(homes.getString(name))
            }
            val db = stores.database().openHelper.writableDatabase
            when {
                from.getInt("version") != db.version -> "settings; profiles left out (another version of Glassfin)"
                signedIn(db) -> "settings; profiles left alone (someone is signed in here)"
                else -> "settings and ${fill(db, from.getJSONObject("tables"))} rows of profiles and choices"
            }
        }

    /** What the other TV can show is its own business: no HDR format is forced on or off there. */
    private fun forAnotherTv(preferences: AppPreferences): AppPreferences {
        val playback = preferences.playbackPreferences
        val overrides =
            playback.overrides
                .toBuilder()
                .setDoviProfile5Override(HdrOverrideMode.HDR_OVERRIDE_AUTO)
                .setDoviProfile7Override(HdrOverrideMode.HDR_OVERRIDE_AUTO)
                .setDoviProfile8Override(HdrOverrideMode.HDR_OVERRIDE_AUTO)
                .setHdr10Override(HdrOverrideMode.HDR_OVERRIDE_AUTO)
                .setHdr10PlusOverride(HdrOverrideMode.HDR_OVERRIDE_AUTO)
        return preferences.toBuilder().setPlaybackPreferences(playback.toBuilder().setOverrides(overrides)).build()
    }

    private fun signedIn(db: SupportSQLiteDatabase): Boolean =
        db.query("SELECT COUNT(*) FROM users WHERE accessToken IS NOT NULL").use { it.moveToFirst() && it.getInt(0) > 0 }

    /** Every table but Seerr's, which holds sign-ins of its own. */
    private fun tables(db: SupportSQLiteDatabase): List<String> =
        db.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }.filterNot { it.startsWith("sqlite_") || it.startsWith("room_") || it.startsWith("android_") || it.contains("seerr", true) }

    private fun rows(
        db: SupportSQLiteDatabase,
        table: String,
    ): JSONArray =
        db.query("SELECT * FROM `$table`").use { c ->
            JSONArray().apply {
                while (c.moveToNext()) {
                    val row = JSONObject()
                    for (i in 0 until c.columnCount) {
                        val column = c.getColumnName(i)
                        if (table == "users" && column in SECRETS) continue
                        when (c.getType(i)) {
                            Cursor.FIELD_TYPE_INTEGER -> row.put(column, c.getLong(i))
                            Cursor.FIELD_TYPE_FLOAT -> row.put(column, c.getDouble(i))
                            Cursor.FIELD_TYPE_STRING -> row.put(column, c.getString(i))
                            Cursor.FIELD_TYPE_BLOB ->
                                row.put(column, JSONObject().put("blob", Base64.encodeToString(c.getBlob(i), Base64.NO_WRAP)))
                        }
                    }
                    put(row)
                }
            }
        }

    /** Replaces the tables' rows, all or nothing. Nobody is signed in, so nothing here is lost. */
    private fun fill(
        db: SupportSQLiteDatabase,
        from: JSONObject,
    ): Int {
        var n = 0
        val tables = tables(db).filter { from.has(it) }
        db.beginTransaction()
        try {
            db.execSQL("PRAGMA defer_foreign_keys = ON")
            tables.forEach { db.execSQL("DELETE FROM `$it`") }
            tables.forEach { table ->
                val rows = from.getJSONArray(table)
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    val columns = row.keys().asSequence().filterNot { table == "users" && it in SECRETS }.toList()
                    val values =
                        columns.map { column ->
                            when (val value = row.get(column)) {
                                is JSONObject -> Base64.decode(value.getString("blob"), Base64.DEFAULT)
                                is Int -> value.toLong()
                                else -> value
                            }
                        }
                    db.execSQL(
                        "INSERT INTO `$table` (${columns.joinToString { "`$it`" }}) VALUES (${columns.joinToString { "?" }})",
                        values.toTypedArray(),
                    )
                    n++
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return n
    }

    private fun pack(text: String): String {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(text.toByteArray()) }
        return Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
    }

    private fun unpack(data: String): String =
        GZIPInputStream(Base64.decode(data, Base64.DEFAULT).inputStream()).use { it.readBytes().decodeToString() }

    private fun sounds(context: Context) = context.getSharedPreferences("sounds", Context.MODE_PRIVATE)

    private fun homes(context: Context) = File(context.filesDir, HomeSettingsService.CUSTOM_PREF_ID)

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    private companion object {
        const val NAV_SOUNDS = "nav_sounds"
        val SECRETS = setOf("accessToken", "pin")
    }
}
