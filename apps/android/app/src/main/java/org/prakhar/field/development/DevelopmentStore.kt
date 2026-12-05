package org.prakhar.field.development

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.security.KeyStore
import java.time.OffsetDateTime
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * One versioned event stream per athlete. The revision check, validation and append
 * use the same transaction, including when two activity instances edit the same record.
 */
internal class DevelopmentStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "development-v1.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE events (
                id TEXT PRIMARY KEY NOT NULL,
                athlete TEXT NOT NULL,
                revision INTEGER NOT NULL,
                kind TEXT NOT NULL,
                stamp TEXT NOT NULL,
                payload BLOB NOT NULL,
                UNIQUE(athlete, revision)
            )""".trimIndent()
        )
    }

    override fun onConfigure(db: SQLiteDatabase) {
        // This pragma returns a result row even when it sets the value.
        db.rawQuery("PRAGMA secure_delete=ON", null).use { result ->
            check(result.moveToFirst() && result.getInt(0) == 1)
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("No development database migration from $oldVersion to $newVersion")
    }

    fun athletes(example: Boolean): List<Pair<String, String>> {
        val sameSource = if (example) "athlete LIKE 'sample-%'" else "athlete NOT LIKE 'sample-%'"
        return readableDatabase.query("events", arrayOf("athlete"), sameSource, null, "athlete", null, null)
            .use { cursor ->
                buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }.mapNotNull { athlete -> stream(athlete).profile?.let { athlete to it["alias"] } }
            .sortedBy { it.second.lowercase() }
    }

    fun stream(athlete: String): AthleteStream = read(readableDatabase, athlete)

    private fun read(db: SQLiteDatabase, athlete: String): AthleteStream =
        db.query("events", null, "athlete = ?", arrayOf(athlete), null, null, "revision ASC").use { cursor ->
            AthleteStream(buildList { while (cursor.moveToNext()) add(cursor.event()) })
        }

    fun create(values: Map<String, String>): Event =
        save(UUID.randomUUID().toString(), 0, Kind.PROFILE, values)

    fun save(athlete: String, expectedRevision: Int, kind: Kind, values: Map<String, String>): Event =
        transaction { db ->
            val stream = read(db, athlete)
            require(stream.revision == expectedRevision) {
                "This record changed in another window. Close the editor and reopen it before saving."
            }
            val clean = values.mapValues { it.value.trim() }
            checkCommand(stream, kind, clean)
            val event = Event(UUID.randomUUID().toString(), athlete, expectedRevision + 1, kind,
                OffsetDateTime.now().toString(), clean)
            db.insertOrThrow("events", null, event.row())
            event
        }

    fun delete(athlete: String, expectedRevision: Int) {
        transaction { db ->
            require(read(db, athlete).revision == expectedRevision) { "Refresh this profile before removing it." }
            db.delete("events", "athlete = ?", arrayOf(athlete))
        }
    }

    fun restoreExamples() {
        transaction { db ->
            db.delete("events", "athlete LIKE 'sample-%'", null)
            for (event in exampleEvents()) db.insertOrThrow("events", null, event.row())
        }
    }

    private fun <T> transaction(action: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val result = action(db)
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    private fun Event.row() = ContentValues().apply {
        put("id", id)
        put("athlete", athlete)
        put("revision", revision)
        put("kind", kind.name)
        put("stamp", on)
        put("payload", seal(JSONObject(data).toString(), binding(id, athlete, revision, kind)))
    }

    private fun Cursor.event(): Event {
        val id = getString(getColumnIndexOrThrow("id"))
        val athlete = getString(getColumnIndexOrThrow("athlete"))
        val revision = getInt(getColumnIndexOrThrow("revision"))
        val kind = Kind.valueOf(getString(getColumnIndexOrThrow("kind")))
        val stamp = getString(getColumnIndexOrThrow("stamp"))
        val json = JSONObject(unseal(getBlob(getColumnIndexOrThrow("payload")), binding(id, athlete, revision, kind)))
        return Event(id, athlete, revision, kind, stamp, json.keys().asSequence().associateWith { json.getString(it) })
    }

    private fun binding(id: String, athlete: String, revision: Int, kind: Kind): ByteArray =
        "$id/$athlete/$revision/${kind.name}".toByteArray(Charsets.UTF_8)

    private fun seal(payload: String, binding: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(binding)
        check(cipher.iv.size == IV_BYTES)
        return cipher.iv + cipher.doFinal(payload.toByteArray(Charsets.UTF_8))
    }

    private fun unseal(blob: ByteArray, binding: ByteArray): String {
        check(blob.size > IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob, 0, IV_BYTES))
        cipher.updateAAD(binding)
        return cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES).toString(Charsets.UTF_8)
    }

    companion object {
        private const val IV_BYTES = 12
        private const val KEY_ALIAS = "prakhar-development-v1"

        private var cachedKey: SecretKey? = null

        @Synchronized
        private fun key(): SecretKey {
            cachedKey?.let { return it }
            val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val saved = keys.getKey(KEY_ALIAS, null)
            if (saved is SecretKey) {
                cachedKey = saved
                return saved
            }
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build())
                generateKey()
            }.also { cachedKey = it }
        }
    }
}
