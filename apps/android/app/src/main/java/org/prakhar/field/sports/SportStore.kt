package org.prakhar.field.sports

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject

internal data class Session(
    val id: Long, val sport: String, val title: String, val subject: String, val setup: String,
    val fictional: Boolean, val revision: Long, val created: Long, val profileId: String? = null
)
internal data class Observation(val id: Long, val values: Values, val evidence: String, val source: String)
internal data class Revision(val initial: String?, val updated: String, val reason: String, val time: Long)

internal class SportStore(context: Context) : SQLiteOpenHelper(context, "sport-sessions.db", null, 2) {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE sessions (
            id INTEGER PRIMARY KEY AUTOINCREMENT, sport TEXT NOT NULL, title TEXT NOT NULL,
            subject TEXT NOT NULL, setup TEXT NOT NULL, fictional INTEGER NOT NULL DEFAULT 0,
            revision INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL,
            profile_id TEXT CHECK (profile_id IS NULL OR fictional = 0)
        )""")
        db.execSQL("""CREATE TABLE observations (
            id INTEGER PRIMARY KEY AUTOINCREMENT, session_id INTEGER NOT NULL REFERENCES sessions(id) ON DELETE CASCADE,
            fields TEXT NOT NULL, evidence TEXT NOT NULL, source TEXT NOT NULL
        )""")
        db.execSQL("""CREATE TABLE revisions (
            id INTEGER PRIMARY KEY AUTOINCREMENT, session_id INTEGER NOT NULL REFERENCES sessions(id) ON DELETE CASCADE,
            event_id INTEGER NOT NULL REFERENCES observations(id) ON DELETE CASCADE,
            initial TEXT, updated TEXT NOT NULL, reason TEXT NOT NULL, happened INTEGER NOT NULL
        )""")
        db.execSQL("CREATE INDEX sport_sessions ON sessions(sport, fictional, id)")
        db.execSQL("CREATE INDEX session_observations ON observations(session_id, id)")
        db.execSQL("CREATE INDEX event_revisions ON revisions(event_id, id)")
        db.execSQL("CREATE UNIQUE INDEX sport_example ON sessions(sport) WHERE fictional=1")
        db.execSQL("CREATE INDEX personal_history ON sessions(profile_id, id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion == 1 && newVersion == 2) { "Unexpected sports schema $oldVersion to $newVersion" }
        // A matching display name alone cannot attribute somebody else's records to the owner.
        db.execSQL("ALTER TABLE sessions ADD COLUMN profile_id TEXT CHECK (profile_id IS NULL OR fictional = 0)")
        db.execSQL("CREATE INDEX personal_history ON sessions(profile_id, id)")
    }

    fun sportsWithRecords(): Set<String> = readableDatabase.rawQuery(
        "SELECT DISTINCT sport FROM sessions WHERE fictional = 0", null
    ).use { rows ->
        buildSet { while (rows.moveToNext()) add(rows.getString(0)) }
    }

    fun sessions(sport: String): List<Session> = readSessions("sport=?", sport, "fictional, id DESC")

    fun sessionsForProfile(profileId: String): List<Session> =
        readSessions("profile_id=? AND fictional=0", profileId, "id DESC")

    private fun readSessions(where: String, value: String, order: String): List<Session> = readableDatabase.query(
        "sessions", null, where, arrayOf(value), null, null, order
    ).use { rows ->
        buildList {
            while (rows.moveToNext()) add(Session(
                rows.getLong(rows.getColumnIndexOrThrow("id")),
                rows.getString(rows.getColumnIndexOrThrow("sport")),
                rows.getString(rows.getColumnIndexOrThrow("title")),
                rows.getString(rows.getColumnIndexOrThrow("subject")),
                rows.getString(rows.getColumnIndexOrThrow("setup")),
                rows.getInt(rows.getColumnIndexOrThrow("fictional")) != 0,
                rows.getLong(rows.getColumnIndexOrThrow("revision")),
                rows.getLong(rows.getColumnIndexOrThrow("created")),
                rows.getString(rows.getColumnIndexOrThrow("profile_id"))
            ))
        }
    }

    fun create(sport: Sport, title: String, subject: String, setup: String, example: Boolean = false,
               profileId: String? = null): Long {
        require(title.isNotBlank() && title.length <= 120 && subject.isNotBlank() && subject.length <= 120 &&
            setup.isNotBlank() && setup.length <= 120)
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (example) {
                val existing = sessions(sport.id).firstOrNull { it.fictional }
                if (existing != null) {
                    db.setTransactionSuccessful()
                    return existing.id
                }
            }
            val now = System.currentTimeMillis()
            val id = db.insertOrThrow("sessions", null, ContentValues().apply {
                put("sport", sport.id)
                put("title", title)
                put("subject", subject)
                put("setup", setup)
                put("fictional", if (example) 1 else 0)
                if (!example && !profileId.isNullOrBlank()) put("profile_id", profileId)
                put("created", now)
            })
            if (example) sport.fixture().forEach { value ->
                insert(db, id, value, "Training fixture", "Fictional example", now)
            }
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    fun observations(session: Long): List<Observation> = readableDatabase.query(
        "observations", arrayOf("id", "fields", "evidence", "source"), "session_id=?",
        arrayOf(session.toString()), null, null, "id"
    ).use { rows ->
        buildList {
            while (rows.moveToNext()) {
                val obj = JSONObject(rows.getString(1))
                val values = obj.keys().asSequence().associateWith(obj::getString)
                add(Observation(rows.getLong(0), values, rows.getString(2), rows.getString(3)))
            }
        }
    }

    fun revisions(session: Long, event: Long): List<Revision> = readableDatabase.query(
        "revisions", arrayOf("initial", "updated", "reason", "happened"),
        "session_id=? AND event_id=?", arrayOf(session.toString(), event.toString()), null, null, "id DESC"
    ).use { rows ->
        buildList {
            while (rows.moveToNext()) add(Revision(
                if (rows.isNull(0)) null else rows.getString(0), rows.getString(1), rows.getString(2), rows.getLong(3)
            ))
        }
    }

    fun save(session: Session, id: Long?, sport: Sport, values: Values, evidence: String,
             source: String, reason: String): String? {
        require(session.sport == sport.id)
        if (evidence.length > 180 || reason.length > 180) return "Use 180 characters or fewer for evidence and reason."
        if (id != null && reason.isBlank()) return "Record why this observation changed."
        val db = writableDatabase
        db.beginTransaction()
        try {
            val changed = db.compileStatement("UPDATE sessions SET revision=revision+1 WHERE id=? AND revision=?").use {
                it.bindLong(1, session.id)
                it.bindLong(2, session.revision)
                it.executeUpdateDelete()
            }
            if (changed != 1) return "This session changed. Close the editor and reopen the latest observation."
            val existing = observations(session.id)
            val normalized = sport.sanitized(values)
            sport.error(normalized, existing.filter { it.id != id }.map { it.values })?.let { return it }
            val attributed = if (session.fictional) "Fictional example" else source
            val time = System.currentTimeMillis()
            if (id == null) insert(db, session.id, normalized, evidence, attributed, time)
            else {
                val old = existing.firstOrNull { it.id == id } ?: return "That observation was removed."
                if (normalized == old.values && evidence == old.evidence && attributed == old.source) return "No changes to save."
                db.update("observations", content(normalized, evidence, attributed), "id=? AND session_id=?",
                    arrayOf(id.toString(), session.id.toString()))
                revision(db, session.id, id, describe(old.values, old.evidence, old.source),
                    describe(normalized, evidence, attributed), reason, time)
            }
            db.setTransactionSuccessful()
            return null
        } finally {
            db.endTransaction()
        }
    }

    fun delete(session: Session): Boolean = writableDatabase.delete(
        "sessions", "id=? AND revision=?", arrayOf(session.id.toString(), session.revision.toString())
    ) == 1

    private fun insert(db: SQLiteDatabase, session: Long, values: Values, evidence: String,
                       source: String, timestamp: Long) {
        val id = db.insertOrThrow("observations", null, content(values, evidence, source).apply { put("session_id", session) })
        revision(db, session, id, null, describe(values, evidence, source), "First observation", timestamp)
    }

    private fun content(values: Values, evidence: String, source: String) = ContentValues().apply {
        put("fields", JSONObject(values).toString())
        put("evidence", evidence)
        put("source", source)
    }

    private fun revision(db: SQLiteDatabase, session: Long, event: Long, first: String?,
                         updated: String, reason: String, time: Long) {
        db.insertOrThrow("revisions", null, ContentValues().apply {
            put("session_id", session)
            put("event_id", event)
            put("initial", first)
            put("updated", updated)
            put("reason", reason)
            put("happened", time)
        })
    }

    private fun describe(values: Values, evidence: String, source: String): String = JSONObject().apply {
        put("fields", JSONObject(values))
        put("evidence", evidence)
        put("source", source)
    }.toString()
}
