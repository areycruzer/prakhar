package org.prakhar.field.sync

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import org.json.JSONArray
import org.json.JSONObject
import org.prakhar.field.ink
import org.prakhar.field.lime
import org.prakhar.field.soft
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.UUID
import java.time.YearMonth
import java.time.Instant
import java.time.ZoneOffset
import android.util.Base64
import java.util.concurrent.Executors

class FieldSyncActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val preferences by lazy { getSharedPreferences("summary-outbox-v1", MODE_PRIVATE) }
    private lateinit var messages: TextView
    private lateinit var endpoint: EditText
    private lateinit var account: EditText
    private lateinit var credential: EditText
    private lateinit var publish: Button
    private lateinit var goal: Button
    private lateinit var target: EditText
    private lateinit var report: Button

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.statusBarColor=ink
        window.navigationBarColor=ink
        val density=resources.displayMetrics.density
        val layout=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            val padding=(20*density).toInt()
            setPadding(padding,padding,padding,padding)
            setBackgroundColor(ink)
        }
        fun label(value: String, size: Float, color: Int = soft): TextView =
            TextView(this).apply { text=value; textSize=size; setTextColor(color); setPadding(0,8,0,12); layout.addView(this) }
        fun input(name: String): EditText = EditText(this).apply {
            hint=name
            contentDescription=name
            setSingleLine()
            setHintTextColor(soft)
            setTextColor(android.graphics.Color.WHITE)
            layout.addView(this,LinearLayout.LayoutParams(-1,-2))
        }
        fun button(name: String, primary: Boolean=false, act: () -> Unit): Button =
            Button(this).apply {
                text=name
                isAllCaps=false
                typeface=Typeface.DEFAULT_BOLD
                setTextColor(if(primary) ink else Color.WHITE)
                background=RippleDrawable(ColorStateList.valueOf(0x33444444),GradientDrawable().apply {
                    cornerRadius=14*density
                    setColor(if(primary) lime else Color.rgb(28,47,48))
                },null)
                setOnClickListener { act() }
                layout.addView(this,LinearLayout.LayoutParams(-1,(50*density).toInt()).apply { bottomMargin=(8*density).toInt() })
            }
        label("Review and sync",28f,lime)
        val sport=intent.getStringExtra("sport_id")
        val demo=intent.getBooleanExtra("fictional",false)
        val hits=intent.getIntExtra("numerator",-1)
        val attempts=intent.getIntExtra("denominator",0)
        val candidate=sport!=null && hits in 0..attempts && attempts>0
        label(if(candidate) "${intent.getStringExtra("metric_label")} · $hits of $attempts"
            else "Open an approved sport summary or fetch an officer report.",18f,android.graphics.Color.WHITE)
        label("Sharing sends the sport, the two counts and an authorized athlete ID. Review evidence stays on this device.",15f)
        if (demo) label("Fictional session",14f,lime)
        endpoint=input("Institution HTTPS URL").apply { setText(preferences.getString("origin","")) }
        account=input(if (demo) "Fictional subject ID" else "Authorized athlete ID")
        if(demo) account.setText("practice-athlete")
        credential=input("Short-lived access token").apply {
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO
        }
        target=input("Optional goal threshold in hits").apply {
            inputType=InputType.TYPE_CLASS_NUMBER
            visibility=if(candidate) View.VISIBLE else View.GONE
        }
        messages=label("",15f)
        publish=button("Approve and send",true) { submit(false) }.apply { isEnabled=candidate }
        goal=button("Approve goal outcome") { submit(false, true) }.apply {
            isEnabled=candidate
            visibility=if(candidate) View.VISIBLE else View.GONE
        }
        report=button("Refresh aggregate") { submit(true) }
        button("Back") { finish() }
        setContentView(ScrollView(this).apply { isFillViewport=true; setBackgroundColor(ink); addView(layout) })
    }

    private fun submit(aggregate: Boolean, asGoal: Boolean = false) {
        val origin=parseOrigin(endpoint.text.toString())
        if(origin==null) { messages.text="Enter an HTTPS origin, such as https://sports.example.org."; return }
        val token=credential.text.toString().trim()
        val loopback=origin.scheme=="http" && origin.host=="127.0.0.1"
        if(!loopback && token.isEmpty()) { messages.text="Enter a short-lived staff token from the institution."; return }
        val ath=account.text.toString().trim()
        val threshold=target.text.toString().trim().toIntOrNull()
        if(asGoal && (threshold==null || threshold !in 1..intent.getIntExtra("denominator",0))) {
            messages.text="Enter a coach-approved goal threshold between 1 and the attempt count."
            return
        }
        if(loopback && !aggregate && !intent.getBooleanExtra("fictional",false)) {
            messages.text="Loopback publishing is reserved for fictional sessions."
            return
        }
        if(!aggregate && !ath.matches(IDENTIFIER)) { messages.text="Enter the authorized athlete ID."; return }
        publish.isEnabled=false
        goal.isEnabled=false
        report.isEnabled=false
        messages.text=if(aggregate) "Refreshing authorized aggregate…" else "Saving the approved summary to the outbox…"
        val action=Intent(intent)
        worker.execute {
            val message=runCatching {
                preferences.edit().putString("origin",origin.toString()).commit()
                if(aggregate) {
                    val snapshot=request(origin,"/v1/aggregate",token,loopback,true,null)
                    val groups=snapshot.optJSONArray("groups") ?: JSONArray()
                    if(groups.length()==0) "No reportable goal group returned. The aggregate includes only authorized cohorts."
                    else "Updated ${snapshot.optString("as_of").take(16).replace('T',' ')} UTC\n" +
                        (0 until groups.length()).joinToString("\n") { i ->
                        val row=groups.getJSONObject(i)
                        "${row.optString("sport")} · ${row.optString("met","—")} / ${row.optString("assessed","—")}"
                    }
                } else {
                    publish(action,origin,token,loopback,ath,threshold.takeIf { asGoal })
                }
            }.getOrElse { error ->
                if(error is ApiFailure) error.message.orEmpty()
                else "Connection unavailable. An approved pending summary can be retried here."
            }
            runOnUiThread {
                if(!isDestroyed) {
                    messages.text=message
                    publish.isEnabled=action.getStringExtra("sport_id")!=null
                    goal.isEnabled=publish.isEnabled
                    report.isEnabled=true
                }
            }
        }
    }

    private fun publish(action: Intent, origin: URI, token: String, loopback: Boolean, athlete: String,
                        threshold: Int?): String {
        val session=requireNotNull(action.getStringExtra("session_id"))
        val sport=requireNotNull(action.getStringExtra("sport_id"))
        val revision=action.getLongExtra("revision",0L)
        val hits=action.getIntExtra("numerator",-1)
        val attempts=action.getIntExtra("denominator",0)
        require(sport.matches(IDENTIFIER) && hits in 0..attempts && attempts>0)
        val kind=if(threshold==null) "record" else "goal"
        val whenTaken=Instant.ofEpochMilli(action.getLongExtra("session_time_ms",System.currentTimeMillis()))
        val period=YearMonth.from(whenTaken.atOffset(ZoneOffset.UTC)).toString()
        val definition=if(threshold==null) "" else "$period/$threshold/$attempts"
        val record="mobile-${hash("$session/$athlete/$kind/$definition").take(36)}"
        val identity=if(loopback) "sandbox" else accountScope(token)
        val scope=hash("$origin/$identity/$record")
        val pendingKey="$scope-pending"
        val receiptKey="$scope-review"
        val latest=preferences.getLong(receiptKey,-1)
        val pending=preferences.getString(pendingKey,null)?.let(::JSONObject)
        if(pending==null && latest>=revision) return "This reviewed summary has already been published."
        val base=preferences.getInt("$scope-remote",0)
        val payload=JSONObject().put("athlete_id",athlete).put("sport",sport).put("reviewed",true)
            .put("metric","coach-reviewed-ratio").put("protocol","native-field-v1").put("hits",hits).put("attempts",attempts)
            .put("demo",action.getBooleanExtra("fictional",false)).put("occurred_at",whenTaken.toString())
        if(threshold!=null) payload.put("period",period).put("met",hits>=threshold)
            .put("protocol","native-field-v1-$threshold-of-$attempts")
        val mutation=pending?.getJSONObject("mutation") ?: JSONObject().put("mutation_id",UUID.randomUUID().toString())
            .put("kind",kind).put("record_id",record).put("base_revision",base).put("payload",payload)
        val version=pending?.getLong("local_revision") ?: revision
        val queue=JSONObject().put("mutation",mutation).put("local_revision",version)
        check(preferences.edit().putString(pendingKey,queue.toString()).commit())
        val batch=JSONObject().put("mutations",JSONArray().put(mutation))
        val outcome=request(origin,"/v1/sync",token,loopback,false,batch).getJSONArray("results").getJSONObject(0)
        return when(outcome.getString("status")) {
            "applied","duplicate" -> {
                check(preferences.edit().remove(pendingKey).putLong(receiptKey,version)
                    .putInt("$scope-remote",outcome.getInt("revision")).commit())
                if(version==revision) "Approved summary published · revision ${outcome.getInt("revision")}."
                else "Earlier queued summary delivered. Approve again to publish the newer revision."
            }
            "conflict" -> "A newer server revision exists. This proposal is still saved locally. Review the conflict with your institution."
            else -> "The server did not accept the proposal. The local copy remains queued."
        }
    }

    private fun request(origin: URI, route: String, token: String, loopback: Boolean,
                        aggregate: Boolean, body: JSONObject?): JSONObject {
        val connection=origin.resolve(route).toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects=false
            connection.connectTimeout=6_000
            connection.readTimeout=6_000
            connection.setRequestProperty("Accept","application/json")
            if(loopback) {
                connection.setRequestProperty("X-Demo-Role",if(aggregate) "officer" else "coach")
                connection.setRequestProperty("X-Demo-Org","prakhar-phone")
            } else connection.setRequestProperty("Authorization","Bearer $token")
            if(body!=null) {
                val bytes=body.toString().toByteArray(Charsets.UTF_8)
                connection.requestMethod="POST"
                connection.doOutput=true
                connection.setRequestProperty("Content-Type","application/json")
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status=connection.responseCode
            if(status !in 200..299) throw ApiFailure(when(status) {
                401,403 -> "Staff authorization failed. Check your current staff token and assignment."
                409 -> "Revision conflict. The pending summary remains saved."
                else -> "Server returned HTTP $status. The draft remains on this device."
            })
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private class ApiFailure(message: String) : RuntimeException(message)
    override fun onDestroy() { worker.shutdown(); super.onDestroy() }

    companion object {
        private val IDENTIFIER=Regex("[a-zA-Z0-9][a-zA-Z0-9_.:-]{0,95}")
        internal fun parseOrigin(text: String): URI? = runCatching {
            val uri=URI(text.trim())
            require(uri.host!=null && uri.userInfo==null && uri.query==null && uri.fragment==null &&
                uri.rawPath in setOf("","/"))
            require(uri.scheme=="https" || (org.prakhar.field.BuildConfig.DEBUG && uri.scheme=="http" && uri.host=="127.0.0.1"))
            URI(uri.scheme,null,uri.host,uri.port,null,null,null)
        }.getOrNull()
        private fun accountScope(token: String): String {
            // This local key only prevents accidental retries under a different operator.
            // The API verifies the signature, audience, assignment and expiry.
            val raw=token.split('.').getOrNull(1) ?: return hash(token)
            return runCatching {
                val claims = JSONObject(String(Base64.decode(raw,Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8))
                listOf("iss","org_id","sub","prakhar_role").joinToString("/") { claims.getString(it) }
            }.getOrElse { hash(token) }
        }
        private fun hash(value: String) = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
