package org.prakhar.field.assessment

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

internal data class StationAttempt(
    val id: String,
    val revision: Int,
    val createdAt: String,
    val values: Map<String, String>
) {
    val state get() = AttemptState.valueOf(values.getValue("state"))
    val value get() = assessmentNumber(values["value"].orEmpty())
}

internal data class StationGoal(
    val attempt: String,
    val revision: Int,
    val target: Double,
    val due: String,
    val createdAt: String,
    val cue: String
)

internal class AssessmentStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "assessment-register.db", null, 1) {
    private val encryptionKey by lazy {
        synchronized(KeyStore::class.java) {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val alias = "prakhar-assessment-aes-v1"
            (store.getKey(alias, null) as? SecretKey) ?: KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
            ).run {
                init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build())
                generateKey()
            }
        }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        db.rawQuery("PRAGMA secure_delete = ON", null).use { cursor ->
            check(cursor.moveToFirst() && cursor.getInt(0) == 1) { "Secure deletion is unavailable." }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE queue (athlete TEXT PRIMARY KEY NOT NULL)")
        db.execSQL(
            """CREATE TABLE attempts (
              id TEXT NOT NULL, revision INTEGER NOT NULL, athlete TEXT NOT NULL, station TEXT NOT NULL,
              timestamp TEXT NOT NULL, payload BLOB NOT NULL, PRIMARY KEY(id, revision)
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX attempts_lookup ON attempts(athlete, station, timestamp)")
        db.execSQL(
            """CREATE TABLE goals (
              id TEXT PRIMARY KEY NOT NULL, athlete TEXT NOT NULL, station TEXT NOT NULL,
              attempt TEXT NOT NULL, revision INTEGER NOT NULL, payload BLOB NOT NULL
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX goals_lookup ON goals(athlete, station)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("No assessment migration from $oldVersion to $newVersion")
    }

    fun athletes(): List<String> = readableDatabase.query(
        "queue", arrayOf("athlete"), null, null, null, null, "athlete ASC"
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    fun enqueue(code: String) {
        require(code == athleteCode(code)) { "Use an athlete code such as ATH-14." }
        writableDatabase.insertWithOnConflict("queue", null, ContentValues().apply { put("athlete", code) },
            SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun attempts(athlete: String, station: String): List<StationAttempt> = readableDatabase.query(
        "attempts", null, "athlete = ? AND station = ?", arrayOf(athlete, station), null, null,
        "rowid DESC"
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.attempt()) } }

    fun goals(athlete: String, station: String): List<StationGoal> = readableDatabase.query(
        "goals", null, "athlete = ? AND station = ?", arrayOf(athlete, station), null, null, "rowid DESC"
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                val id = cursor.string("id")
                val values = decode(cursor, "goal/$id")
                add(StationGoal(cursor.string("attempt"), cursor.getInt(cursor.getColumnIndexOrThrow("revision")),
                    values.getValue("target").toDouble(), values.getValue("due"), values.getValue("stamp"), values.getValue("cue")))
            }
        }
    }

    fun saveAttempt(station: AssessmentStation, input: Map<String, String>, previous: StationAttempt?) {
        val problem = validateAttempt(station, input, previous != null)
        require(problem == null) { problem ?: "Invalid attempt." }
        val state = AttemptState.valueOf(input.getValue("state"))
        val values = input + ("athlete" to requireNotNull(athleteCode(input.getValue("athlete")))) +
            ("value" to if (state.observed) input["value"].orEmpty() else "")
        val athlete = values.getValue("athlete")
        transaction { db ->
            check(db.query("queue", arrayOf("athlete"), "athlete = ?", arrayOf(athlete), null, null, null)
                .use(Cursor::moveToFirst)) { "This athlete is no longer in the local queue." }
            val id = previous?.id ?: UUID.randomUUID().toString()
            if (previous != null) {
                check(latestRevision(db, id, athlete, station.id) == previous.revision) {
                    "This attempt changed in another window. Reopen the saved version."
                }
            }
            val revision = (previous?.revision ?: 0) + 1
            db.insertOrThrow("attempts", null, ContentValues().apply {
                put("id", id)
                put("revision", revision)
                put("athlete", athlete)
                put("station", station.id)
                put("timestamp", OffsetDateTime.now().toString())
                put("payload", encode(values, "attempt/$id/$revision"))
            })
        }
    }

    fun saveGoal(station: AssessmentStation, attempt: StationAttempt, target: Double, due: String, cue: String) {
        require(station.direction != Direction.NONE && attempt.state == AttemptState.CONFIRMED && inRange(station, target))
        require(cue.isNotBlank())
        val athlete = attempt.values.getValue("athlete")
        transaction { db ->
            check(latestRevision(db, attempt.id, athlete, station.id) == attempt.revision) {
                "The baseline changed. Review its latest revision before setting a goal."
            }
            val id = UUID.randomUUID().toString()
            db.insertOrThrow("goals", null, ContentValues().apply {
                put("id", id)
                put("athlete", athlete)
                put("station", station.id)
                put("attempt", attempt.id)
                put("revision", attempt.revision)
                put("payload", encode(mapOf(
                    "target" to target.toString(), "due" to due, "cue" to cue,
                    "stamp" to OffsetDateTime.now().toString()
                ), "goal/$id"))
            })
        }
    }

    fun removeAthlete(athlete: String) = transaction { db ->
        for (table in listOf("attempts", "goals", "queue")) db.delete(table, "athlete = ?", arrayOf(athlete))
    }

    private fun latestRevision(db: SQLiteDatabase, id: String, athlete: String, station: String) =
        db.query("attempts", arrayOf("revision"), "id = ? AND athlete = ? AND station = ?",
            arrayOf(id, athlete, station), null, null, "revision DESC", "1").use {
            if (it.moveToFirst()) it.getInt(0) else 0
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

    private fun Cursor.attempt(): StationAttempt {
        val id = string("id")
        val revision = getInt(getColumnIndexOrThrow("revision"))
        return StationAttempt(id, revision, string("timestamp"), decode(this, "attempt/$id/$revision"))
    }

    private fun Cursor.string(column: String) = getString(getColumnIndexOrThrow(column))

    private fun encode(values: Map<String, String>, reference: String): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey)
        cipher.updateAAD(reference.encodeToByteArray())
        check(cipher.iv.size == 12)
        return cipher.iv + cipher.doFinal(JSONObject(values).toString().encodeToByteArray())
    }

    private fun decode(cursor: Cursor, reference: String): Map<String, String> {
        val blob = cursor.getBlob(cursor.getColumnIndexOrThrow("payload"))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, encryptionKey, GCMParameterSpec(128, blob, 0, 12))
        cipher.updateAAD(reference.encodeToByteArray())
        val objectValue = JSONObject(cipher.doFinal(blob, 12, blob.size - 12).decodeToString())
        return objectValue.keys().asSequence().associateWith { objectValue.getString(it) }
    }
}
