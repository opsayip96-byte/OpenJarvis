package com.openjarvis.android

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val bg = 0xFF07111F.toInt()
    private val panel = 0xFF0D1B2B.toInt()
    private val cyan = 0xFF49DDF5.toInt()
    private val muted = 0xFF8CA7BA.toInt()
    private val white = 0xFFEAF7FF.toInt()
    private lateinit var store: LocalStore
    private lateinit var secrets: SecretStore
    private lateinit var transcript: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var tts: TextToSpeech
    private val worker = Executors.newSingleThreadExecutor()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("jarvis_settings", MODE_PRIVATE) }
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        store = LocalStore(this)
        secrets = SecretStore(this)
        tts = TextToSpeech(this, this)
        buildUi()
        val history = store.recentChat(30)
        if (history.isEmpty()) addMessage("JARVIS", "All local systems are ready. I can manage notes, tasks, battery information and supported apps. Type help to see commands. Configure an AI provider in Settings for general conversation.")
        else history.forEach { addMessage(if (it.role == "user") "YOU" else "JARVIS", it.body) }
    }

    override fun onInit(result: Int) {
        ttsReady = result == TextToSpeech.SUCCESS
        if (ttsReady) tts.language = Locale.getDefault()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(10))
            setBackgroundColor(bg)
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(TextView(this).apply {
            text = "J.A.R.V.I.S."
            textSize = 24f
            letterSpacing = .15f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(cyan)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(button("SETTINGS") { settingsDialog() })
        root.addView(top)
        status = TextView(this).apply {
            text = "PERSONAL INTELLIGENCE SYSTEM  •  OFFLINE CORE READY"
            textSize = 9f
            letterSpacing = .08f
            setTextColor(muted)
            setPadding(0, dp(6), 0, dp(6))
        }
        root.addView(status)
        root.addView(ReactorView(this), LinearLayout.LayoutParams(-1, dp(125)))

        val tools = LinearLayout(this).apply { gravity = Gravity.CENTER }
        listOf(
            "NOTES" to { showNotes() },
            "TASKS" to { showTasks() },
            "BATTERY" to { addMessage("JARVIS", batteryInfo()) },
            "VOICE" to { startVoice() }
        ).forEach { (label, action) ->
            tools.addView(button(label, action), LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                marginStart = dp(3); marginEnd = dp(3)
            })
        }
        root.addView(tools)
        root.addView(TextView(this).apply {
            text = "INTELLIGENCE CHANNEL"
            textSize = 10f
            letterSpacing = .13f
            setTextColor(cyan)
            setPadding(0, dp(13), 0, dp(8))
        })
        scroll = ScrollView(this)
        transcript = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(transcript)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val composer = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(5), dp(5), dp(5))
            setBackgroundColor(panel)
        }
        input = EditText(this).apply {
            hint = "Ask JARVIS anything..."
            setHintTextColor(muted)
            setTextColor(white)
            textSize = 15f
            maxLines = 3
            background = null
        }
        composer.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        composer.addView(button("SEND") { sendMessage() })
        root.addView(composer, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        root.addView(TextView(this).apply {
            text = "LOCAL MEMORY  •  PRIVATE BY DEFAULT  •  AI OPTIONAL"
            textSize = 9f
            gravity = Gravity.CENTER
            setTextColor(muted)
            setPadding(0, dp(8), 0, 0)
        })
        setContentView(root)
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 10f
        isAllCaps = false
        setTextColor(cyan)
        minHeight = dp(40)
        setPadding(dp(7), 0, dp(7), 0)
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(panel)
            setStroke(dp(1), 0xFF24516A.toInt())
            cornerRadius = dp(10).toFloat()
        }
        setOnClickListener { action() }
    }

    private fun addMessage(who: String, bodyText: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(if (who == "YOU") 0xFF10283B.toInt() else panel)
                setStroke(dp(1), 0xFF18374B.toInt())
                cornerRadius = dp(12).toFloat()
            }
        }
        card.addView(TextView(this).apply {
            text = who
            textSize = 9f
            letterSpacing = .14f
            setTextColor(cyan)
            typeface = Typeface.DEFAULT_BOLD
        })
        card.addView(TextView(this).apply {
            text = bodyText
            textSize = 14f
            setTextColor(white)
            setPadding(0, dp(4), 0, 0)
        })
        transcript.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun sendMessage() {
        val prompt = input.text.toString().trim()
        if (prompt.isEmpty()) return
        input.setText("")
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(input.windowToken, 0)
        addMessage("YOU", prompt)
        store.saveChat("user", prompt)
        status.text = "PROCESSING REQUEST..."
        worker.execute {
            val response = try { localCommand(prompt) ?: askAi(prompt) }
                catch (e: Exception) { "I hit a problem: ${e.message ?: "unknown error"}" }
            main.post {
                addMessage("JARVIS", response)
                store.saveChat("assistant", response)
                status.text = if (isAiConfigured()) "AI LINK AVAILABLE  •  LOCAL MEMORY ACTIVE" else "OFFLINE CORE READY  •  AI NOT CONFIGURED"
                if (prefs.getBoolean("speak", true) && ttsReady) tts.speak(response.take(2500), TextToSpeech.QUEUE_FLUSH, null, "jarvis-reply")
            }
        }
    }

    private fun localCommand(raw: String): String? {
        val s = raw.trim()
        val lower = s.lowercase(Locale.ROOT)

        // Multi-step plans are explicit, bounded, and validated before execution.
        if (lower.startsWith("agent:")) {
            val steps = AgentPlan.parse(s)
            if (steps.isNullOrEmpty()) {
                return "I couldn't validate that mission. Use: agent: note add ... then task add ... (maximum 4 supported local steps)."
            }
            val results = steps.mapIndexed { index, step ->
                val result = localCommand(step)
                    ?: return "Mission stopped safely because step " + (index + 1) + " is not supported."
                (index + 1).toString() + ". " + result
            }
            return results.joinToString("\n")
        }

        return when {
            lower == "help" || lower == "commands" ->
                "COMMANDS\n• time / date\n• battery\n• note add <text>\n• notes\n• note delete <id>\n• task add <text>\n• tasks\n• task done <id>\n• open youtube / chrome / settings / maps / whatsapp / gmail\n• clear chat\n• agent: note add ... then task add ... (up to 4 local steps)\nAnything else goes to your configured AI provider."
            lower == "time" || lower == "date" -> SimpleDateFormat("EEEE, dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
            lower == "battery" -> batteryInfo()
            lower.startsWith("note add ") -> {
                val id = store.addNote(s.substring(9).trim())
                if (id > 0) "Saved note #$id in your private local vault." else "Could not save note."
            }
            lower == "notes" -> showItems(store.listNotes(), "Your vault is empty.")
            lower.startsWith("note delete ") -> {
                val id = s.substringAfter("note delete ").trim().toLongOrNull()
                if (id != null && store.deleteNote(id)) "Note #$id deleted." else "I couldn't find that note."
            }
            lower.startsWith("task add ") -> {
                val id = store.addTask(s.substring(9).trim())
                if (id > 0) "Mission #$id added." else "Could not save task."
            }
            lower == "tasks" -> showItems(store.listTasks(), "No missions yet.")
            lower.startsWith("task done ") -> {
                val id = s.substringAfter("task done ").trim().toLongOrNull()
                if (id != null && store.completeTask(id)) "Mission #$id completed." else "I couldn't find that task."
            }
            lower == "clear chat" -> {
                store.clearChat()
                transcript.removeAllViews()
                "Conversation history cleared from this device."
            }
            lower.startsWith("open ") -> openApp(s.substringAfter("open ").trim())
            else -> null
        }
    }

    private fun showItems(items: List<SavedItem>, empty: String) =
        if (items.isEmpty()) empty else items.joinToString("\n") {
            (if (it.done) "✓" else "•") + " #" + it.id + " " + it.body
        }

    private fun batteryInfo(): String {
        val i = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return "Battery information unavailable."
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) / 10.0
        val charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        return "Battery: ${level * 100 / scale}%\nTemperature: $temp°C\nCharging: ${if (charging) "yes" else "no"}"
    }

    private fun openApp(name: String): String {
        val packages = mapOf(
            "youtube" to "com.google.android.youtube",
            "chrome" to "com.android.chrome",
            "browser" to "com.android.chrome",
            "settings" to "com.android.settings",
            "maps" to "com.google.android.apps.maps",
            "whatsapp" to "com.whatsapp",
            "gmail" to "com.google.android.gm"
        )
        val pkg = packages[name.lowercase(Locale.ROOT)]
            ?: return "Supported apps: YouTube, Chrome, Settings, Maps, WhatsApp and Gmail."
        val intent = packageManager.getLaunchIntentForPackage(pkg)
            ?: return "$name is not installed or Android did not expose its launch action."
        return try { startActivity(intent); "Opening $name." } catch (_: Exception) { "Android could not open $name." }
    }

    private fun isAiConfigured() =
        prefs.getString("base", "").orEmpty().startsWith("https://") &&
        prefs.getString("model", "").orEmpty().isNotBlank() && secrets.read().isNotBlank()

    private fun askAi(prompt: String): String {
        val base = prefs.getString("base", "").orEmpty().trim()
        val model = prefs.getString("model", "").orEmpty().trim()
        val key = secrets.read()
        if (base.isBlank() || model.isBlank() || key.isBlank())
            return "My offline core is ready, but AI chat is not connected. Open Settings to add an HTTPS AI endpoint, model ID and your own API key. Local notes, tasks, date, battery and app launching work without an API key."
        return AiClient(base, model, key).reply(prompt, store.recentChat(12).dropLast(1))
    }

    private fun settingsDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(6), dp(18), 0) }
        fun field(hintText: String, value: String, password: Boolean = false): EditText {
            val edit = EditText(this).apply { hint = hintText; setSingleLine(true); setText(value); textSize = 14f }
            if (password) edit.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            box.addView(edit)
            return edit
        }
        val base = field("HTTPS API base URL", prefs.getString("base", "https://integrate.api.nvidia.com/v1") ?: "")
        val model = field("Model ID", prefs.getString("model", "nvidia/nemotron-3.5-lightning-30b-a3b") ?: "")
        val key = field("Your API key, encrypted on this device", secrets.read(), true)
        val speak = CheckBox(this).apply { text = "Speak replies aloud"; isChecked = prefs.getBoolean("speak", true); setTextColor(white) }
        box.addView(speak)
        AlertDialog.Builder(this).setTitle("JARVIS CONFIGURATION")
            .setMessage("AI is optional. Use a model and endpoint enabled for your account. Never share your API key.")
            .setView(box).setNegativeButton("CANCEL", null)
            .setNeutralButton("DISCONNECT AI") { _, _ ->
                prefs.edit().remove("base").remove("model").apply()
                secrets.save("")
                status.text = "OFFLINE CORE READY  •  AI DISCONNECTED"
            }
            .setPositiveButton("SAVE") { _, _ ->
                val endpoint = base.text.toString().trim()
                if (endpoint.isNotEmpty() && !endpoint.startsWith("https://")) {
                    Toast.makeText(this, "Only HTTPS endpoints are allowed.", Toast.LENGTH_LONG).show()
                } else {
                    prefs.edit().putString("base", endpoint).putString("model", model.text.toString().trim())
                        .putBoolean("speak", speak.isChecked).apply()
                    secrets.save(key.text.toString().trim())
                    status.text = if (isAiConfigured()) "AI SETTINGS SAVED  •  LOCAL MEMORY ACTIVE" else "OFFLINE CORE READY"
                    Toast.makeText(this, "Settings saved on this device.", Toast.LENGTH_SHORT).show()
                }
            }.show()
    }

    private fun showNotes() {
        val rows = store.listNotes()
        val labels = if (rows.isEmpty()) arrayOf("No notes yet. Use: note add ...") else rows.map { "#${it.id}  ${it.body}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("KNOWLEDGE VAULT").setItems(labels) { _, which ->
            if (rows.isNotEmpty()) AlertDialog.Builder(this).setMessage(rows[which].body)
                .setPositiveButton("DELETE") { _, _ -> store.deleteNote(rows[which].id); showNotes() }
                .setNegativeButton("CLOSE", null).show()
        }.setPositiveButton("DONE", null).show()
    }

    private fun showTasks() {
        val rows = store.listTasks()
        val labels = if (rows.isEmpty()) arrayOf("No tasks yet. Use: task add ...")
            else rows.map { "${if (it.done) "✓" else "○"} #${it.id}  ${it.body}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("MISSION CONTROL").setItems(labels) { _, which ->
            if (rows.isNotEmpty() && !rows[which].done) {
                store.completeTask(rows[which].id)
                Toast.makeText(this, "Mission completed.", Toast.LENGTH_SHORT).show()
                showTasks()
            }
        }.setPositiveButton("DONE", null).show()
    }

    private fun startVoice() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to JARVIS")
            }
            startActivityForResult(intent, 41)
        } catch (_: Exception) {
            Toast.makeText(this, "Speech recognition is unavailable on this device.", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Compatibility with Android speech recognition activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 41 && resultCode == Activity.RESULT_OK) {
            val words = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!words.isNullOrBlank()) { input.setText(words); sendMessage() }
        }
    }

    override fun onDestroy() {
        if (::tts.isInitialized) tts.shutdown()
        worker.shutdownNow()
        super.onDestroy()
    }

    private inner class ReactorView(context: Context) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val x = width / 2f
            val y = height / 2f
            val r = dp(43).toFloat()
            for (n in 0..3) {
                p.style = Paint.Style.STROKE
                p.strokeWidth = if (n == 0) dp(2).toFloat() else dp(1).toFloat()
                p.color = if (n == 0) cyan else 0xFF20546D.toInt()
                canvas.drawCircle(x, y, r + dp(n * 8), p)
            }
            p.style = Paint.Style.FILL
            p.color = 0xFF12384E.toInt()
            canvas.drawCircle(x, y, r - dp(7), p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = dp(3).toFloat()
            p.color = cyan
            canvas.drawArc(x - r + dp(11), y - r + dp(11), x + r - dp(11), y + r - dp(11), -90f, 278f, false, p)
            p.style = Paint.Style.FILL
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            p.textSize = dp(24).toFloat()
            p.color = white
            canvas.drawText("J", x, y + dp(8), p)
            p.textSize = dp(9).toFloat()
            p.color = cyan
            canvas.drawText("CORE ONLINE", x, height - dp(5).toFloat(), p)
        }
    }
}