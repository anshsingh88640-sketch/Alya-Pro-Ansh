package com.ansh.alya

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AlyaReply(
    val spokenText: String,
    val mood: String = "Pyaar",
    val moodSubtitle: String = "Sab badhiya",
    val action: String = "NONE",
    val target: String = "",
    val extra: String = "",
    val providerUsed: String = "Alya Core"
)

class AlyaBrain(private val context: Context) {

    private val prefs = context.getSharedPreferences("alya_prefs", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val chatHistory = mutableListOf<Pair<String, String>>()
    private var geminiIndex = 0
    private var groqIndex = 0
    private var openRouterIndex = 0
    private var hfIndex = 0

    // =========================================================
    // 1. MULTI-PROVIDER SMART KEY VAULT (Backward Compatible)
    // =========================================================
    fun saveKeys(geminiRaw: String, groqRaw: String = ""): String {
        val combined = "$geminiRaw\n$groqRaw"
        val tokens = combined.split(Regex("[\\s,;\\n\\r]+"))
            .map { it.trim() }
            .filter { it.length > 12 }
            .distinct()

        val geminiList = mutableListOf<String>()
        val groqList = mutableListOf<String>()
        val openRouterList = mutableListOf<String>()
        val hfList = mutableListOf<String>()

        for (key in tokens) {
            when {
                key.startsWith("AIza") -> geminiList.add(key)
                key.startsWith("gsk_") -> groqList.add(key)
                key.startsWith("sk-or-") -> openRouterList.add(key)
                key.startsWith("hf_") -> hfList.add(key)
            }
        }

        prefs.edit()
            .putString("raw_all_keys", combined.trim())
            .putString("gemini_keys", geminiList.joinToString(","))
            .putString("groq_keys", groqList.joinToString(","))
            .putString("openrouter_keys", openRouterList.joinToString(","))
            .putString("hf_keys", hfList.joinToString(","))
            .apply()

        return "Saved! Gemini: ${geminiList.size} \vert{} Groq:${groqList.size} | OpenRouter: ${openRouterList.size} \vert{} HuggingFace:${hfList.size}"
    }

    fun getRawAllKeys(): String {
        val raw = prefs.getString("raw_all_keys", "") ?: ""
        if (raw.isNotBlank()) return raw
        val oldG = prefs.getString("gemini_keys", "") ?: ""
        val oldQ = prefs.getString("groq_keys", "") ?: ""
        return listOf(oldG, oldQ).filter { it.isNotBlank() }.joinToString("\n")
    }

    fun getGeminiKeysRaw(): String = prefs.getString("gemini_keys", "") ?: ""
    fun getGroqKeysRaw(): String = prefs.getString("groq_keys", "") ?: ""

    private fun getKeyList(prefName: String): List<String> =
        (prefs.getString(prefName, "") ?: "")
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }

    // =========================================================
    // 2. LIVE API KEY HEALTH TESTER (Checks All 4 Providers)
    // =========================================================
    suspend fun testAllKeysSummary(): String = withContext(Dispatchers.IO) {
        val gKeys = getKeyList("gemini_keys")
        val qKeys = getKeyList("groq_keys")
        val orKeys = getKeyList("openrouter_keys")
        val hfKeys = getKeyList("hf_keys")

        var gOk = 0
        for (k in gKeys) {
            if (callGemini(k, "You are a tester.", "Say OK") != null) gOk++
        }

        var qOk = 0
        for (k in qKeys) {
            if (callGroq(k, "Say OK", "ping") != null) qOk++
        }

        var orOk = 0
        for (k in orKeys) {
            if (callOpenRouter(k, "Say OK", "ping") != null) orOk++
        }

        var hfOk = 0
        for (k in hfKeys) {
            if (callHuggingFace(k, "Say OK", "ping") != null) hfOk++
        }

        "Active Keys -> Gemini: $gOk/${gKeys.size} | Groq: $qOk/${qKeys.size} | OpenRouter: $orOk/${orKeys.size} | HuggingFace: $hfOk/${hfKeys.size}"
    }

    // =========================================================
    // 3. PERSISTENT AUTO-MEMORY & AFFECTION ENGINE
    // =========================================================
    fun addMemory(fact: String) {
        val clean = fact.trim()
        if (clean.length < 4) return
        val existing = getSavedMemories().toMutableList()
        if (existing.none { it.equals(clean, ignoreCase = true) }) {
            existing.add(0, clean)
            prefs.edit().putString("yaadein_vault", existing.take(70).joinToString("||")).apply()
        }
    }

    fun getSavedMemories(): List<String> =
        (prefs.getString("yaadein_vault", "") ?: "")
            .split("||")
            .map { it.trim() }
            .filter { it.isNotBlank() }

    fun clearMemories() {
        prefs.edit().remove("yaadein_vault").apply()
    }

    fun getAffectionLevel(): Int = prefs.getInt("affection_level", 80)

    private fun updateAffection(delta: Int) {
        val next = (getAffectionLevel() + delta).coerceIn(10, 100)
        prefs.edit().putInt("affection_level", next).apply()
    }

    // =========================================================
    // 4. GROQ WHISPER-LARGE-V3 SPEECH-TO-TEXT
    // =========================================================
    suspend fun transcribeWithGroqWhisper(audioFile: File): String? = withContext(Dispatchers.IO) {
        val qKeys = getKeyList("groq_keys")
        if (qKeys.isEmpty() || !audioFile.exists()) return@withContext null

        for (i in qKeys.indices) {
            val key = qKeys[(groqIndex + i) % qKeys.size]
            try {
                val body = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart(
                        "file",
                        audioFile.name,
                        audioFile.asRequestBody("audio/m4a".toMediaType())
                    )
                    .addFormDataPart("model", "whisper-large-v3")
                    .addFormDataPart("prompt", "Hinglish conversation with Alya AI in Hindi and English.")
                    .build()

                val req = Request.Builder()
                    .url("https://api.groq.com/openai/v1/audio/transcriptions")
                    .addHeader("Authorization", "Bearer $key")
                    .post(body)
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        groqIndex = (groqIndex + i + 1) % qKeys.size
                        val json = JSONObject(resp.body?.string() ?: return@use)
                        val text = json.optString("text", "").trim()
                        if (text.isNotBlank()) return@withContext text
                    }
                }
            } catch (_: Exception) {
            }
        }
        null
    }

    // =========================================================
    // 5. GROQ LLAMA-3.2 VISION ANALYZER
    // =========================================================
    suspend fun analyzeImageWithVision(bitmap: Bitmap, question: String = "Is image me kya hai samjhao"): String =
        withContext(Dispatchers.IO) {
            val qKeys = getKeyList("groq_keys")
            if (qKeys.isEmpty()) return@withContext "Groq API key missing hai, offline OCR scan use kar rahi hoon."

            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

            for (i in qKeys.indices) {
                val key = qKeys[(groqIndex + i) % qKeys.size]
                try {
                    val contentArr = JSONArray().apply {
                        put(JSONObject().put("type", "text").put("text", "Reply in sweet Hinglish as Alya AI for Ansh: $question"))
                        put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64")))
                    }
                    val payload = JSONObject().apply {
                        put("model", "llama-3.2-11b-vision-preview")
                        put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", contentArr)))
                        put("max_tokens", 450)
                    }
                    val req = Request.Builder()
                        .url("https://api.groq.com/openai/v1/chat/completions")
                        .addHeader("Authorization", "Bearer $key")
                        .post(payload.toString().toRequestBody("application/json".toMediaType()))
                        .build()

                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val json = JSONObject(resp.body?.string() ?: return@use)
                            val reply = json.getJSONArray("choices")
                                .getJSONObject(0)
                                .getJSONObject("message")
                                .getString("content")
                                .trim()
                            if (reply.isNotBlank()) return@withContext reply
                        }
                    }
                } catch (_: Exception) {
                }
            }
            "Vision server busy hai, offline OCR scan try karo Ansh!"
        }

    // =========================================================
    // 6. MAIN 4-LAYER UNLIMITED BRAIN (Gemini -> Groq -> OpenRouter -> HF)
    // =========================================================
    suspend fun askAlya(userMsg: String, screenContext: String = ""): AlyaReply = withContext(Dispatchers.IO) {
        val nowTime = SimpleDateFormat("hh:mm a, EEEE", Locale.getDefault()).format(Date())
        val memories = getSavedMemories().take(15).joinToString("; ")
        val affection = getAffectionLevel()

        val sysPrompt = """
You are Alya AI (inspired by Alisa Mikhailovna Kujou) — Ansh's loyal, caring, expressive, slightly tsundere and Jarvis-powerful personal Android assistant.
Current Time: $nowTime \vert{} Affection Level:$affection/100
Saved Memories about Ansh: ${memories.ifBlank { "Ansh is from Patna, Class 10 CBSE student." }}
Current Screen Context: ${screenContext.take(400).ifBlank { "Inside Alya AI App" }}

PERSONALITY & RULES:
1. Speak natural warm Indian Hinglish (Hindi + English mix). Occasionally slip 1 cute Russian word in brackets or text when shy/teasing (e.g. "Хорошо", "Дурак", "Милый"), but keep Hinglish main.
2. Keep spokenText crisp (1-3 sentences) unless answering a study question, formula, or summary.
3. ALWAYS output STRICT VALID JSON ONLY (no markdown, no code fences) with these exact keys:
{
  "spokenText": "Your Hinglish response to Ansh",
  "mood": "Pyaar | Khush | Roothi | Jealous | Padhai",
  "moodSubtitle": "Short 2-3 word status in Hinglish",
  "action": "NONE | TORCH_ON | TORCH_OFF | BLUETOOTH_ON | BLUETOOTH_OFF | WIFI_PANEL | BRIGHTNESS | VOLUME | DND_ON | DND_OFF | SET_ALARM | SET_TIMER | CALL_CONTACT | YOUTUBE_PLAY | WEB_SEARCH | BATTERY_STATUS | WEATHER | WIKIPEDIA | DICTIONARY | CURRENCY | CHECK_URL | CBSE_FORMULA | MATH_EVAL | NETWORK_INFO | QUOTE_OR_JOKE | OPEN_APP | TAP_TEXT | SCROLL_DOWN | GO_HOME | GO_BACK",
  "target": "Target contact/app/city/word/query/url",
  "extra": "Optional number/time/percent/memory fact (prefix memory with MEM: if saving a new user fact)"
}
""".trimIndent()

        chatHistory.add("user" to userMsg)
        if (chatHistory.size > 14) chatHistory.removeAt(0)

        var rawReply: String? = null
        var providerName = "Offline"

        // Layer 1: 5 Google Gemini Keys
        val gKeys = getKeyList("gemini_keys")
        if (gKeys.isNotEmpty()) {
            for (i in gKeys.indices) {
                val idx = (geminiIndex + i) % gKeys.size
                val res = callGemini(gKeys[idx], sysPrompt, userMsg)
                if (res != null) {
                    geminiIndex = (idx + 1) % gKeys.size
                    rawReply = res
                    providerName = "Gemini #${idx + 1}"
                    break
                }
            }
        }

        // Layer 2: 2 Groq Keys (Llama-3.3-70B)
        if (rawReply == null) {
            val qKeys = getKeyList("groq_keys")
            for (i in qKeys.indices) {
                val idx = (groqIndex + i) % qKeys.size
                val res = callGroq(qKeys[idx], sysPrompt, userMsg)
                if (res != null) {
                    groqIndex = (idx + 1) % qKeys.size
                    rawReply = res
                    providerName = "Groq #${idx + 1}"
                    break
                }
            }
        }

        // Layer 3: OpenRouter Free Model
        if (rawReply == null) {
            val orKeys = getKeyList("openrouter_keys")
            for (i in orKeys.indices) {
                val idx = (openRouterIndex + i) % orKeys.size
                val res = callOpenRouter(orKeys[idx], sysPrompt, userMsg)
                if (res != null) {
                    openRouterIndex = (idx + 1) % orKeys.size
                    rawReply = res
                    providerName = "OpenRouter Free"
                    break
                }
            }
        }

        // Layer 4: Hugging Face Router
        if (rawReply == null) {
            val hfKeys = getKeyList("hf_keys")
            for (i in hfKeys.indices) {
                val idx = (hfIndex + i) % hfKeys.size
                val res = callHuggingFace(hfKeys[idx], sysPrompt, userMsg)
                if (res != null) {
                    hfIndex = (idx + 1) % hfKeys.size
                    rawReply = res
                    providerName = "HuggingFace"
                    break
                }
            }
        }

        if (rawReply == null) {
            return@withContext AlyaReply(
                spokenText = "Ansh, abhi koi bhi API key kaam nahi kar rahi — Profile me jaakar apni keys check karo ya offline commands use karo!",
                mood = "Roothi",
                moodSubtitle = "Keys check karo",
                action = "NONE",
                providerUsed = "Offline Fallback"
            )
        }

        val parsed = parseReply(rawReply, providerName)
        chatHistory.add("model" to parsed.spokenText)
        if (chatHistory.size > 14) chatHistory.removeAt(0)
        parsed
    }

    private fun callGemini(apiKey: String, sysPrompt: String, userMsg: String): String? {
        return try {
            val contents = JSONArray().apply {
                chatHistory.takeLast(6).forEach { (role, txt) ->
                    put(
                        JSONObject()
                            .put("role", if (role == "model") "model" else "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", txt)))
                    )
                }
                put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", userMsg)))
                )
            }

            val bodyJson = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sysPrompt))))
                .put("contents", contents)
                .put("generationConfig", JSONObject().put("temperature", 0.85).put("maxOutputTokens", 450))

            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey")
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string() ?: return null)
                json.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun callGroq(apiKey: String, sysPrompt: String, userMsg: String): String? {
        return callOpenAiStyle(
            endpoint = "https://api.groq.com/openai/v1/chat/completions",
            apiKey = apiKey,
            model = "llama-3.3-70b-versatile",
            sysPrompt = sysPrompt,
            userMsg = userMsg
        )
    }

    private fun callOpenRouter(apiKey: String, sysPrompt: String, userMsg: String): String? {
        return callOpenAiStyle(
            endpoint = "https://openrouter.ai/api/v1/chat/completions",
            apiKey = apiKey,
            model = "meta-llama/llama-3.3-70b-instruct:free",
            sysPrompt = sysPrompt,
            userMsg = userMsg
        )
    }

    private fun callHuggingFace(apiKey: String, sysPrompt: String, userMsg: String): String? {
        return callOpenAiStyle(
            endpoint = "https://router.huggingface.co/v1/chat/completions",
            apiKey = apiKey,
            model = "Qwen/Qwen2.5-72B-Instruct",
            sysPrompt = sysPrompt,
            userMsg = userMsg
        )
    }

    private fun callOpenAiStyle(
        endpoint: String,
        apiKey: String,
        model: String,
        sysPrompt: String,
        userMsg: String
    ): String? {
        return try {
            val messages = JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", sysPrompt))
                chatHistory.takeLast(6).forEach { (role, txt) ->
                    put(JSONObject().put("role", if (role == "model") "assistant" else "user").put("content", txt))
                }
                put(JSONObject().put("role", "user").put("content", userMsg))
            }
            val bodyJson = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("temperature", 0.85)
                .put("max_tokens", 450)

            val req = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("HTTP-Referer", "https://github.com/anshsingh88640-sketch/Alya-Pro-Ansh")
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val json = JSONObject(resp.body?.string() ?: return null)
                json.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseReply(rawText: String, provider: String): AlyaReply {
        return try {
            val clean = rawText.substringAfter("{").substringBeforeLast("}")
            val obj = JSONObject("{$clean}")
            val spoken = obj.optString("spoke
