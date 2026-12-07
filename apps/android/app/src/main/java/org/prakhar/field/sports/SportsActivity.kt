package org.prakhar.field.sports

import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import java.text.DateFormat
import java.util.Date
import java.util.UUID
import java.util.concurrent.Executors
import org.json.JSONObject
import org.prakhar.field.PersonalProfile
import org.prakhar.field.ReviewArchive
import org.prakhar.field.SourcePlayerActivity

class SportsActivity : ComponentActivity() {
    private val surfaceColor = Color.rgb(19, 19, 41)
    private val card = Color.rgb(37, 38, 62)
    private val light = Color.rgb(248, 248, 255)
    private val muted = Color.rgb(192, 191, 214)
    private val lime = Color.rgb(218, 255, 103)
    private val lavender = Color.rgb(198, 182, 255)
    private val amber = Color.rgb(255, 188, 100)
    private val dip get() = resources.displayMetrics.density
    private fun dp(n: Int) = (n * dip + 0.5f).toInt()

    private val profile by lazy { PersonalProfile.load(this) }
    private lateinit var store: SportStore
    private lateinit var root: LinearLayout
    private lateinit var scroll: ScrollView
    private var selected: Sport? = null
    private var opened: Long? = null
    private var libraryGroup = "All"
    private var librarySearch = ""
    private var sourceReference = ""
    private var editor: (() -> Unit)? = null
    private var editorState: (() -> Bundle)? = null
    private var timingCallback: ((Values) -> Unit)? = null
    private val io by lazy { Executors.newSingleThreadExecutor() }
    private val importTiming = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        val callback = timingCallback ?: return@registerForActivityResult
        io.execute {
            val result = runCatching {
                val input = contentResolver.openInputStream(uri) ?: error("Could not open the TCX file.")
                input.use(Timing::read)
            }
            runOnUiThread {
                if (isDestroyed || timingCallback !== callback) return@runOnUiThread
                result.onSuccess(callback).onFailure { notify(it.message ?: "Could not read the TCX.") }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = surfaceColor
        window.navigationBarColor = surfaceColor
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        store = SportStore(this)
        sourceReference = intent.getStringExtra("evidence_ref").orEmpty().take(180)
        libraryGroup = savedInstanceState?.getString("libraryGroup") ?: "All"
        librarySearch = savedInstanceState?.getString("librarySearch").orEmpty()
        val initialKey = if (savedInstanceState == null) intent.getStringExtra("sport_id")
            else savedInstanceState.getString("sport")
        val sport = sports.firstOrNull { it.id == initialKey }
        val sessionId = if (savedInstanceState != null) {
            savedInstanceState.getLong("session", -1L).takeIf { it > 0 }
        } else {
            intent.getLongExtra("personal_session_id", -1L).takeIf { it > 0 }
        }
        when {
            sport != null && sessionId != null -> {
                val draft = savedInstanceState?.getBundle("editor")
                val existing = store.sessions(sport.id).firstOrNull { it.id == sessionId }
                if (savedInstanceState == null && (existing == null || existing.fictional ||
                        existing.profileId == null || existing.profileId != profile?.id)) {
                    showLibrary()
                    notify("This personal session is unavailable.")
                } else if (draft != null && existing != null) {
                    val observations = store.observations(sessionId)
                    val id = draft.getLong("observation")
                    val observation = observations.firstOrNull { it.id == id }
                    if (id == 0L || observation != null) {
                        showEditor(sport, existing.copy(revision = draft.getLong("revision")), observation,
                            observations.map(Observation::values), draft)
                    } else showSession(sport, sessionId)
                } else showSession(sport, sessionId)
            }
            sport != null -> showSport(sport)
            else -> showLibrary()
        }
        scroll.post { scroll.scrollTo(0, savedInstanceState?.getInt("scroll") ?: 0) }
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val close = editor
                val sport = selected
                when {
                    close != null -> close()
                    opened != null && sport != null -> showSport(sport)
                    sport != null -> showLibrary()
                    else -> finish()
                }
            }
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("libraryGroup", libraryGroup)
        outState.putString("librarySearch", librarySearch)
        outState.putString("sport", selected?.id)
        opened?.let { outState.putLong("session", it) }
        editorState?.invoke()?.let { outState.putBundle("editor", it) }
        outState.putInt("scroll", scroll.scrollY)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        timingCallback = null
        io.shutdownNow()
        store.close()
        super.onDestroy()
    }

    private fun viewPage(backLabel: String, onBack: () -> Unit) {
        editor = null
        editorState = null
        timingCallback = null
        scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(surfaceColor)
        }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(24))
        }
        scroll.addView(root, ViewGroup.LayoutParams(-1, -1))
        setContentView(scroll)
        button(root, backLabel, false, onBack)
    }

    private fun showLibrary() {
        selected = null
        opened = null
        viewPage("← Back", ::finish)
        h1(root, "Sport sessions").isAccessibilityHeading = true
        val search = input(root, null, librarySearch).apply {
            hint = "Search sports or drills"
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setSelection(text.length)
            setOnEditorActionListener { _, action, _ ->
                if (action != EditorInfo.IME_ACTION_SEARCH) return@setOnEditorActionListener false
                getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
                clearFocus()
                true
            }
        }
        val controls = horizontal(root).apply { gravity = Gravity.CENTER_VERTICAL }
        val count = small(controls, "", lavender).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        val choices = profile?.disciplines ?: sports
        val groups = listOf("All") + choices.map { it.group }.distinct()
        if (libraryGroup !in groups) libraryGroup = "All"
        val filter = Spinner(this, Spinner.MODE_DROPDOWN).apply {
            contentDescription = "Filter sports"
            adapter = adapter(groups)
            minimumHeight = dp(48)
            minimumWidth = dp(114)
            backgroundTintList = ColorStateList.valueOf(lavender)
            setSelection(groups.indexOf(libraryGroup).coerceAtLeast(0))
            controls.addView(this, LinearLayout.LayoutParams(-2, -2))
        }
        val list = column(root)
        fun populate() {
            list.removeAllViews()
            val term = librarySearch.trim()
            val matches = choices.filter { sport ->
                (libraryGroup == "All" || sport.group == libraryGroup) &&
                    (sport.name.contains(term, ignoreCase = true) || sport.exercise.contains(term, ignoreCase = true))
            }
            count.text = if (matches.size == 1) "1 sport" else "${matches.size} sports"
            if (matches.isEmpty()) {
                paragraph(list, "No matching sports. Try a different name or drill.")
                button(list, "Clear filters", false) {
                    libraryGroup = "All"
                    filter.setSelection(0)
                    search.text.clear()
                }
            }
            matches.forEach { sport ->
                val row = horizontal(list).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(68)
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    background = RippleDrawable(ColorStateList.valueOf(Color.argb(52, 198, 182, 255)),
                        rounded(card, 14), null)
                    layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) }
                    isFocusable = true
                    contentDescription = "${sport.name}. ${sport.exercise}"
                    setOnClickListener {
                        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(search.windowToken, 0)
                        showSport(sport)
                    }
                }
                val names = column(row).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
                text(names, sport.name, 17, light, true)
                text(names, sport.exercise, 13, muted)
                small(row, sport.group, lavender).apply {
                    layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) }
                }
            }
        }
        populate()
        val hiddenWithHistory = if (choices.size == sports.size) emptyList() else {
            val recorded = store.sportsWithRecords()
            sports.filter { it !in choices && it.id in recorded }
        }
        if (hiddenWithHistory.isNotEmpty()) {
            button(root, "Past sessions in other sports", false) {
                AlertDialog.Builder(this).setTitle("Saved sports")
                    .setItems(hiddenWithHistory.map { it.name }.toTypedArray()) { _, index ->
                        showSport(hiddenWithHistory[index])
                    }.setNegativeButton("Close", null).show()
            }
        }
        search.doAfterTextChanged {
            librarySearch = it?.toString().orEmpty()
            populate()
        }
        filter.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, index: Int, id: Long) {
                if (libraryGroup == groups[index]) return
                libraryGroup = groups[index]
                populate()
            }

            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        }
    }

    private fun showSport(sport: Sport) {
        selected = sport
        opened = null
        viewPage("← Sports", ::showLibrary)
        small(root, sport.group.uppercase(), lavender)
        h1(root, sport.name)
        h2(root, sport.exercise)
        paragraph(root, sport.protocol)
        if (sourceReference.isNotBlank()) paragraph(root, "Available evidence: $sourceReference", lavender)
        button(root, "New session", true) { createSession(sport) }
        val sessions = store.sessions(sport.id)
        val example = sessions.firstOrNull(Session::fictional)
        button(root, "Open fictional example", false) {
            val id = example?.id ?: store.create(sport, "Coaching example", "Example athlete or unit", "Training fixture", true)
            showSession(sport, id)
        }
        h2(root, "Local sessions")
        val personal = sessions.filterNot(Session::fictional)
        if (personal.isEmpty()) paragraph(root, "Saved observations will appear here.")
        personal.forEach { session ->
            val result = sport.result(store.observations(session.id).map { it.values })
            actionable(tile(root), session.title, "${session.subject} · ${result.value} ${result.label.lowercase()}") {
                showSession(sport, session.id)
            }
        }
    }

    private fun createSession(sport: Sport) {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), 0, dp(20), 0)
        }
        val title = input(form, "Session title", "Practice")
        val owner = profile
        val subject = input(form, "Athlete or unit", owner?.name ?: "Anonymous")
        val personal = owner?.let { person ->
            CheckBox(this).apply {
                text = "Add to my progress"
                setTextColor(light)
                minHeight = dp(48)
                isChecked = subject.text.toString().trim() == person.name
                form.addView(this)
                subject.doAfterTextChanged {
                    isEnabled = it?.toString()?.trim() == person.name
                    if (!isEnabled) isChecked = false
                }
            }
        }
        val setup = input(form, "Comparable setup", "")
        setup.hint = "For example, court A · same protocol"
        val error = paragraph(form, "", amber)
        val dialog = AlertDialog.Builder(this).setTitle("New ${sport.name.lowercase()} session")
            .setView(ScrollView(this).apply { addView(form) })
            .setNegativeButton("Cancel", null).setPositiveButton("Create", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val content = listOf(title, subject, setup).map { it.text.toString().trim() }
                if (content.any { it.isEmpty() || it.length > 120 }) {
                    error.text = "Fill all three fields in 120 characters or fewer."
                } else {
                    val personalId = owner?.takeIf { personal?.isChecked == true && it.name == content[1] }?.id
                    val id = store.create(sport, content[0], content[1], content[2], profileId = personalId)
                    dialog.dismiss()
                    showSession(sport, id)
                }
            }
        }
        dialog.show()
    }

    private fun showSession(sport: Sport, id: Long, showAll: Boolean = false) {
        val sessions = store.sessions(sport.id)
        val session = sessions.firstOrNull { it.id == id } ?: return showSport(sport)
        selected = sport
        opened = id
        viewPage("← ${sport.name} sessions") { showSport(sport) }
        small(root, if (session.fictional) "FICTIONAL EXAMPLE" else "ON THIS PHONE", if (session.fictional) amber else lavender)
        h1(root, session.title)
        paragraph(root, "${session.subject} · ${session.setup}")
        val events = store.observations(id)
        val values = events.map(Observation::values)
        val result = sport.result(values)
        summary(tile(root), result)
        val numerator = result.numerator
        val denominator = result.denominator
        if (numerator != null && denominator != null && denominator > 0) {
            button(root, "Open approved summary", false) { openSummary(sport, session, result, numerator, denominator) }
        }
        comparison(root, sport, session, sessions, values)
        if (values.isNotEmpty()) when (sport.id) {
            "cricket" -> {
                h2(root, "Bounce locations")
                paragraph(root, "Inside is green, Outside is amber, and Unresolved is blue.")
                root.addView(BounceMap(this, values), LinearLayout.LayoutParams(-1, dp(155)))
            }
            "badminton" -> {
                h2(root, "Returns by corner")
                root.addView(RecoveryCourt(this, values), LinearLayout.LayoutParams(-1, dp(178)))
            }
            "football" -> {
                h2(root, "Latest possession")
                val latest = values.last()
                paragraph(root, "${latest["play"]} · ${latest["unit"]} · ${latest["passer"]}")
                root.addView(PossessionPitch(this, latest), LinearLayout.LayoutParams(-1, dp(148)))
            }
        }
        groupResults(root, sport, values)
        button(root, "Add ${sport.event}", true) { showEditor(sport, session, null, values) }
        h2(root, "Reviewed evidence")
        if (events.isEmpty()) paragraph(root, "Add the first observation to start the session.")
        val shown = if (showAll) events else events.takeLast(36)
        shown.forEachIndexed { i, row ->
            val index = i + events.size - shown.size
            val issue = sport.flag(row.values, values, index)
            val item = tile(root)
            if (issue != null) small(item, issue, amber)
            val caption = sport.fields.filter { it.visible(row.values) && !row.values[it.key].isNullOrEmpty() }
                .joinToString(" · ") { row.values[it.key].orEmpty() }
            val suffix = row.evidence.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()
            actionable(item, "${sport.event.replaceFirstChar(Char::uppercaseChar)} ${index + 1}",
                "$caption\n${row.source}$suffix") {
                showEditor(sport, session, row, values)
            }
        }
        if (shown.size < events.size) button(root, "Show all ${events.size} observations", false) { showSession(sport, id, true) }
        button(root, if (session.fictional) "Reset fictional example" else "Delete local session", false) {
            AlertDialog.Builder(this).setTitle("Delete session?")
                .setMessage("This removes the observations and correction history stored on this phone.")
                .setNegativeButton("Keep", null).setPositiveButton("Delete") { _, _ ->
                    if (!store.delete(session)) notify("The session was changed. Reopen it to review the latest.")
                    showSport(sport)
                }.show()
        }
    }

    private fun openSummary(sport: Sport, session: Session, result: Result, numerator: Int, denominator: Int) {
        val settings = getSharedPreferences("sport-identity", MODE_PRIVATE)
        val installation = settings.getString("installation", null) ?: UUID.randomUUID().toString().also {
            if (!settings.edit().putString("installation", it).commit()) {
                notify("Could not store this installation’s local identifier.")
                return
            }
        }
        val handle = UUID.nameUUIDFromBytes("$installation:${session.id}".toByteArray()).toString()
        val destination = Intent().setClassName(packageName, "org.prakhar.field.sync.FieldSyncActivity")
            .putExtra("sport_id", sport.id)
            .putExtra("session_id", handle)
            .putExtra("metric_label", result.label)
            .putExtra("metric_value", result.value)
            .putExtra("numerator", numerator)
            .putExtra("denominator", denominator)
            .putExtra("revision", session.revision)
            .putExtra("session_time_ms", session.created)
            .putExtra("fictional", session.fictional)
            .putExtra("source", if (session.fictional) "Fictional example" else "Coach-reviewed local session")
        runCatching { startActivity(destination) }.onFailure { notify("Approved summary is unavailable in this build.") }
    }

    private fun comparison(base: LinearLayout, sport: Sport, session: Session, sessions: List<Session>, current: List<Values>) {
        if (current.isEmpty()) return
        val currentTerms = current.map(sport.baselineCondition).distinct()
        if (currentTerms.size != 1) {
            paragraph(base, "Mixed record conditions · comparison withheld.", amber)
            return
        }
        val matched = if (sport.id == "athletics" && current.size >= 2) {
            current.dropLast(1).firstOrNull { sport.baselineCondition(it) == currentTerms.first() }
                ?.let { "Earlier run in this session" to listOf(it) }
        } else {
            sessions.asReversed().asSequence().filter { candidate ->
                candidate.id < session.id && candidate.subject.equals(session.subject, true) &&
                    candidate.setup.equals(session.setup, true) && candidate.fictional == session.fictional
            }.map { candidate -> candidate.title to store.observations(candidate.id).map(Observation::values) }
                .firstOrNull { (_, rows) -> rows.isNotEmpty() && rows.map(sport.baselineCondition).distinct() == currentTerms }
        }
        if (matched != null) {
            val previous = sport.result(matched.second)
            val latest = sport.result(current)
            val box = tile(base)
            small(box, "COMPARABLE BASELINE", lavender)
            h2(box, "${previous.value}  →  ${latest.value}")
            paragraph(box, "${matched.first} · ${latest.label}\n${previous.detail}")
        }
    }

    private fun groupResults(parent: LinearLayout, sport: Sport, rows: List<Values>) {
        val key = when (sport.id) {
            "badminton" -> "corner"
            "football", "handball" -> "unit"
            "hockey" -> "side"
            "volleyball" -> "rotation"
            "gymnastics" -> "id"
            "table-tennis" -> "serve"
            "basketball" -> "lineup"
            else -> return
        }
        val groups = rows.groupBy { it[key].orEmpty() }.filterKeys(String::isNotBlank)
        if (groups.isEmpty()) return
        val box = tile(parent)
        small(box, when (key) {
            "id" -> "BY ATTEMPT"
            "serve" -> "BY SERVE PATTERN"
            "unit" -> "BY PLAYING UNIT"
            else -> "BY ${key.uppercase()}"
        }, lavender)
        groups.entries.take(18).forEach { (value, subset) ->
            val result = sport.result(subset)
            paragraph(box, "$value   ${result.value} · ${result.detail}")
        }
    }

    private fun showEditor(sport: Sport, session: Session, observation: Observation?, rows: List<Values>, draft: Bundle? = null) {
        viewPage("← Session") { showSession(sport, session.id) }
        editor = { showSession(sport, session.id) }
        small(root, if (session.fictional) "FICTIONAL EXAMPLE" else "COACH REVIEW", if (session.fictional) amber else lavender)
        h1(root, if (observation == null) "Add ${sport.event}" else "Review ${sport.event}")
        paragraph(root, sport.protocol)
        val values = observation?.values.orEmpty().toMutableMap()
        if (observation == null) defaults(sport, rows, values)
        draft?.getBundle("fields")?.let { stored ->
            for (key in stored.keySet()) values[key] = stored.getString(key).orEmpty()
        }
        val inputs = mutableMapOf<String, EditText>()
        val menus = mutableMapOf<String, Spinner>()
        val labels = mutableMapOf<String, View>()
        if (sport.id == "cricket") {
            root.addView(BounceMap(this, listOf(values)) { x, y ->
                inputs["x"]?.setText(format(x))
                inputs["y"]?.setText(format(y))
                val option = if (bounceInside(x, y)) "Inside" else "Outside"
                Toast.makeText(this, "Map suggests $option. Confirm the reviewed call below.", Toast.LENGTH_LONG).show()
            }, LinearLayout.LayoutParams(-1, dp(142)))
        }
        for (field in sport.fields) {
            val group = column(root)
            labels[field.key] = group
            val label = small(group, field.label, muted)
            val initial = values[field.key].orEmpty()
            if (field.options.isEmpty()) {
                inputs[field.key] = input(group, null, initial, field.range != null, field.integer).apply {
                    id = View.generateViewId()
                    label.labelFor = id
                }
            } else {
                menus[field.key] = picker(group, field.options, initial).apply {
                    id = View.generateViewId()
                    label.labelFor = id
                }
            }
        }
        fun valuesFromForm(): Values = sport.fields.associate { field ->
            field.key to (inputs[field.key]?.text?.toString()?.trim() ?: menus[field.key]?.selectedItem?.toString().orEmpty())
        }
        fun update() {
            val now = valuesFromForm()
            sport.fields.forEach { field -> labels[field.key]?.visibility = if (field.visible(now)) View.VISIBLE else View.GONE }
        }
        menus.values.forEach { menu ->
            menu.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) = update()
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = update()
            }
        }
        update()
        if (sport.id in listOf("athletics", "badminton")) timingControls(root, sport, inputs, menus)
        val evidence = input(root, "Evidence reference", draft?.getString("evidence") ?: observation?.evidence ?: sourceReference)
        evidence.hint = "Optional clip time or official sheet"
        if (motionEvidence(evidence.text.toString()) != null) {
            button(root, "Play original evidence", false) {
                val reference = motionEvidence(evidence.text.toString())
                if (reference == null) notify("Enter the archived motion reference to reopen the video.")
                else openVideo(reference)
            }
        }
        val sources = listOf("Coach observation", "Video review", "Official record", "Timing file", "Reviewed ARCore proposal")
        val referenceSource = when {
            sourceReference.startsWith("ARCore ") -> "Reviewed ARCore proposal"
            sourceReference.isNotBlank() -> "Video review"
            else -> "Coach observation"
        }
        val defaultSource = draft?.getString("source") ?: observation?.source ?: referenceSource
        small(root, "Source", muted)
        val source = picker(root, sources, defaultSource)
        val reason = if (observation != null) input(root, "Reason for revision", draft?.getString("reason").orEmpty()).apply {
            hint = "Required to preserve the audit trail"
        } else null
        editorState = {
            Bundle().apply {
                putLong("observation", observation?.id ?: 0L)
                putLong("revision", session.revision)
                putBundle("fields", Bundle().apply {
                    valuesFromForm().forEach { (key, value) -> putString(key, value.take(180)) }
                })
                putString("evidence", evidence.text.toString().take(180))
                putString("source", source.selectedItem.toString())
                putString("reason", reason?.text?.toString()?.take(180))
            }
        }
        val problem = paragraph(root, "", amber)
        button(root, if (observation == null) "Save observation" else "Save revision", true) {
            val issue = runCatching {
                store.save(session, observation?.id, sport, valuesFromForm(), evidence.text.toString().trim(),
                    if (valuesFromForm()["method"] == "TCX import") "Timing file" else source.selectedItem.toString(),
                    reason?.text?.toString()?.trim().orEmpty())
            }.getOrElse { "Could not save this observation. Reopen the session and retry." }
            if (issue == null) showSession(sport, session.id)
            else {
                problem.text = issue
                notify(issue)
            }
        }
        if (observation != null) {
            h2(root, "Correction history")
            store.revisions(session.id, observation.id).forEach { revision ->
                val item = tile(root)
                small(item, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(revision.time)), lavender)
                h2(item, revision.reason)
                revision.initial?.let { paragraph(item, "Earlier · ${describe(sport, it)}") }
                paragraph(item, "Saved · ${describe(sport, revision.updated)}")
            }
        }
    }

    private fun openVideo(reference: MotionEvidence) {
        val uri = ReviewArchive(this).sourceVideo(reference.id)
        if (uri == null) {
            notify("The original video was removed or was omitted from the saved review.")
            return
        }
        startActivity(Intent(this, SourcePlayerActivity::class.java)
            .setData(uri)
            .putExtra("position", reference.elapsedMs))
    }

    private fun describe(sport: Sport, encoded: String): String {
        val obj = JSONObject(encoded)
        val fields = obj.getJSONObject("fields")
        val values = sport.fields.mapNotNull {
            fields.optString(it.key).takeIf(String::isNotBlank)?.let { value -> "${it.label} $value" }
        }
        return (values + obj.getString("source") + obj.getString("evidence")).filter(String::isNotBlank).joinToString(" · ")
    }

    private fun timingControls(parent: LinearLayout, sport: Sport, inputs: Map<String,EditText>, menus: Map<String,Spinner>) {
        val tools = tile(parent)
        small(tools, "MANUAL STOPWATCH", lavender)
        var started = 0L
        var split = false
        if (sport.id == "athletics") {
            button(tools, "Start 800 m timer", false) {
                started = SystemClock.elapsedRealtime()
                split = false
                notify("Timer started.")
            }
            button(tools, "Mark first lap", false) {
                if (started == 0L) notify("Start the timer first.")
                else {
                    inputs["first"]?.setText(format((SystemClock.elapsedRealtime() - started) / 1000.0))
                    split = true
                }
            }
            button(tools, "Mark finish", false) {
                if (!split) notify("Mark the first lap before the finish.")
                else {
                    inputs["finish"]?.setText(format((SystemClock.elapsedRealtime() - started) / 1000.0))
                    menus["method"]?.setSelection(0)
                    started = 0L
                    split = false
                }
            }
            timingCallback = { timing ->
                inputs["first"]?.setText(timing.getValue("first"))
                inputs["finish"]?.setText(timing.getValue("finish"))
                menus["method"]?.setSelection(3)
                notify("Review the imported splits and save when ready.")
            }
            button(tools, "Import TCX splits", false) {
                importTiming.launch(arrayOf("application/xml", "text/xml", "application/octet-stream", "application/vnd.garmin.tcx+xml"))
            }
        } else {
            button(tools, "Mark corner contact", false) {
                started = SystemClock.elapsedRealtime()
                notify("Corner marked.")
            }
            button(tools, "Mark base return", false) {
                if (started == 0L) notify("Mark corner contact first.")
                else {
                    inputs["duration"]?.setText(format((SystemClock.elapsedRealtime() - started) / 1000.0))
                    menus["call"]?.setSelection(0)
                    started = 0L
                }
            }
        }
    }

    private fun defaults(sport: Sport, rows: List<Values>, values: MutableMap<String,String>) {
        val previous = rows.lastOrNull()
        val counter = when (sport.id) {
            "badminton" -> "feed"
            "cricket" -> "delivery"
            "volleyball" -> "serve"
            "basketball" -> "shot"
            "table-tennis" -> "rally"
            "boxing" -> "round"
            else -> null
        }
        if (counter != null) values[counter] = ((rows.maxOfOrNull { it.n(counter).toInt() } ?: 0) + 1).toString()
        sport.fields.filter { it.options.isNotEmpty() }.forEach { field ->
            values[field.key] = when {
                field.key == "call" && "Unresolved" in field.options -> "Unresolved"
                field.key == "status" && "Pending" in field.options -> "Pending"
                else -> previous?.get(field.key)?.takeIf { it in field.options } ?: field.options.first()
            }
        }
        when (sport.id) {
            "badminton" -> {
                values["base"] = previous?.get("base") ?: "Centre tape"
                values["deadline"] = previous?.get("deadline") ?: "1"
            }
            "football" -> {
                values["line"] = previous?.get("line") ?: "55"
                values["unit"] = previous?.get("unit").orEmpty()
            }
            "kabaddi" -> {
                values["beforeUs"] = previous?.get("afterUs") ?: "0"
                values["beforeThem"] = previous?.get("afterThem") ?: "0"
            }
        }
    }

    private fun summary(parent: LinearLayout, result: Result) {
        small(parent, result.label.uppercase(), lavender)
        text(parent, result.value, 44, lime, bold = true)
        paragraph(parent, result.detail)
        val numerator = result.numerator
        val denominator = result.denominator
        if (numerator != null && denominator != null && denominator > 0) {
            val progress = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
            progress.max = denominator
            progress.progress = numerator
            progress.progressTintList = ColorStateList.valueOf(lime)
            progress.contentDescription = "$numerator out of $denominator"
            parent.addView(progress, LinearLayout.LayoutParams(-1, dp(12)))
        }
    }

    private fun column(parent: LinearLayout) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        parent.addView(this, LinearLayout.LayoutParams(-1, -2))
    }

    private fun horizontal(parent: LinearLayout) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        parent.addView(this, LinearLayout.LayoutParams(-1, -2))
    }

    private fun tile(parent: LinearLayout) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = rounded(card, 18)
        parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(11) })
    }

    private fun rounded(fill: Int, radius: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
    }

    private fun text(parent: LinearLayout, value: String, size: Int, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            setTextColor(color)
            textSize = size.toFloat()
            setLineSpacing(dp(2).toFloat(), 1.0f)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            parent.addView(this, LinearLayout.LayoutParams(-1, -2))
        }

    private fun h1(parent: LinearLayout, value: String) = text(parent, value, 34, light, true)
    private fun h2(parent: LinearLayout, value: String) = text(parent, value, 20, light, true).apply {
        setPadding(0, dp(8), 0, dp(3))
    }
    private fun small(parent: LinearLayout, value: String, color: Int) = text(parent, value, 13, color, true)
    private fun paragraph(parent: LinearLayout, value: String, color: Int = muted) = text(parent, value, 15, color).apply {
        setPadding(0, dp(4), 0, dp(6))
    }

    private fun button(parent: LinearLayout, label: String, primary: Boolean, action: () -> Unit) {
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(52)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            setTextColor(if (primary) surfaceColor else light)
            background = RippleDrawable(ColorStateList.valueOf(Color.argb(52, 198, 182, 255)),
                rounded(if (primary) lime else card, 14), null)
            setOnClickListener { action() }
            parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(8)
                bottomMargin = dp(6)
            })
        }
    }

    private fun actionable(parent: LinearLayout, title: String, detail: String, action: () -> Unit) {
        val label = h2(parent, title)
        val description = paragraph(parent, detail)
        parent.minimumHeight = dp(56)
        parent.isFocusable = true
        parent.contentDescription = "$title. $detail"
        label.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        description.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        parent.background = RippleDrawable(ColorStateList.valueOf(Color.argb(52, 198, 182, 255)), rounded(card, 18), null)
        parent.setOnClickListener { action() }
    }

    private fun input(parent: LinearLayout, label: String?, value: String, numeric: Boolean = false, integer: Boolean = false): EditText {
        val view = EditText(this).apply {
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER or (if (integer) 0 else InputType.TYPE_NUMBER_FLAG_DECIMAL)
                else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setSingleLine(true)
            setTextColor(light)
            setHintTextColor(muted)
            setText(value)
            minHeight = dp(50)
            setPadding(dp(14), dp(5), dp(14), dp(5))
            background = rounded(card, 12)
            label?.let { hint = it }
        }
        label?.let {
            view.id = View.generateViewId()
            small(parent, it, muted).labelFor = view.id
        }
        parent.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4); bottomMargin = dp(10) })
        return view
    }

    private fun picker(parent: LinearLayout, options: List<String>, initial: String): Spinner = Spinner(this, Spinner.MODE_DROPDOWN).apply {
        adapter = adapter(options)
        setSelection(options.indexOf(initial).coerceAtLeast(0))
        minimumHeight = dp(50)
        parent.addView(this, LinearLayout.LayoutParams(-1, dp(50)))
    }

    private fun adapter(options: List<String>) = ArrayAdapter(this, android.R.layout.simple_spinner_item, options).apply {
        setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
    }
    private fun notify(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
