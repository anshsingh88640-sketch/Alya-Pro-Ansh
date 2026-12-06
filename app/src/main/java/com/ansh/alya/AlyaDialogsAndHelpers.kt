package com.ansh.alya

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

fun MainActivity.glassCardDrawable(hexColor: String, radius: Float): GradientDrawable {
    return GradientDrawable().apply {
        setColor(Color.parseColor(hexColor))
        cornerRadius = radius
        setStroke(2, Color.parseColor("#80FFFFFF"))
    }
}

fun MainActivity.makeQuickPill(label: String, onClick: () -> Unit): TextView {
    return TextView(this).apply {
        text = label
        textSize = 13f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.parseColor("#1E293B"))
        background = glassCardDrawable("#CCFFFFFF", 40f)
        setPadding(28, 16, 28, 16)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = 8; marginEnd = 8 }
        setOnClickListener { onClick() }
    }
}

fun MainActivity.makeInfoCard(title: String, bigVal: String, subVal: String): LinearLayout {
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = glassCardDrawable("#B3FFFFFF", 28f)
        setPadding(22, 20, 22, 20)
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = 4; marginEnd = 4
        }
        addView(TextView(this@makeInfoCard).apply { text = title; textSize = 12f; setTextColor(Color.parseColor("#64748B")) })
        addView(TextView(this@makeInfoCard).apply { text = bigVal; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#0F172A")) })
        addView(TextView(this@makeInfoCard).apply { text = subVal; textSize = 12f; setTextColor(Color.parseColor("#475569")) })
    }
}

fun MainActivity.makeNavTab(icon: String, label: String, onClick: () -> Unit): LinearLayout {
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        addView(TextView(this@makeNavTab).apply { text = icon; textSize = 18f; gravity = Gravity.CENTER })
        addView(TextView(this@makeNavTab).apply { text = label; textSize = 11f; setTextColor(Color.parseColor("#475569")); gravity = Gravity.CENTER })
        setOnClickListener { onClick() }
    }
}

fun MainActivity.openProfileAndVaultDialog(onPickAvatar: () -> Unit) {
    val scroll = ScrollView(this)
    val layout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(48, 32, 48, 24)
    }

    layout.addView(TextView(this).apply {
        text = "Apni saari API keys (5 Gemini AIza..., 2 Groq gsk_..., 1 OpenRouter sk-or-..., 1 HuggingFace hf_...) ek hi box me paste kar do:"
        textSize = 13f
        setTextColor(Color.parseColor("#334155"))
    })

    val keysInput = EditText(this).apply {
        hint = "Paste all API keys here..."
        setText(AlyaBrain.getRawAllKeys(this@openProfileAndVaultDialog))
        minLines = 4
        maxLines = 7
        textSize = 12f
    }
    layout.addView(keysInput)

    layout.addView(Button(this).apply {
        text = "⚡ Test All Keys Live"
        setOnClickListener {
            AlyaBrain.saveAllMixedKeys(this@openProfileAndVaultDialog, keysInput.text.toString())
            Toast.makeText(this@openProfileAndVaultDialog, "Testing keys...", Toast.LENGTH_SHORT).show()
            lifecycleScope.launch {
                val report = AlyaBrain.testAllKeysSummary(this@openProfileAndVaultDialog)
                AlertDialog.Builder(this@openProfileAndVaultDialog)
                    .setTitle("API Vault Health Report")
                    .setMessage(report)
                    .setPositiveButton("Mast!", null)
                    .show()
            }
        }
    })

    layout.addView(Button(this).apply {
        text = "🖼️ Gallery Se Alya Avatar Lagao"
        setOnClickListener { onPickAvatar() }
    })

    layout.addView(Button(this).apply {
        text = "🫧 Floating Orb & Rainbow Glow Permission"
        setOnClickListener {
            if (!Settings.canDrawOverlays(this@openProfileAndVaultDialog)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                Toast.makeText(this@openProfileAndVaultDialog, "Overlay already ON hai!", Toast.LENGTH_SHORT).show()
            }
        }
    })

    layout.addView(Button(this).apply {
        text = "🤖 Screen Auto-Pilot (Accessibility) Permission"
        setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    })

    layout.addView(Button(this).apply {
        text = "☀️ Modify Brightness / DND Permissions"
        setOnClickListener { startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))) }
    })

    scroll.addView(layout)

    AlertDialog.Builder(this)
        .setTitle("Alya Jarvis Vault & Setup")
        .setView(scroll)
        .setPositiveButton("Save Keys") { _, _ ->
            val summary = AlyaBrain.saveAllMixedKeys(this, keysInput.text.toString())
            Toast.makeText(this, summary, Toast.LENGTH_LONG).show()
        }
        .setNegativeButton("Close", null)
        .show()
}

fun MainActivity.openJarvisQuickToolsDialog(onCommand: (String) -> Unit) {
    val tools = arrayOf(
        "🔦 Torch ON", "🌑 Torch OFF", "📶 Bluetooth Toggle",
        "🔇 DND Study Mode ON", "🔋 Battery Status", "☁️ Patna Live Weather",
        "💱 USD to INR & Bitcoin Rate", "📐 Class 10 CBSE Formulas",
        "🌐 My IP & Network Info", "🎭 Anime Quote Sunao"
    )
    AlertDialog.Builder(this)
        .setTitle("⚡ Jarvis Instant Controls")
        .setItems(tools) { _, which ->
            when (which) {
                0 -> onCommand("Torch on kar do")
                1 -> onCommand("Torch band kar do")
                2 -> onCommand("Bluetooth on kar do")
                3 -> onCommand("Do not disturb on kar do")
                4 -> onCommand("Battery kitni hai batao")
                5 -> onCommand("Patna ka mausam kaisa hai")
                6 -> onCommand("Dollar aur Bitcoin ka rate batao")
                7 -> onCommand("Class 10 Electricity ke formulas batao")
                8 -> onCommand("Mera IP aur network info batao")
                9 -> onCommand("Ek anime quote sunao")
            }
        }
        .show()
}

fun MainActivity.openAddMemoryDialog() {
    val input = EditText(this).apply { hint = "Kya yaad rakhna hai?" }
    AlertDialog.Builder(this)
        .setTitle("✏️ Alya Memory Note")
        .setView(input)
        .setPositiveButton("Yaad Rakho") { _, _ ->
            val txt = input.text.toString().trim()
            if (txt.isNotEmpty()) {
                AlyaBrain.addMemory(this, txt)
                Toast.makeText(this, "Yaad rakh liya, Ansh!", Toast.LENGTH_SHORT).show()
            }
        }
        .setNegativeButton("Cancel", null)
        .show()
}

fun MainActivity.openMemoriesViewerDialog() {
    val mems = AlyaBrain.getMemories(this)
    val body = if (mems.isEmpty()) "Abhi koi special memory save nahi hai." else mems.joinToString("\n• ", prefix = "• ")
    AlertDialog.Builder(this)
        .setTitle("🕒 Alya Ki Yaadein (Affection: ${AlyaBrain.getAffectionLevel(this)}%)")
        .setMessage(body)
        .setPositiveButton("Add New") { _, _ -> openAddMemoryDialog() }
        .setNegativeButton("Close", null)
        .show()
}
