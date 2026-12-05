package com.ansh.alya

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : AppCompatActivity() {

    companion object {
        var pendingSpokenReply: String? = null
    }

    private lateinit var voiceEngine: AlyaVoiceEngine
    private lateinit var avatarView: AlyaAvatarView
    private lateinit var greetingText: TextView
    private lateinit var statusText: TextView
    private lateinit var replyBubbleText: TextView
    private lateinit var moodTitleText: TextView
    private lateinit var moodSubText: TextView
    private lateinit var inputEditText: EditText
    private lateinit var micFab: ImageButton
    private lateinit var chatLogText: TextView
    private lateinit var homeScroll: ScrollView
    private lateinit var chatScroll: ScrollView

    private val proactiveHandler = Handler(Looper.getMainLooper())
    private var lastInteractionTime = System.currentTimeMillis()

    private val pickAvatarLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            AlyaBrain.getPrefs(this).edit().putString("custom_avatar_uri", uri.toString()).apply()
            avatarView.setCustomAvatarUri(uri.toString())
            Toast.makeText(this, "Alya avatar updated!", Toast.LENGTH_SHORT).show()
        }
    }

    private val proactiveRunnable = object : Runnable {
        override fun run() {
            val idleMs = System.currentTimeMillis() - lastInteractionTime
            if (idleMs > 45_000L && !voiceEngine.isSpeaking) {
                lastInteractionTime = System.currentTimeMillis()
                triggerProactiveScreenTalk()
            }
            proactiveHandler.postDelayed(this, 15_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestBasicPermissions()
        buildFullVideoMatchedUI()

        voiceEngine = AlyaVoiceEngine(
            context = this,
            onStatusChange = { st -> statusText.text = st },
            onSpeakingState = { speaking -> avatarView.isSpeaking = speaking },
            onUserSpoke = { spoken ->
                lastInteractionTime = System.currentTimeMillis()
                handleUserMessage(spoken)
            }
        )

        val savedUri = AlyaBrain.getPrefs(this).getString("custom_avatar_uri", null)
        avatarView.setCustomAvatarUri(savedUri)

        startService(Intent(this, FloatingOrbService::class.java))
        proactiveHandler.postDelayed(proactiveRunnable, 20_000L)
    }

    override fun onResume() {
        super.onResume()
        pendingSpokenReply?.let {
            pendingSpokenReply = null
            replyBubbleText.text = it
            voiceEngine.speak(it)
        }
        if (intent?.getBooleanExtra("TRIGGER_LISTEN", false) == true) {
            intent.removeExtra("TRIGGER_LISTEN")
            voiceEngine.isContinuousMode = true
            voiceEngine.startListening()
        }
    }

    private fun requestBasicPermissions() {
        val perms = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 101)
        }
    }

    private fun buildFullVideoMatchedUI() {
        // Outer Rainbow Glowing Frame (Matching Reference Video)
        val outerRainbow = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#FF7EB3"),
                    Color.parseColor("#7AF5FF"),
                    Color.parseColor("#B388FF"),
                    Color.parseColor("#FF8E53")
                )
            )
            setPadding(10, 10, 10, 10)
        }

        // Inner Soft Pastel Sky-Blue Glass Container
        val mainContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#E3F2FD"),
                    Color.parseColor("#F5F9FF"),
                    Color.parseColor("#E8EAF6")
                )
            ).apply { cornerRadius = 42f }
            setPadding(36, 40, 36, 24)
        }

        // 1. TOP BAR: Menu | Alya | Profile Icon
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val menuBtn = TextView(this).apply {
            text = "☰"
            textSize = 22f
            setTextColor(Color.parseColor("#1E293B"))
            setPadding(8, 8, 24, 8)
            setOnClickListener { openProfileAndVaultDialog() }
        }
        val appTitle = TextView(this).apply {
            text = "Alya"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val profileBtn = TextView(this).apply {
            text = "👤"
            textSize = 22f
            setPadding(18, 10, 18, 10)
            background = glassCardDrawable("#FFFFFF", 50f)
            setOnClickListener { openProfileAndVaultDialog() }
        }
        topBar.addView(menuBtn)
        topBar.addView(appTitle)
        topBar.addView(profileBtn)
        mainContainer.addView(topBar)

        // 2. GREETING + LIVE STATUS + ENERGY BADGE
        val greetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 26, 0, 12)
        }
        val greetCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greetPrefix = when {
            hour < 12 -> "Good morning, Ansh"
            hour < 17 -> "Good afternoon, Ansh"
            else -> "Good evening, Ansh"
        }
        greetingText = TextView(this).apply {
            text = greetPrefix
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A"))
        }
        statusText = TextView(this).apply {
            text = "Ready hai, Ansh..."
            textSize = 14f
            setTextColor(Color.parseColor("#475569"))
        }
        greetCol.addView(greetingText)
        greetCol.addView(statusText)

        val energyPill = TextView(this).apply {
            text = "⚡ Owner: Ansh"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#1D4ED8"))
            setPadding(24, 12, 24, 12)
            background = glassCardDrawable("#DBEAFE", 40f)
        }
        greetRow.addView(greetCol)
        greetRow.addView(energyPill)
        mainContainer.addView(greetRow)

        // HOME SCROLL AREA
        homeScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
            isVerticalScrollBarEnabled = false
        }
        val homeBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // 3. CENTER ANIMATED ALYA ANIME AVATAR
        avatarView = AlyaAvatarView(this).apply {
            val sz = (230 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                topMargin = 10
                bottomMargin = 10
            }
            setOnClickListener {
                voiceEngine.isContinuousMode = !voiceEngine.isContinuousMode
                if (voiceEngine.isContinuousMode) voiceEngine.startListening() else voiceEngine.stopListening()
            }
        }
        homeBody.addView(avatarView)

        // Live Alya Spoken Subtitle Pill
        replyBubbleText = TextView(this).apply {
            text = "Kya hua Ansh? Aaj kuch kaam hai ya bas mujhse baat karne aaye ho?"
            textSize = 14f
            setTextColor(Color.parseColor("#1E293B"))
            gravity = Gravity.CENTER
            setPadding(28, 18, 28, 18)
            background = glassCardDrawable("#CCFFFFFF", 32f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 18 }
        }
        homeBody.addView(replyBubbleText)

        // 4. THREE QUICK PILLS (Gaane | Padhai | Journal)
        val pillsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 18 }
        }
        pillsRow.addView(makeQuickPill("🎵 Gaane") {
            handleUserMessage("Alya, mere mood ke hisaab se koi mast gaana YouTube par chala do")
        })
        pillsRow.addView(makeQuickPill("📖 Padhai") {
            handleUserMessage("Alya, Class 10 CBSE ka ek important topic samjhao")
        })
        pillsRow.addView(makeQuickPill("✏️ Journal") {
            openAddMemoryDialog()
        })
        homeBody.addView(pillsRow)

        // 5. THREE LIVE GLASS CARDS (Mausam | Aaj | Mood)
        val cardsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12 }
        }
        val dateStr = SimpleDateFormat("d EEE, MMM", Locale.ENGLISH).format(Date())
        cardsRow.addView(makeInfoCard("☁️ Mausam", "24°C", "Patna • Clear"))
        cardsRow.addView(makeInfoCard("📅 Aaj", dateStr, "2026"))

        val moodCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = glassCardDrawable("#B3FFFFFF", 28f)
            setPadding(22, 20, 22, 20)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 8
            }
        }
        val moodHeader = TextView(this).apply {
            text = "😊 Mood"
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
        }
        moodTitleText = TextView(this).apply {
            text = "Pyaar..."
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A"))
        }
        moodSubText = TextView(this).apply {
            text = "Sab badhiya"
            textSize = 12f
            setTextColor(Color.parseColor("#475569"))
        }
        moodCard.addView(moodHeader)
        moodCard.addView(moodTitleText)
        moodCard.addView(moodSubText)
        cardsRow.addView(moodCard)

        homeBody.addView(cardsRow)
        homeScroll.addView(homeBody)
        mainContainer.addView(homeScroll)

        // CHAT HISTORY VIEW (Hidden until Chat tab tapped)
        chatScroll = ScrollView(this).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        chatLogText = TextView(this).apply {
            text = "Alya aur Ansh ki baatein yahan dikhengi...\n\n"
            textSize = 14f
            setTextColor(Color.parseColor("#1E293B"))
            setPadding(20, 20, 20, 20)
        }
        chatScroll.addView(chatLogText)
        mainContainer.addView(chatScroll)

        // 6. BOTTOM TEXT INPUT BAR (Alya se kuch bhi poochho...)
        val inputBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = glassCardDrawable("#FFFFFF", 50f)
            setPadding(20, 8, 12, 8)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 8
                bottomMargin = 14
            }
        }
        val attachBtn = TextView(this).apply {
            text = "📎"
            textSize = 18f
            setPadding(8, 8, 14, 8)
            setOnClickListener { startActivity(Intent(this@MainActivity, CameraVisionActivity::class.java)) }
        }
        inputEditText = EditText(this).apply {
            hint = "Alya se kuch bhi poochho..."
            setHintTextColor(Color.parseColor("#94A3B8"))
            setTextColor(Color.parseColor("#0F172A"))
            background = null
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val sendBtn = TextView(this).apply {
            text = "➤"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#3B82F6"))
            }
            val s = (38 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(s, s)
            setOnClickListener {
                val msg = inputEditText.text.toString().trim()
                if (msg.isNotEmpty()) {
                    inputEditText.setText("")
                    handleUserMessage(msg)
                }
            }
        }
        inputBar.addView(attachBtn)
        inputBar.addView(inputEditText)
        inputBar.addView(sendBtn)
        mainContainer.addView(inputBar)

        // 7. FIVE-TAB BOTTOM NAVIGATION (Home | Scan | Big Mic | Yaadein | Chat)
        val navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        navBar.addView(makeNavTab("🏠", "Home") {
            homeScroll.visibility = View.VISIBLE
            chatScroll.visibility = View.GONE
        })
        navBar.addView(makeNavTab("📷", "Scan") {
            startActivity(Intent(this, CameraVisionActivity::class.java))
        })

        // Center Glowing Blue Mic Button
        micFab = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_btn_speak_now)
            setColorFilter(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2563EB"))
            }
            val fabSize = (60 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(fabSize, fabSize).apply {
                marginStart = 12
                marginEnd = 12
            }
            setOnClickListener {
                voiceEngine.isContinuousMode = !voiceEngine.isContinuousMode
                if (voiceEngine.isContinuousMode) {
                    voiceEngine.startListening()
                    Toast.makeText(this@MainActivity, "Continuous Voice ON", Toast.LENGTH_SHORT).show()
                } else {
                    voiceEngine.stopListening()
                    statusText.text = "Paused"
                }
            }
        }
        navBar.addView(micFab)

        navBar.addView(makeNavTab("🕒", "Yaadein") {
            openMemoriesViewerDialog()
        })
        navBar.addView(makeNavTab("💬", "Chat") {
            homeScroll.visibility = View.GONE
            chatScroll.visibility = View.VISIBLE
        })

        mainContainer.addView(navBar)
        outerRainbow.addView(mainContainer)
        setContentView(outerRainbow)
    }

    private fun handleUserMessage(userText: String) {
        lastInteractionTime = System.currentTimeMillis()
        chatLogText.append("Ansh: $userText\n")
        statusText.text = "Soch rahi hai..."

        // Auto-save memory if user asks to remember something
        if (userText.contains("yaad rakh", true) || userText.contains("remember", true)) {
            AlyaBrain.addMemory(this, userText)
        }

        val liveScreen = MayaAccessibilityService.latestScreenSummary

        lifecycleScope.launch {
            val reply = AlyaBrain.askAlya(this@MainActivity, userText, screenContext = liveScreen)

            // Update UI & Mood Card
            replyBubbleText.text = reply.spokenText
            chatLogText.append("Alya (${reply.mood}): ${reply.spokenText}\n\n")
            avatarView.currentMood = reply.mood
            moodTitleText.text = "${reply.mood}..."
            moodSubText.text = reply.moodSubtitle

            // Speak aloud
            voiceEngine.speak(reply.spokenText)

            // Execute Phone Action if requested
            executeAlyaAction(reply)
        }
    }

    private fun triggerProactiveScreenTalk() {
        val screenInfo = MayaAccessibilityService.latestScreenSummary
        lifecycleScope.launch {
            val reply = AlyaBrain.askAlya(this@MainActivity, "", screenContext = screenInfo, isProactive = true)
            replyBubbleText.text = reply.spokenText
            chatLogText.append("Alya (Khud se): ${reply.spokenText}\n\n")
            avatarView.currentMood = reply.mood
            moodTitleText.text = "${reply.mood}..."
            moodSubText.text = reply.moodSubtitle
            voiceEngine.speak(reply.spokenText)
        }
    }

    private fun executeAlyaAction(reply: AlyaReply) {
        when (reply.action.uppercase()) {
            "SCAN_CAMERA" -> startActivity(Intent(this, CameraVisionActivity::class.java))
            "CALL" -> {
                FloatingOrbService.setRainbowBorderActive(this, true)
                val num = reply.target.filter { it.isDigit() || it == '+' }
                if (num.isNotEmpty() && ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                    startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:$num")))
                } else {
                    MayaAccessibilityService.instance?.executeAction("OPEN_APP", "Phone", "", {})
                }
            }
            "OPEN_APP", "WHATSAPP_SEND", "CLICK_TEXT", "SCROLL_DOWN", "SCROLL_UP", "BACK", "HOME" -> {
                MayaAccessibilityService.instance?.executeAction(
                    reply.action,
                    reply.target,
                    reply.extra
                ) {
                    val backIntent = Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    startActivity(backIntent)
                }
            }
        }
    }

    private fun openProfileAndVaultDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 32, 44, 24)
        }

        val gemInput = EditText(this).apply {
            hint = "Gemini API Keys (comma ya new line se 5+ keys daalo)"
            setText(AlyaBrain.getPrefs(this@MainActivity).getString("gemini_keys", ""))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        val groqInput = EditText(this).apply {
            hint = "Groq API Keys (backup fast keys)"
            setText(AlyaBrain.getPrefs(this@MainActivity).getString("groq_keys", ""))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        val skillsInput = EditText(this).apply {
            hint = "Self-Evolution Rules (Alya ko naye rules/habits sikhao)"
            setText(AlyaBrain.getCustomSkills(this@MainActivity))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }

        val avatarBtn = Button(this).apply {
            text = "🖼️ Gallery Se Anime Girl Photo Lagao"
            setOnClickListener { pickAvatarLauncher.launch(arrayOf("image/*")) }
        }
        val voiceBtn = Button(this).apply {
            text = "🎙️ Alya Ki Voice Change Karo"
            setOnClickListener { openVoicePickerDialog() }
        }
        val overlayBtn = Button(this).apply {
            text = "🌈 Rainbow Border & Overlay Permission ON Karo"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }
        val accessBtn = Button(this).apply {
            text = "🤖 Screen Reader & Auto-Pilot (Accessibility) ON Karo"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        layout.addView(TextView(this).apply { text = "Owner: Ansh • Multi-API & Avatar Vault"; typeface = Typeface.DEFAULT_BOLD })
        layout.addView(gemInput)
        layout.addView(groqInput)
        layout.addView(skillsInput)
        layout.addView(avatarBtn)
        layout.addView(voiceBtn)
        layout.addView(overlayBtn)
        layout.addView(accessBtn)

        val scroll = ScrollView(this).apply { addView(layout) }

        AlertDialog.Builder(this)
            .setTitle("👤 Alya Profile & Vault")
            .setView(scroll)
            .setPositiveButton("Save All") { _, _ ->
                AlyaBrain.saveApiKeys(this, gemInput.text.toString(), groqInput.text.toString())
                AlyaBrain.saveCustomSkills(this, skillsInput.text.toString())
                startService(Intent(this, FloatingOrbService::class.java))
                Toast.makeText(this, "Saari keys aur rules save ho gaye, Ansh!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun openVoicePickerDialog() {
        val voices = voiceEngine.getAvailableIndianVoices()
        if (voices.isEmpty()) {
            Toast.makeText(this, "Offline Indian voices abhi load ho rahi hain", Toast.LENGTH_SHORT).show()
            return
        }
        val names = voices.mapIndexed { idx, v -> "Voice ${idx + 1} (${v.locale.displayLanguage} - ${v.name.takeLast(10)})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("🎙️ Pasandida Voice Chuno")
            .setItems(names) { _, which ->
                voiceEngine.setVoiceByName(voices[which].name)
                voiceEngine.speak("Ansh, ab meri nayi awaaz kaisi lag rahi hai?")
            }
            .show()
    }

    private fun openAddMemoryDialog() {
        val edit = EditText(this).apply { hint = "Kya yaad rakhna hai? (e.g. Mera test kal 5 baje hai)" }
        AlertDialog.Builder(this)
            .setTitle("✏️ Yaad Save Karo")
            .setView(edit)
            .setPositiveButton("Save") { _, _ ->
                val txt = edit.text.toString().trim()
                if (txt.isNotEmpty()) {
                    AlyaBrain.addMemory(this, txt)
                    Toast.makeText(this, "Yaad rakh liya, Ansh!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openMemoriesViewerDialog() {
        val list = AlyaBrain.getMemories(this)
        val body = if (list.isEmpty()) "Abhi koi khaas yaad save nahi hai. Kisi bhi baat me 'yaad rakhna' bolo!" else list.joinToString("\n\n")
        AlertDialog.Builder(this)
            .setTitle("🕒 Alya Ki Yaadein (Memory Vault)")
            .setMessage(body)
            .setPositiveButton("+ Add New") { _, _ -> openAddMemoryDialog() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun makeQuickPill(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#1E293B"))
            setPadding(28, 16, 28, 16)
            background = glassCardDrawable("#CCFFFFFF", 40f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = 8
                marginEnd = 8
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeInfoCard(header: String, mainVal: String, subVal: String): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = glassCardDrawable("#B3FFFFFF", 28f)
            setPadding(22, 20, 22, 20)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 8
            }
            addView(TextView(this@MainActivity).apply {
                text = header
                textSize = 12f
                setTextColor(Color.parseColor("#64748B"))
            })
            addView(TextView(this@MainActivity).apply {
                text = mainVal
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#0F172A"))
            })
            addView(TextView(this@MainActivity).apply {
                text = subVal
                textSize = 12f
                setTextColor(Color.parseColor("#475569"))
            })
        }
    }

    private fun makeNavTab(icon: String, label: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(this@MainActivity).apply {
                text = icon
                textSize = 18f
                gravity = Gravity.CENTER
            })
            addView(TextView(this@MainActivity).apply {
                text = label
                textSize = 11f
                setTextColor(Color.parseColor("#334155"))
                gravity = Gravity.CENTER
            })
            setOnClickListener { onClick() }
        }
    }

    private fun glassCardDrawable(hexColor: String, radius: Float): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(hexColor))
            cornerRadius = radius
            setStroke(2, Color.parseColor("#80FFFFFF"))
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        proactiveHandler.removeCallbacks(proactiveRunnable)
        voiceEngine.destroy()
    }
}

    
