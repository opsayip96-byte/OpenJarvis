package com.openjarvis.android

import android.app.Activity
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import android.os.BatteryManager
import android.os.Bundle
import android.app.DownloadManager
import android.app.ProgressDialog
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
import java.util.concurrent.Future
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicReference
import java.net.HttpURLConnection
import androidx.documentfile.provider.DocumentFile
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import com.openjarvis.android.intelligence.AgentSpecialty
import com.openjarvis.android.intelligence.FunctionalTool
import com.openjarvis.android.intelligence.InferenceRuntime
import com.openjarvis.android.intelligence.JarvisIntelligence
import com.openjarvis.android.intelligence.JarvisToolRegistry
import com.openjarvis.android.intelligence.LlamaCppRuntime
import com.openjarvis.android.intelligence.ModelCatalog
import com.openjarvis.android.intelligence.ModelVault
import com.openjarvis.android.intelligence.ModelResourcePolicy
import com.openjarvis.android.intelligence.StoreConversationMemory
import com.openjarvis.android.intelligence.ToolResult
import com.openjarvis.android.intelligence.ToolRisk
import com.openjarvis.android.intelligence.ToolParameter
import com.openjarvis.android.intelligence.ToolValueType

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private companion object { const val MAX_CODING_SOURCE_BYTES = 12_000 }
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
    private lateinit var modelVault: ModelVault
    private lateinit var localRuntime: InferenceRuntime
    private lateinit var intelligence: JarvisIntelligence
    private lateinit var modelStatus: TextView
    private lateinit var attachmentBar: LinearLayout
    private lateinit var attachmentThumbnail: ImageView
    private lateinit var attachmentDescription: TextView
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val worker = Executors.newSingleThreadExecutor()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("jarvis_settings", MODE_PRIVATE) }
    private var ttsReady = false
    private var pendingImage: ImageAttachment? = null
    private var pendingThumbnail: Bitmap? = null
    private var pendingFileText = ""
    private var pendingAttachmentName = ""
    private var projectTreeUri: android.net.Uri? = null
    private var generation: Future<*>? = null
    private val activeConnection = AtomicReference<HttpURLConnection?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        store = LocalStore(this)
        secrets = SecretStore(this)
        modelVault = ModelVault(this)
        localRuntime = LlamaCppRuntime(this)
        projectTreeUri = prefs.getString("project_tree_uri", null)?.let(android.net.Uri::parse)
        val registry = JarvisToolRegistry(::requestToolApproval).apply {
            register(FunctionalTool("current_time", "Read the current local date and time", ToolRisk.READ_ONLY) {
                ToolResult("ok", SimpleDateFormat("EEEE, dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()))
            })
            register(FunctionalTool("battery_status", "Read current battery level and charging status", ToolRisk.READ_ONLY) {
                ToolResult("ok", batteryInfo())
            })
            register(FunctionalTool("search_notes", "Search notes saved in the local JARVIS vault", ToolRisk.READ_ONLY,
                listOf(ToolParameter("query", ToolValueType.STRING, maxLength = 200))) { args ->
                val needle = args.optString("query").trim()
                val matches = store.listNotes().filter { it.body.contains(needle, ignoreCase = true) }.take(10)
                ToolResult("ok", if (matches.isEmpty()) "No matching saved notes." else matches.joinToString("\n") { "#${it.id}: ${it.body}" })
            })
            register(FunctionalTool("save_note", "Save a note after user approval", ToolRisk.LOCAL_WRITE,
                listOf(ToolParameter("text", ToolValueType.STRING, maxLength = 2_000))) { args ->
                val text = args.optString("text").trim()
                if (text.isBlank() || text.length > 4_000) ToolResult("failed", "Note must contain 1–4000 characters.")
                else ToolResult("ok", "Saved note #${store.addNote(text)}.")
            })
        }
        intelligence = JarvisIntelligence(localRuntime, registry, StoreConversationMemory(store))
        tts = TextToSpeech(this, this)
        buildUi()
        modelVault.activeModel()?.let { loadLocalModel(it, showToast = false) }
        renderConversation(store.activeConversationId())
    }

    override fun onInit(result: Int) {
        ttsReady = result == TextToSpeech.SUCCESS
        if (ttsReady) {
            tts.language = Locale.getDefault()
            tts.setSpeechRate(prefs.getFloat("speech_rate", 1f))
            prefs.getString("voice", "")?.takeIf { it.isNotBlank() }?.let { selected ->
                tts.voices?.firstOrNull { it.name == selected }?.let { tts.voice = it }
            }
        }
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
        top.addView(button("HISTORY") { showConversationHistory() })
        top.addView(button("NEW") { newConversation() })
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
        root.addView(ReactorView(this).apply {
            contentDescription = "Animated JARVIS local intelligence reactor"
        }, LinearLayout.LayoutParams(-1, dp(125)))

        val tools = LinearLayout(this).apply { gravity = Gravity.CENTER }
        listOf(
            "MODEL" to { modelManagerDialog() },
            "NOTES" to { showNotes() },
            "TASKS" to { showTasks() },
            "BATTERY" to { addMessage("JARVIS", batteryInfo()); Unit },
            "VOICE" to { startVoice() }
        ).forEach { (label, action) ->
            tools.addView(button(label, action), LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                marginStart = dp(3); marginEnd = dp(3)
            })
        }
        root.addView(tools)
        val hub = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) }
        listOf(
            "CODE" to { codingWorkspaceDialog() },
            "INTELLIGENCE" to { intelligenceStatusDialog() },
            "AGENTS" to { agentActivityDialog() },
            "MEMORY" to { memoryManagementDialog() },
        ).forEach { (label, action) -> hub.addView(button(label, action), LinearLayout.LayoutParams(0, dp(38), 1f)) }
        root.addView(hub)
        modelStatus = TextView(this).apply {
            text = modelStateText()
            textSize = 10f
            setTextColor(muted)
            setPadding(dp(2), dp(5), dp(2), 0)
        }
        root.addView(modelStatus)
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
        composer.addView(button("＋") { attachmentMenu() })
        composer.addView(button("■") { stopGeneration() })
        composer.addView(button("SEND") { sendMessage() })
        root.addView(composer, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        attachmentThumbnail = ImageView(this).apply {
            contentDescription = "Selected attachment preview"
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        attachmentDescription = TextView(this).apply { setTextColor(white); textSize = 12f; maxLines = 2 }
        attachmentBar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
            setBackgroundColor(panel)
            addView(attachmentThumbnail, LinearLayout.LayoutParams(dp(64), dp(64)))
            addView(attachmentDescription, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(9) })
            addView(button("REMOVE") { clearPendingAttachment() })
            visibility = View.GONE
        }
        root.addView(attachmentBar, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        root.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            addView(button("IMAGE") { pickAttachment(true) })
            addView(button("FILE") { pickAttachment(false) })
            addView(button("CAMERA") { takePhoto() })
        })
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

    private fun addMessage(who: String, bodyText: String): TextView {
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
        val messageBody = TextView(this).apply {
            text = bodyText
            textSize = 14f
            setTextColor(white)
            setPadding(0, dp(4), 0, 0)
            setTextIsSelectable(true)
        }
        card.addView(messageBody)
        transcript.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        return messageBody
    }

    private fun renderConversation(id: Long) {
        if (!::transcript.isInitialized) return
        transcript.removeAllViews()
        val history = store.recentChat(100, id)
        if (history.isEmpty()) {
            addMessage("JARVIS", "All local systems are ready. Type help to see local commands. Load an on-device GGUF model for offline reasoning; optional remote AI remains off unless you explicitly configure it.")
        } else history.forEach { addMessage(if (it.role == "user") "YOU" else "JARVIS", it.body) }
    }

    private fun newConversation() {
        store.createConversation()
        renderConversation(store.activeConversationId())
        status.text = "NEW LOCAL CONVERSATION"
    }

    private fun showConversationHistory() {
        val items = store.conversations()
        val labels = items.map { summary ->
            "${summary.title}\n${SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(summary.updated))}"
        }.toTypedArray()
        AlertDialog.Builder(this).setTitle("CONVERSATION HISTORY")
            .setItems(labels) { _, index ->
                val selected = items[index]
                if (store.selectConversation(selected.id)) renderConversation(selected.id)
            }
            .setPositiveButton("EXPORT CURRENT") { _, _ -> exportCurrentConversation() }
            .setNeutralButton("NEW CONVERSATION") { _, _ -> newConversation() }
            .setNegativeButton("DELETE") { _, _ -> chooseConversationToDelete() }
            .show()
    }

    private fun exportCurrentConversation() {
        val id = store.activeConversationId()
        val turns = store.recentChat(100, id)
        if (turns.isEmpty()) {
            Toast.makeText(this, "This conversation has no saved messages to export.", Toast.LENGTH_SHORT).show()
            return
        }
        val transcript = turns.joinToString("\n\n") { line ->
            "${if (line.role == "user") "YOU" else "JARVIS"}:\n${line.body}"
        }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "JARVIS conversation export")
            putExtra(Intent.EXTRA_TEXT, "JARVIS local conversation (latest ${turns.size} messages)\n\n$transcript")
        }, "Export JARVIS conversation"))
    }

    private fun chooseConversationToDelete() {
        val items = store.conversations()
        if (items.isEmpty()) return
        AlertDialog.Builder(this).setTitle("SELECT CONVERSATION TO DELETE")
            .setItems(items.map { it.title }.toTypedArray()) { _, index ->
                val selected = items[index]
                AlertDialog.Builder(this).setTitle("DELETE CONVERSATION?")
                    .setMessage("Permanently delete ‘${selected.title}’ and its saved turns from this device?")
                    .setNegativeButton("CANCEL", null).setPositiveButton("DELETE") { _, _ ->
                        store.deleteConversation(selected.id)
                        renderConversation(store.activeConversationId())
                        Toast.makeText(this, "Conversation deleted from this device.", Toast.LENGTH_SHORT).show()
                    }.show()
            }.setNegativeButton("CANCEL", null).show()
    }

    private fun sendMessage() {
        val prompt = input.text.toString().trim()
        if (prompt.isEmpty() && pendingImage == null && pendingFileText.isBlank()) return
        if (generation?.isDone == false) {
            Toast.makeText(this, "A response is already running. Stop it first.", Toast.LENGTH_SHORT).show()
            return
        }
        val image = pendingImage
        val fileText = pendingFileText
        val attachmentName = pendingAttachmentName
        val effectivePrompt = buildString {
            append(prompt.ifBlank { "Please analyze the attached file." })
            if (fileText.isNotBlank()) append("\n\nAttached file ($attachmentName):\n").append(fileText)
            if (image != null) append("\n\nAttached image: ").append(attachmentName)
        }
        pendingImage = null; pendingFileText = ""; pendingAttachmentName = ""
        pendingThumbnail = null
        refreshAttachmentPreview()
        input.setText("")
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(input.windowToken, 0)
        addMessage("YOU", effectivePrompt)
        val responseView = addMessage("JARVIS", "")
        store.saveChat("user", effectivePrompt)
        val runId = store.createAgentRun(effectivePrompt, AgentSpecialty.route(prompt).displayName)
        status.text = "PROCESSING REQUEST..."
        generation = worker.submit {
            var runState = "completed"
            val localResponse = try { if (image == null && fileText.isBlank()) localCommand(prompt) else null }
            catch (e: Exception) { runState = "failed"; "I hit a problem: ${e.message ?: "unknown error"}" }
            val response = localResponse ?: try {
                if (image != null) {
                    if (prefs.getBoolean("allow_remote_fallback", false) && isAiConfigured()) askAi(effectivePrompt, image)
                    else "The installed GGUF runtime is text-only for this app. No image was analyzed. Configure and explicitly enable a vision-capable remote endpoint, or ask a text-only question."
                } else if (localRuntime.isReady) runBlocking {
                    localRuntime.setSystemInstruction(intelligence.systemInstruction)
                    intelligence.respond(effectivePrompt, { token ->
                        main.post { if (!isFinishing && !isDestroyed) responseView.append(token) }
                    }, { Thread.currentThread().isInterrupted }).answer
                } else if (prefs.getBoolean("allow_remote_fallback", false) && isAiConfigured()) {
                    askAi(effectivePrompt)
                } else "No local GGUF model is loaded. Open MODEL to set up offline JARVIS, or explicitly enable the optional remote runtime in SETUP."
            } catch (e: Exception) { runState = if (Thread.currentThread().isInterrupted) "cancelled" else "failed"; "I hit a problem: ${e.message ?: "unknown error"}" }
            if (Thread.currentThread().isInterrupted) {
                store.updateAgentRun(runId, "cancelled", "Request interrupted by the user.")
                return@submit
            }
            store.updateAgentRun(runId, runState, response)
            main.post {
                if (isFinishing || isDestroyed) return@post
                responseView.text = response
                store.saveChat("assistant", response)
                status.text = modelStateText()
                if (prefs.getBoolean("speak", true) && ttsReady) tts.speak(response.take(2500), TextToSpeech.QUEUE_FLUSH, null, "jarvis-reply")
            }
        }
    }

    private fun attachmentMenu() {
        AlertDialog.Builder(this).setTitle("ATTACH TO JARVIS")
            .setItems(arrayOf("Choose image", "Choose file", "Take photo")) { _, which ->
                when (which) { 0 -> pickAttachment(true); 1 -> pickAttachment(false); else -> takePhoto() }
            }.show()
    }

    private fun pickAttachment(imagesOnly: Boolean) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = if (imagesOnly) "image/*" else "*/*"
            if (!imagesOnly) putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "text/*", "application/pdf", "application/json", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "audio/*", "video/*"
            ))
        }
        try { startActivityForResult(intent, if (imagesOnly) 42 else 43) }
        catch (_: Exception) { Toast.makeText(this, "Android file picker is unavailable.", Toast.LENGTH_LONG).show() }
    }

    private fun takePhoto() {
        try { startActivityForResult(Intent("android.media.action.IMAGE_CAPTURE"), 44) }
        catch (_: Exception) { Toast.makeText(this, "No camera app is available.", Toast.LENGTH_LONG).show() }
    }

    private fun stopGeneration() {
        generation?.cancel(true)
        activeConnection.getAndSet(null)?.disconnect()
        generation = null
        if (::status.isInitialized) status.text = "REQUEST STOPPED"
    }

    private fun modelStateText(): String = when {
        ::localRuntime.isInitialized && localRuntime.isReady -> "LOCAL JARVIS CORE  •  ${localRuntime.activeModelName}"
        ::modelVault.isInitialized && modelVault.activeModel() != null -> "LOCAL MODEL SELECTED  •  loading or unavailable"
        isAiConfigured() -> "LOCAL MODEL NOT INSTALLED  •  OPTIONAL REMOTE LINK CONFIGURED"
        else -> "LOCAL TOOLS READY  •  ADD A GGUF MODEL FOR OFFLINE AI"
    }

    private fun requestToolApproval(name: String, arguments: org.json.JSONObject): Boolean {
        if (name != "save_note" || isFinishing || isDestroyed) return false
        val note = arguments.optString("text").trim().take(2_000)
        if (note.isBlank()) return false
        val latch = CountDownLatch(1)
        var approved = false
        main.post {
            if (isFinishing || isDestroyed) { latch.countDown(); return@post }
            AlertDialog.Builder(this).setTitle("JARVIS REQUESTS APPROVAL")
                .setMessage("Save this note to on-device memory?\n\n$note")
                .setNegativeButton("DENY") { _, _ -> latch.countDown() }
                .setPositiveButton("SAVE NOTE") { _, _ -> approved = true; latch.countDown() }
                .setOnCancelListener { latch.countDown() }.show()
        }
        return try { latch.await(60, TimeUnit.SECONDS) && approved }
        catch (_: InterruptedException) { Thread.currentThread().interrupt(); false }
    }

    private fun intelligenceStatusDialog() {
        val battery = getSystemService(BATTERY_SERVICE) as BatteryManager
        val memory = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
        val memoryInfo = android.app.ActivityManager.MemoryInfo().also(memory::getMemoryInfo)
        val availableRam = memoryInfo.availMem
        val text = buildString {
            appendLine("JARVIS INTELLIGENCE CORE")
            appendLine("Runtime: ${if (localRuntime.isReady) "llama.cpp local inference active" else "no local model loaded"}")
            appendLine("Model: ${localRuntime.activeModelName ?: modelVault.activeModel()?.name ?: "none"}")
            appendLine("Execution: ${if (localRuntime.isReady) "on device, offline capable" else if (isAiConfigured()) "optional user configured endpoint" else "local tools only"}")
            appendLine("Specialists: planning, software, debugging, research, files, science")
            appendLine("Registered tools: local clock, battery, note search, approval gated note save")
            appendLine("Available device RAM: ${android.text.format.Formatter.formatShortFileSize(this@MainActivity, availableRam)}")
            appendLine("Battery: ${battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}%")
            appendLine("Context policy: 8 recent messages + up to 3 lexical memory matches; max 3 tool steps")
            appendLine("Confidence: model uncertainty is surfaced in text; calibrated probabilities are not available")
            append("No frontier-model equivalence is claimed. Local model capability depends on your selected weights and device.")
        }
        AlertDialog.Builder(this).setTitle("INTELLIGENCE STATUS").setMessage(text)
            .setPositiveButton("MODEL VAULT") { _, _ -> modelManagerDialog() }
            .setNegativeButton("CLOSE", null).show()
    }

    private fun agentActivityDialog() {
        val runs = store.recentAgentRuns()
        val body = if (runs.isEmpty()) "No assistant runs recorded yet."
        else runs.joinToString("\n\n") { run ->
            "#${run.id}  ${run.specialist}  ·  ${run.state.uppercase()}\n${run.goal.take(240)}" +
                if (run.result.isNotBlank()) "\n\n${run.result.take(500)}" else ""
        }
        AlertDialog.Builder(this).setTitle("JARVIS AGENT ACTIVITY").setMessage(body)
            .setPositiveButton(if (generation?.isDone == false) "STOP CURRENT TASK" else "REFRESH") { _, _ ->
                if (generation?.isDone == false) stopGeneration() else agentActivityDialog()
            }.setNegativeButton("CLOSE", null).show()
    }

    private fun memoryManagementDialog() {
        val memories = store.memories()
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), 0, dp(16), dp(8)) }
        content.addView(TextView(this).apply {
            text = "Only entries you explicitly save are used as long-term memory. Tap an entry to edit or delete it."
            setTextColor(muted); textSize = 12f; setPadding(0, 0, 0, dp(10))
        })
        val dialog = AlertDialog.Builder(this).setTitle("USER-APPROVED MEMORY")
            .setView(ScrollView(this).apply { addView(content) }).setNegativeButton("CLOSE", null).create()
        content.addView(button("ADD APPROVED MEMORY") { dialog.dismiss(); addMemoryDialog() })
        content.addView(button("EXPORT WITH ANDROID SHARE") {
            val dump = store.memories().joinToString("\n\n") { "#${it.id}  ${Date(it.created)}\n${it.body}" }
            if (dump.isBlank()) Toast.makeText(this, "There are no memories to export.", Toast.LENGTH_SHORT).show()
            else startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "JARVIS memories"); putExtra(Intent.EXTRA_TEXT, dump)
            }, "Export JARVIS memory"))
        })
        if (memories.isEmpty()) content.addView(TextView(this).apply { text = "No saved memories."; setTextColor(white); setPadding(0, dp(12), 0, dp(12)) })
        memories.forEach { entry ->
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(TextView(this).apply {
                text = "#${entry.id}  ${entry.body}"
                setTextColor(white); textSize = 12f; maxLines = 3
            }, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(button("EDIT") { dialog.dismiss(); editMemoryDialog(entry.id, entry.body) })
            row.addView(button("DELETE") {
                AlertDialog.Builder(this@MainActivity).setTitle("DELETE MEMORY #${entry.id}?")
                    .setMessage("This removes the entry from this device.")
                    .setNegativeButton("CANCEL", null).setPositiveButton("DELETE") { _, _ -> store.deleteMemory(entry.id); dialog.dismiss(); memoryManagementDialog() }.show()
            })
            content.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }
        content.addView(button("DELETE ALL MEMORIES") {
            AlertDialog.Builder(this@MainActivity).setTitle("DELETE ALL SAVED MEMORIES?")
                .setMessage("This cannot be undone.").setNegativeButton("CANCEL", null)
                .setPositiveButton("DELETE ALL") { _, _ -> store.clearMemories(); dialog.dismiss(); memoryManagementDialog() }.show()
        })
        dialog.show()
    }

    private fun addMemoryDialog() = memoryEditorDialog(null, "")
    private fun editMemoryDialog(id: Long, text: String) = memoryEditorDialog(id, text)

    private fun memoryEditorDialog(id: Long?, value: String) {
        val field = EditText(this).apply { setText(value); hint = "What should JARVIS remember?"; minLines = 2; maxLines = 5 }
        AlertDialog.Builder(this).setTitle(if (id == null) "ADD MEMORY" else "EDIT MEMORY #$id").setView(field)
            .setNegativeButton("CANCEL", null).setPositiveButton("SAVE") { _, _ ->
                try {
                    if (id == null) store.saveApprovedMemory(field.text.toString()) else store.updateMemory(id, field.text.toString())
                    memoryManagementDialog()
                } catch (e: Exception) { Toast.makeText(this, e.message, Toast.LENGTH_LONG).show() }
            }.show()
    }

    private fun voiceDialog() {
        val spoken = CheckBox(this).apply { text = "Speak JARVIS replies aloud"; setTextColor(white); isChecked = prefs.getBoolean("speak", true) }
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), 0) }
        layout.addView(TextView(this).apply {
            text = "Speech input uses Android's installed recognition service. Output uses an installed system TTS voice. Wake phrase detection is not enabled in this build."
            textSize = 13f; setTextColor(muted); setPadding(0, 0, 0, dp(10))
        })
        layout.addView(spoken)
        AlertDialog.Builder(this).setTitle("VOICE ASSISTANT").setView(layout)
            .setNeutralButton("LISTEN") { _, _ -> startVoice() }
            .setNegativeButton("STOP SPEAKING") { _, _ -> if (::tts.isInitialized) tts.stop() }
            .setPositiveButton("SAVE") { _, _ ->
                prefs.edit().putBoolean("speak", spoken.isChecked).apply()
                if (ttsReady && spoken.isChecked) tts.speak("JARVIS voice output is ready.", TextToSpeech.QUEUE_FLUSH, null, "jarvis-voice-test")
            }.show()
    }

    private fun codingWorkspaceDialog() {
        val root = projectTreeUri?.let { DocumentFile.fromTreeUri(this, it) }
        val files = root?.listFiles()?.filter { file ->
            file.isFile && file.name?.substringAfterLast('.', "")?.lowercase() in
                setOf("kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "json", "md", "txt", "xml", "gradle", "html", "css", "rs", "go", "c", "cpp")
        }?.sortedBy { it.name?.lowercase() } ?: emptyList()
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), 0, dp(18), dp(8)) }
        layout.addView(TextView(this).apply {
            text = if (root == null) "Choose a project folder through Android's Storage Access Framework. JARVIS will only read files you select there and will save new files after explicit review and approval. It will not overwrite files."
            else "PROJECT WORKSPACE  ·  ${root.name}\n${files.size} supported files in the selected folder. Small text files only (12 KB). Source content remains on device unless sent to a configured remote provider."
            setTextColor(white); textSize = 13f; setPadding(0, 0, 0, dp(10))
        })
        val dialog = AlertDialog.Builder(this).setTitle("JARVIS SOFTWARE ENGINEER")
            .setView(ScrollView(this).apply { addView(layout) }).setNegativeButton("CLOSE", null).create()
        layout.addView(button(if (root == null) "SELECT PROJECT FOLDER" else "CHANGE PROJECT FOLDER") { dialog.dismiss(); chooseProjectFolder() })
        if (root != null) {
            layout.addView(button("GENERATE NEW SOURCE FILE") { dialog.dismiss(); generateSourceFile() })
            if (files.isEmpty()) layout.addView(TextView(this).apply { text = "No supported source files in this folder."; setTextColor(muted); setPadding(0, dp(10), 0, 0) })
            files.forEach { file ->
                layout.addView(button("SOURCE ACTIONS  ·  ${file.name}") {
                    AlertDialog.Builder(this).setTitle(file.name)
                        .setItems(arrayOf("Analyze file", "Request an edit")) { _, choice ->
                            dialog.dismiss()
                            if (choice == 0) analyzeProjectFile(file) else editProjectFile(file)
                        }.show()
                })
            }
        }
        dialog.show()
    }

    private fun chooseProjectFolder() {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            )
            startActivityForResult(intent, 46)
        }
        catch (_: Exception) { Toast.makeText(this, "Android folder picker is unavailable.", Toast.LENGTH_LONG).show() }
    }

    private fun analyzeProjectFile(file: DocumentFile) {
        if (file.length() > MAX_CODING_SOURCE_BYTES) {
            Toast.makeText(this, "This local model workspace accepts source files up to 12 KB to protect its context and memory.", Toast.LENGTH_LONG).show(); return
        }
        try {
            val text = contentResolver.openInputStream(file.uri)?.use { it.readBytesLimited(MAX_CODING_SOURCE_BYTES)?.toString(Charsets.UTF_8) }
                ?: throw IllegalStateException("Android could not open this file.")
            pendingFileText = text
            pendingImage = null
            pendingThumbnail = null
            pendingAttachmentName = file.name ?: "source file"
            refreshAttachmentPreview()
            input.setText("Review this source file, explain its structure, and identify concrete issues: ${file.name}")
            Toast.makeText(this, "File loaded. Tap SEND to analyze it.", Toast.LENGTH_LONG).show()
        } catch (e: Exception) { Toast.makeText(this, "Could not read file: ${e.message}", Toast.LENGTH_LONG).show() }
    }

    private fun editProjectFile(file: DocumentFile) {
        if (!localRuntime.isReady) {
            Toast.makeText(this, "Load a local GGUF model first. Open MODEL.", Toast.LENGTH_LONG).show(); return
        }
        if (file.length() > MAX_CODING_SOURCE_BYTES) {
            Toast.makeText(this, "This local model workspace edits source files up to 12 KB.", Toast.LENGTH_LONG).show(); return
        }
        val original = try {
            contentResolver.openInputStream(file.uri)?.use { input ->
                input.readBytesLimited(MAX_CODING_SOURCE_BYTES)?.toString(Charsets.UTF_8)
            } ?: error("Android could not open this file.")
        } catch (e: Exception) {
            Toast.makeText(this, "Could not read source: ${e.message}", Toast.LENGTH_LONG).show(); return
        }
        val request = EditText(this).apply { hint = "Describe the change; unrelated behavior should be preserved"; minLines = 3; maxLines = 6 }
        AlertDialog.Builder(this).setTitle("REQUEST A REVIEWED EDIT")
            .setMessage("JARVIS will generate a complete replacement draft from this selected file. It will show a review and create an on-device backup before applying an approved change. It will not run a build or tests.")
            .setView(request).setNegativeButton("CANCEL", null).setPositiveButton("GENERATE DRAFT") { _, _ ->
                val description = request.text.toString().trim()
                if (description.isBlank()) Toast.makeText(this, "Describe the requested change.", Toast.LENGTH_SHORT).show()
                else runSourceGeneration(file.name ?: "source.txt", description, file, original)
            }.show()
    }

    private fun generateSourceFile() {
        if (!localRuntime.isReady) {
            Toast.makeText(this, "Load a local GGUF model first. Open MODEL.", Toast.LENGTH_LONG).show(); return
        }
        val fields = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), 0, dp(18), 0) }
        val filename = EditText(this).apply { hint = "New filename, e.g. Greeting.kt"; setSingleLine(true) }
        val request = EditText(this).apply { hint = "Describe the source file to create"; minLines = 3; maxLines = 6 }
        fields.addView(filename); fields.addView(request)
        AlertDialog.Builder(this).setTitle("GENERATE NEW FILE").setMessage("The local model will draft a new source file. JARVIS will show the complete output and ask before writing it. Existing files are never overwritten.")
            .setView(fields).setNegativeButton("CANCEL", null).setPositiveButton("GENERATE") { _, _ ->
                val name = filename.text.toString().trim()
                val description = request.text.toString().trim()
                if (!isSafeSourceFilename(name) || description.isBlank()) {
                    Toast.makeText(this, "Enter a safe filename and a description.", Toast.LENGTH_LONG).show()
                } else runSourceGeneration(name, description)
            }.show()
    }

    private fun isSafeSourceFilename(name: String): Boolean =
        name.matches(Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,99}\\.(kt|kts|java|py|js|ts|json|md|txt|xml|gradle|html|css|rs|go|c|cpp)", RegexOption.IGNORE_CASE))

    private fun runSourceGeneration(filename: String, description: String, target: DocumentFile? = null, original: String? = null) {
        val runId = store.createAgentRun("${if (target == null) "Generate" else "Edit"} $filename: $description", AgentSpecialty.SOFTWARE_ENGINEER.displayName)
        val progress = ProgressDialog.show(this, "JARVIS SOFTWARE ENGINEER", "Generating source with the selected on-device model…", true, false)
        uiScope.launch {
            try {
                val source = withContext(Dispatchers.IO) {
                    runBlocking {
                        localRuntime.setSystemInstruction("You are JARVIS Software Engineer. Return only complete source file contents, with no Markdown fences or preamble. Preserve unrelated behavior. Never claim the output has been compiled, tested or verified.")
                        val output = StringBuilder()
                        val prompt = if (target == null) "Create a new $filename. Requirements: $description"
                        else "Edit this existing $filename. Apply only this requested change: $description\nReturn the complete updated file.\n\n--- CURRENT FILE ---\n$original\n--- END CURRENT FILE ---"
                        localRuntime.generate(prompt, 1024).collect { output.append(it) }
                        output.toString()
                    }.trim().let { raw ->
                        Regex("(?s)^```[A-Za-z0-9_-]*\\s*(.*?)\\s*```$").matchEntire(raw)?.groupValues?.get(1) ?: raw
                    }.trim()
                }
                check(source.isNotBlank()) { "The model returned no source." }
                store.updateAgentRun(runId, "completed", "Draft generated (${source.length} characters). Not compiled or tested.")
                progress.dismiss()
                reviewGeneratedSource(filename, source, target, original)
            } catch (e: Exception) {
                store.updateAgentRun(runId, "failed", e.message ?: "Generation failed")
                progress.dismiss()
                Toast.makeText(this@MainActivity, "Source generation failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun reviewGeneratedSource(filename: String, source: String, target: DocumentFile? = null, original: String? = null) {
        val rootUri = projectTreeUri ?: run { Toast.makeText(this, "Select a project folder first.", Toast.LENGTH_LONG).show(); return }
        val editor = EditText(this).apply {
            setText(source); setTextColor(white); setTypeface(Typeface.MONOSPACE); textSize = 11f
            minLines = 12; maxLines = 24; gravity = Gravity.TOP
        }
        val scroller = ScrollView(this).apply { addView(editor) }
        AlertDialog.Builder(this).setTitle("REVIEW BEFORE APPLYING  ·  $filename")
            .setMessage(if (target == null) "Generated locally. This draft has not been compiled, tested, or independently verified."
                else "Review the full replacement carefully. JARVIS will check the original has not changed and create a sibling backup before applying. No build or test is run.")
            .setView(scroller).setNegativeButton("DISCARD", null)
            .setPositiveButton(if (target == null) "APPROVE NEW FILE" else "APPROVE EDIT") { _, _ ->
                val approvedText = editor.text.toString()
                AlertDialog.Builder(this).setTitle(if (target == null) "SAVE NEW FILE?" else "APPLY REVIEWED EDIT?")
                    .setMessage(if (target == null) "Create $filename in the selected project folder? Existing files will not be replaced."
                        else "Replace the selected file after saving a timestamped backup in the same folder?")
                    .setNegativeButton("CANCEL", null).setPositiveButton(if (target == null) "CREATE" else "BACK UP AND REPLACE") { _, _ ->
                        try {
                            if (target == null) {
                                val root = DocumentFile.fromTreeUri(this, rootUri) ?: error("Selected folder is no longer accessible.")
                                check(root.findFile(filename) == null) { "A file with that name already exists; no file was changed." }
                                val created = root.createFile("text/plain", filename) ?: error("Android could not create the file.")
                                contentResolver.openOutputStream(created.uri, "w")?.use { it.write(approvedText.toByteArray(Charsets.UTF_8)) }
                                    ?: error("Android could not write the new file.")
                                Toast.makeText(this, "Created $filename. No build or test was run.", Toast.LENGTH_LONG).show()
                            } else {
                                applyReviewedEdit(target, original ?: error("Original file snapshot is missing."), approvedText)
                            }
                        } catch (e: Exception) { Toast.makeText(this, "File not saved: ${e.message}", Toast.LENGTH_LONG).show() }
                    }.show()
            }.show()
    }

    private fun applyReviewedEdit(target: DocumentFile, original: String, replacement: String) {
        val current = contentResolver.openInputStream(target.uri)?.use { it.readBytesLimited(MAX_CODING_SOURCE_BYTES) }
            ?: error("Android could not re-read the selected file.")
        val originalBytes = original.toByteArray(Charsets.UTF_8)
        check(current.contentEquals(originalBytes)) { "The file changed since review began. No edit was applied; reopen it and review a fresh draft." }
        val parent = target.parentFile ?: error("The document provider did not expose the parent folder.")
        val name = target.name ?: error("The selected file has no name.")
        val backupName = "$name.jarvis-backup-${System.currentTimeMillis()}"
        check(parent.findFile(backupName) == null) { "Backup name already exists; no edit was applied." }
        val backup = parent.createFile("text/plain", backupName) ?: error("Could not create a backup; original file was not changed.")
        try {
            contentResolver.openOutputStream(backup.uri, "w")?.use { it.write(originalBytes) }
                ?: error("Could not write the backup; original file was not changed.")
        } catch (e: Exception) {
            backup.delete()
            throw e
        }
        try {
            contentResolver.openOutputStream(target.uri, "wt")?.use { it.write(replacement.toByteArray(Charsets.UTF_8)) }
                ?: error("Android could not update the selected file.")
        } catch (e: Exception) {
            runCatching {
                contentResolver.openOutputStream(target.uri, "wt")?.use { it.write(originalBytes) }
            }
            throw IllegalStateException("Edit failed. A backup is available as $backupName. ${e.message ?: "The provider may have restored the original."}", e)
        }
        Toast.makeText(this, "Updated $name. Backup: $backupName. Build/tests were not run.", Toast.LENGTH_LONG).show()
    }

    private fun modelManagerDialog() {
        val models = modelVault.availableModels()
        val title = TextView(this).apply {
            text = "LOCAL INFERENCE  ·  GGUF / llama.cpp\n\n${modelStateText()}\n\n${ModelCatalog.starter.title}\n${ModelCatalog.starter.repository}\n${ModelCatalog.starter.format}\n${ModelCatalog.starter.license}\n\n${ModelCatalog.starter.notes}\n\nModels stay on this device. Download starts only after you choose it."
            setTextColor(white); textSize = 13f; setPadding(dp(20), dp(4), dp(20), dp(8))
        }
        val items = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        items.addView(title)
        val dialog = AlertDialog.Builder(this).setTitle("JARVIS MODEL VAULT")
            .setView(ScrollView(this).apply { addView(items) }).setNegativeButton("CLOSE", null).create()
        items.addView(button("DOWNLOAD STARTER  ·  ~1.12 GB") { dialog.dismiss(); confirmStarterDownload() })
        items.addView(button("IMPORT GGUF FROM DEVICE") { dialog.dismiss(); pickModelFile() })
        if (models.isNotEmpty()) {
            items.addView(TextView(this).apply { text = "INSTALLED MODELS"; setTextColor(cyan); setPadding(dp(20), dp(8), 0, dp(4)) })
            models.forEach { file ->
                val active = modelVault.activeModel()?.canonicalPath == file.canonicalPath
                val card = button((if (active) "✓  " else "▶  ") + file.name) { loadLocalModel(file) }
                card.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                items.addView(card, LinearLayout.LayoutParams(-1, dp(44)).apply { marginStart = dp(16); marginEnd = dp(16); bottomMargin = dp(5) })
                card.contentDescription = "Load model ${file.name}"
            }
        }
        if (modelVault.activeModel() != null) items.addView(button("UNLOAD MODEL  ·  KEEP FILE") { dialog.dismiss(); unloadLocalModel() })
        dialog.show()
    }

    private fun loadLocalModel(file: java.io.File, showToast: Boolean = true) {
        val activityManager = getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager
        val memory = android.app.ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo)
        val powerManager = getSystemService(POWER_SERVICE) as android.os.PowerManager
        val resourceIssue = ModelResourcePolicy.loadIssue(file.length(), memory.availMem, memory.lowMemory, powerManager.currentThermalStatus)
        if (resourceIssue != null) {
            status.text = "MODEL LOAD PAUSED  •  DEVICE RESOURCES"
            modelStatus.text = resourceIssue
            Toast.makeText(this, resourceIssue, Toast.LENGTH_LONG).show()
            return
        }
        runCatching { modelVault.select(file) }.onFailure {
            Toast.makeText(this, it.message ?: "Invalid model file.", Toast.LENGTH_LONG).show(); return
        }
        modelStatus.text = "LOADING LOCAL MODEL  •  ${file.name}"
        status.text = "INITIALIZING ON-DEVICE INFERENCE..."
        uiScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    localRuntime.load(file)
                    localRuntime.setSystemInstruction(intelligence.systemInstruction)
                }
                modelStatus.text = modelStateText()
                status.text = "JARVIS LOCAL INTELLIGENCE READY"
                if (showToast) Toast.makeText(this@MainActivity, "Local model ready: ${file.name}", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                modelStatus.text = "MODEL LOAD FAILED  •  ${e.message?.take(100)}"
                status.text = "LOCAL MODEL UNAVAILABLE"
                Toast.makeText(this@MainActivity, "Model load failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun unloadLocalModel() {
        uiScope.launch {
            try {
                withContext(Dispatchers.IO) { localRuntime.unload() }
                modelStatus.text = "LOCAL MODEL UNLOADED  •  FILE KEPT ON DEVICE"
                status.text = "LOCAL TOOLS READY"
            } catch (e: Exception) { Toast.makeText(this@MainActivity, "Could not unload model: ${e.message}", Toast.LENGTH_LONG).show() }
        }
    }

    private fun pickModelFile() {
        try {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "application/octet-stream"
            }, 45)
        } catch (_: Exception) { Toast.makeText(this, "Android file picker is unavailable.", Toast.LENGTH_LONG).show() }
    }

    private fun confirmStarterDownload() {
        val destination = modelVault.directory
        destination.mkdirs()
        val available = android.os.StatFs(destination.absolutePath).availableBytes
        val needed = ModelCatalog.starter.estimatedBytes + 1_000_000_000L
        if (available < needed) {
            Toast.makeText(this, "Need about 2.1 GB of free space for download and runtime files.", Toast.LENGTH_LONG).show()
            return
        }
        AlertDialog.Builder(this).setTitle("DOWNLOAD LOCAL MODEL?")
            .setMessage("${ModelCatalog.starter.title}\n${ModelCatalog.starter.notes}\n\nThis uses about 1.12 GB of network data. Start only on a connection you approve.")
            .setNegativeButton("CANCEL", null).setPositiveButton("DOWNLOAD") { _, _ -> startStarterDownload() }.show()
    }

    private fun startStarterDownload() {
        val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        try {
            val id = modelVault.downloadStarter(manager)
            val progress = ProgressDialog(this).apply {
                setTitle("Downloading JARVIS model")
                setMessage("The Android download service is transferring the model. Progress is reported by the system.")
                setIndeterminate(true); setCancelable(false)
                setButton(ProgressDialog.BUTTON_NEGATIVE, "STOP DOWNLOAD") { _, _ ->
                    modelVault.cancelDownload(manager)
                    downloadPoll?.let(main::removeCallbacks)
                    modelStatus.text = "MODEL DOWNLOAD CANCELLED"
                }
                show()
            }
            fun poll() {
                val state = modelVault.queryDownload(manager, id)
                if (state == null) {
                    progress.dismiss(); modelStatus.text = "MODEL DOWNLOAD UNAVAILABLE"; return
                }
                when (state.status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        downloadPoll = null; progress.dismiss()
                        modelVault.activeModel()?.let(::loadLocalModel)
                            ?: Toast.makeText(this, "Downloaded file failed GGUF validation.", Toast.LENGTH_LONG).show()
                    }
                    DownloadManager.STATUS_FAILED -> {
                        downloadPoll = null; progress.dismiss()
                        Toast.makeText(this, state.error, Toast.LENGTH_LONG).show()
                    }
                    DownloadManager.STATUS_PAUSED -> {
                        progress.setMessage("Download paused by Android. Downloaded ${android.text.format.Formatter.formatShortFileSize(this, state.downloaded)}.")
                        scheduleDownloadPoll(::poll)
                    }
                    else -> {
                        val amount = android.text.format.Formatter.formatShortFileSize(this, state.downloaded)
                        val total = if (state.total > 0) android.text.format.Formatter.formatShortFileSize(this, state.total) else "unknown size"
                        progress.setMessage("Downloaded $amount of $total. Android continues this task in the background.")
                        scheduleDownloadPoll(::poll)
                    }
                }
            }
            poll()
        } catch (e: Exception) { Toast.makeText(this, "Could not start model download: ${e.message}", Toast.LENGTH_LONG).show() }
    }

    private var downloadPoll: Runnable? = null

    private fun scheduleDownloadPoll(poll: () -> Unit) {
        downloadPoll?.let(main::removeCallbacks)
        downloadPoll = Runnable { poll() }
        main.postDelayed(downloadPoll!!, 1_000)
    }

    private fun processAttachment(uri: android.net.Uri) {
        worker.execute {
            try {
                val mime = contentResolver.getType(uri) ?: "application/octet-stream"
                val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else "attachment"
                } ?: "attachment"
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytesLimited(5 * 1024 * 1024) }
                    ?: throw IllegalStateException("Could not read selected file")
                if (bytes.size >= 5 * 1024 * 1024) throw IllegalStateException("File is too large (maximum 5 MB)")
                val extractedText = if (mime.startsWith("image/")) null else extractAttachmentText(name, mime, bytes)
                val thumbnail = if (mime.startsWith("image/"))
                    decodeThumbnail(bytes) ?: throw IllegalArgumentException("Android could not decode this image format.")
                else null
                main.post {
                    pendingAttachmentName = name
                    if (mime.startsWith("image/")) {
                        pendingImage = ImageAttachment(mime, bytes); pendingFileText = ""
                        pendingThumbnail = thumbnail
                    } else {
                        pendingImage = null
                        pendingThumbnail = null
                        pendingFileText = extractedText.orEmpty()
                    }
                    refreshAttachmentPreview()
                    Toast.makeText(this, "Attached $name. Add a question and tap SEND.", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                main.post { Toast.makeText(this, "Attachment failed: ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun extractAttachmentText(name: String, mime: String, bytes: ByteArray): String = when {
        name.endsWith(".docx", true) || mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ->
            AttachmentTextExtractor.extractDocx(bytes).ifBlank { "The selected DOCX contains no extractable text." }
        name.endsWith(".xlsx", true) || mime == "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ->
            AttachmentTextExtractor.extractXlsx(bytes).ifBlank { "The first worksheet contains no extractable cell values." }
        name.endsWith(".pdf", true) || mime == "application/pdf" ->
            PdfTextExtractor.extract(this, bytes).ifBlank { "This PDF has no extractable text. Scanned-page OCR is not available offline." }
        mime.startsWith("text/") || mime.contains("json") || name.endsWith(".md", true) || name.endsWith(".csv", true) ->
            bytes.toString(Charsets.UTF_8).take(120_000)
        else -> "This file type ($mime) is not supported for text extraction. It has not been analyzed."
    }

    private fun clearPendingAttachment() {
        pendingImage = null
        pendingThumbnail = null
        pendingFileText = ""
        pendingAttachmentName = ""
        refreshAttachmentPreview()
    }

    private fun refreshAttachmentPreview() {
        if (!::attachmentBar.isInitialized) return
        val image = pendingImage
        if (image == null && pendingFileText.isBlank()) {
            attachmentThumbnail.setImageBitmap(null)
            attachmentThumbnail.setImageDrawable(null)
            attachmentThumbnail.visibility = View.GONE
            attachmentBar.visibility = View.GONE
            return
        }
        attachmentBar.visibility = View.VISIBLE
        if (image != null) {
            val bitmap = pendingThumbnail
            if (bitmap != null) {
                attachmentThumbnail.setImageBitmap(bitmap)
                attachmentThumbnail.visibility = View.VISIBLE
            } else attachmentThumbnail.visibility = View.GONE
            attachmentDescription.text = "IMAGE  ·  $pendingAttachmentName\nReady to send with your question."
        } else {
            attachmentThumbnail.setImageDrawable(null)
            attachmentThumbnail.visibility = View.GONE
            attachmentDescription.text = "FILE  ·  $pendingAttachmentName\n${pendingFileText.length} characters extracted; ready to send."
        }
    }

    private fun decodeThumbnail(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun java.io.InputStream.readBytesLimited(maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            if (out.size() + count > maxBytes) throw IllegalStateException("File is too large (maximum 5 MB)")
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }

    private fun localCommand(raw: String): String? {
        val s = raw.trim()
        val lower = s.lowercase(Locale.ROOT)
        return when {
            lower == "help" || lower == "commands" ->
                "COMMANDS\n• time / date\n• battery\n• note add <text>\n• notes\n• note delete <id>\n• remember: <text>\n• forget memory <id>\n• task add <text>\n• tasks\n• task done <id>\n• open youtube / chrome / settings / maps / whatsapp / gmail\n• clear chat\nWith a local GGUF model loaded, other requests run through JARVIS Intelligence."
            lower == "time" || lower == "date" -> SimpleDateFormat("EEEE, dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
            lower == "battery" -> batteryInfo()
            lower.startsWith("remember:") -> {
                val memory = s.substringAfter(':').trim()
                if (memory.isBlank()) "Include the text to remember after 'remember:'."
                else try { "Saved user-approved memory #${store.saveApprovedMemory(memory)} on this device." }
                catch (e: Exception) { "Could not save memory: ${e.message}" }
            }
            lower.startsWith("forget memory ") -> {
                val id = s.substringAfter("forget memory ").trim().toLongOrNull()
                if (id != null && store.deleteMemory(id)) "Memory #$id deleted." else "I couldn't find that memory."
            }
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

    private fun askAi(prompt: String, image: ImageAttachment? = null): String {
        val base = prefs.getString("base", "").orEmpty().trim()
        val model = prefs.getString("model", "").orEmpty().trim()
        val key = secrets.read()
        if (base.isBlank() || model.isBlank() || key.isBlank())
            return "My offline core is ready, but AI chat is not connected. Open Settings to add an HTTPS AI endpoint, model ID and your own API key. Local notes, tasks, date, battery and app launching work without an API key."
        return try {
            AiClient(base, model, key).reply(prompt, store.recentChat(12).dropLast(1), image) { connection ->
                activeConnection.set(connection)
                if (Thread.currentThread().isInterrupted) connection.disconnect()
            }
        } finally { activeConnection.set(null) }
    }

    private fun settingsDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(6), dp(18), 0) }
        fun field(hintText: String, value: String, password: Boolean = false): EditText {
            val edit = EditText(this).apply { hint = hintText; setSingleLine(true); setText(value); textSize = 14f }
            if (password) edit.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            box.addView(edit)
            return edit
        }
        val base = field("Optional HTTPS API base URL", prefs.getString("base", "") ?: "")
        val model = field("Optional model ID", prefs.getString("model", "") ?: "")
        val key = field("Your API key, encrypted on this device", secrets.read(), true)
        val speak = CheckBox(this).apply { text = "Speak replies aloud"; isChecked = prefs.getBoolean("speak", true); setTextColor(white) }
        box.addView(speak)
        box.addView(TextView(this).apply { text = "Speech recognition language"; setTextColor(white) })
        val speechLanguages = listOf("Device default", "English (India)", "Malayalam (India)")
        val speechLanguageCodes = listOf("", "en-IN", "ml-IN")
        val speechLanguage = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, speechLanguages)
            setSelection(speechLanguageCodes.indexOf(prefs.getString("speech_language", "")).coerceAtLeast(0))
        }
        box.addView(speechLanguage)
        val remoteFallback = CheckBox(this).apply {
            text = "Allow this remote endpoint when no local model is loaded"
            isChecked = prefs.getBoolean("allow_remote_fallback", false)
            setTextColor(white)
        }
        box.addView(remoteFallback)
        box.addView(TextView(this).apply { text = "Speaking rate"; setTextColor(white) })
        val rate = SeekBar(this).apply { max = 15; progress = (prefs.getFloat("speech_rate", 1f) * 10).toInt().coerceIn(5, 20) - 5 }
        box.addView(rate)
        box.addView(TextView(this).apply { text = "Installed Android voice (manage voices in system settings)"; setTextColor(white) })
        val voiceNames = if (::tts.isInitialized && ttsReady) listOf("System default") + (tts.voices?.map { it.name } ?: emptyList()) else listOf("System default")
        val voicePicker = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, voiceNames)
            val selected = prefs.getString("voice", "")
            setSelection(voiceNames.indexOf(selected).takeIf { it >= 0 } ?: 0)
        }
        box.addView(voicePicker)
        AlertDialog.Builder(this).setTitle("JARVIS CONFIGURATION")
            .setMessage("Remote AI is optional and off by default. Requests sent to your endpoint leave this device; check that provider's privacy and pricing. JARVIS will not enable billing or switch to another model automatically. Never share your API key.")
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
                    val pickedVoice = voiceNames.getOrNull(voicePicker.selectedItemPosition).orEmpty()
                    prefs.edit().putString("base", endpoint).putString("model", model.text.toString().trim())
                        .putBoolean("speak", speak.isChecked).putBoolean("allow_remote_fallback", remoteFallback.isChecked)
                        .putFloat("speech_rate", (rate.progress + 5) / 10f)
                        .putString("speech_language", speechLanguageCodes[speechLanguage.selectedItemPosition])
                        .putString("voice", if (pickedVoice == "System default") "" else pickedVoice).apply()
                    secrets.save(key.text.toString().trim())
                    if (ttsReady) {
                        tts.setSpeechRate((rate.progress + 5) / 10f)
                        tts.voices?.firstOrNull { it.name == pickedVoice }?.let { tts.voice = it }
                    }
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
                prefs.getString("speech_language", "")?.takeIf { it.isNotBlank() }?.let {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, it)
                }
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
        } else if (requestCode in 42..43 && resultCode == Activity.RESULT_OK) {
            data?.data?.let(::processAttachment)
        } else if (requestCode == 46 && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                projectTreeUri = uri
                prefs.edit().putString("project_tree_uri", uri.toString()).apply()
                Toast.makeText(this, "Project folder access saved.", Toast.LENGTH_SHORT).show()
                codingWorkspaceDialog()
            } catch (e: Exception) { Toast.makeText(this, "Folder access was not retained: ${e.message}", Toast.LENGTH_LONG).show() }
        } else if (requestCode == 44 && resultCode == Activity.RESULT_OK) {
            val bitmap = data?.extras?.get("data") as? Bitmap
            if (bitmap != null) {
                worker.execute {
                    val out = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    val encoded = out.toByteArray()
                    val thumbnail = decodeThumbnail(encoded)
                    main.post {
                        pendingImage = ImageAttachment("image/jpeg", encoded)
                        pendingThumbnail = thumbnail
                        pendingFileText = ""; pendingAttachmentName = "Camera photo"
                        refreshAttachmentPreview()
                        Toast.makeText(this, "Photo attached. Add a question and tap SEND.", Toast.LENGTH_LONG).show()
                    }
                }
            } else Toast.makeText(this, "Camera returned no photo.", Toast.LENGTH_SHORT).show()
        } else if (requestCode == 45 && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            val progress = ProgressDialog.show(this, "Importing local model", "Copying and validating GGUF file…", true, false)
            uiScope.launch {
                try {
                    val file = withContext(Dispatchers.IO) { modelVault.importFrom(this@MainActivity, uri) }
                    modelVault.select(file)
                    progress.dismiss()
                    loadLocalModel(file)
                } catch (e: Exception) {
                    progress.dismiss()
                    Toast.makeText(this@MainActivity, "Model import failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onDestroy() {
        downloadPoll?.let(main::removeCallbacks)
        uiScope.cancel()
        if (::localRuntime.isInitialized) localRuntime.close()
        if (::tts.isInitialized) tts.shutdown()
        worker.shutdownNow()
        super.onDestroy()
    }

    private inner class ReactorView(context: Context) : View(context) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var rotation = 0f
        private val rotationAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 8_000L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { rotation = it.animatedValue as Float; invalidate() }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            rotationAnimator.start()
        }

        override fun onDetachedFromWindow() {
            rotationAnimator.cancel()
            super.onDetachedFromWindow()
        }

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
            p.strokeWidth = dp(2).toFloat()
            p.color = 0xFFFFB454.toInt()
            canvas.drawArc(x - r + dp(4), y - r + dp(4), x + r - dp(4), y + r - dp(4), rotation, 46f, false, p)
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
