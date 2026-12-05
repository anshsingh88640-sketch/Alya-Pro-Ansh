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
                    reply.targe
