package com.ansh.alya

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.*

class PublicToolsEngine(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    // 1. LIVE WEATHER (Open-Meteo + Geocoding - Zero Auth)
    suspend fun getLiveWeather(city: String = "Patna"): String = withContext(Dispatchers.IO) {
        try {
            val encodedCity = URLEncoder.encode(city.ifBlank { "Patna" }, "UTF-8")
            val geoReq = Request.Builder()
                .url("https://geocoding-api.open-meteo.com/v1/search?name=$encodedCity&count=1&language=en&format=json")
                .build()
            val geoJson = JSONObject(client.newCall(geoReq).execute().body?.string() ?: "{}")
            val results = geoJson.optJSONArray("results")
            val lat = results?.optJSONObject(0)?.optDouble("latitude") ?: 25.5941
            val lon = results?.optJSONObject(0)?.optDouble("longitude") ?: 85.1376
            val resolvedName = results?.optJSONObject(0)?.optString("name") ?: city

            val weatherReq = Request.Builder()
                .url("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code")
                .build()
            val wJson = JSONObject(client.newCall(weatherReq).execute().body?.string() ?: "{}")
            val current = wJson.optJSONObject("current") ?: return@withContext "Mausam ka data abhi nahi mil paaya, Ansh."

            val temp = current.optDouble("temperature_2m", 0.0)
            val humidity = current.optInt("relative_humidity_2m", 0)
            val wind = current.optDouble("wind_speed_10m", 0.0)
            val code = current.optInt("weather_code", 0)
            val condition = when (code) {
                0 -> "ekdum saaf aasman"
                1, 2, 3 -> "halke badal"
                45, 48 -> "kohra / fog"
                51, 53, 55, 61, 63, 65 -> "barish"
                80, 81, 82 -> "tez baarish"
                95, 96, 99 -> "bijli aur toofan"
                else -> "normal mausam"
            }
            "$resolvedName me abhi temperature $temp degree Celsius hai, $condition hai, humidity $humidity percent aur hawa $wind km/h chal rahi hai, Ansh!"
        } catch (e: Exception) {
            "Weather check karte waqt network error aaya: ${e.message}"
        }
    }

    // 2. WIKIPEDIA INSTANT KNOWLEDGE (Wikipedia REST API - Zero Auth)
    suspend fun searchWikipedia(topic: String): String = withContext(Dispatchers.IO) {
        try {
            val cleanTopic = URLEncoder.encode(topic.trim().replace(" ", "_"), "UTF-8")
            val req = Request.Builder()
                .url("https://en.wikipedia.org/api/rest_v1/page/summary/$cleanTopic")
                .header("User-Agent", "AlyaAI-Android/2.0")
                .build()
            val resp = client.newCall(req).execute()
            if (!resp.isSuccessful) return@withContext "Wikipedia par '$topic' ka seedha article nahi mila."
            val json = JSONObject(resp.body?.string() ?: "{}")
            val title = json.optString("title", topic)
            val extract = json.optString("extract", "")
            if (extract.isBlank()) "Is topic par summary nahi mili."
            else "$title ke baare me: ${extract.take(450)}"
        } catch (e: Exception) {
            "Wikipedia se data laane me error aaya: ${e.message}"
        }
    }

    // 3. LIVE DICTIONARY & WORD MEANING (Free Dictionary API - Zero Auth)
    suspend fun defineWord(word: String): String = withContext(Dispatchers.IO) {
        try {
            val cleanWord = URLEncoder.encode(word.trim().lowercase(), "UTF-8")
            val req = Request.Builder()
                .url("https://api.dictionaryapi.dev/api/v2/entries/en/$cleanWord")
                .build()
            val resp = client.newCall(req).execute()
            if (!resp.isSuccessful) return@withContext "'$word' ka dictionary meaning nahi mila, Ansh."
            val arr = JSONArray(resp.body?.string() ?: "[]")
            val first = arr.optJSONObject(0) ?: return@withContext "Word definition empty hai."
            val meaningObj = first.optJSONArray("meanings")?.optJSONObject(0)
            val partOfSpeech = meaningObj?.optString("partOfSpeech", "") ?: ""
            val defObj = meaningObj?.optJSONArray("definitions")?.optJSONObject(0)
            val definition = defObj?.optString("definition", "") ?: ""
            val example = defObj?.optString("example", "") ?: ""
            buildString {
                append("'$word' ($partOfSpeech) ka matlab hai: $definition")
                if (example.isNotBlank()) append(" Example: \"$example\"")
            }
        } catch (e: Exception) {
            "Dictionary check fail hua: ${e.message}"
        }
    }

    // 4. CURRENCY & CRYPTO LIVE RATES (Frankfurter + CoinGecko - Zero Auth)
    suspend fun getCurrencyOrCrypto(query: String): String = withContext(Dispatchers.IO) {
        try {
            val q = query.lowercase()
            if (q.contains("bitcoin") || q.contains("btc") || q.contains("ethereum") || q.contains("eth") || q.contains("crypto")) {
                val req = Request.Builder()
                    .url("https://api.coingecko.com/api/v3/simple/price?ids=bitcoin,ethereum,solana&vs_currencies=inr,usd")
                    .build()
                val json = JSONObject(client.newCall(req).execute().body?.string() ?: "{}")
                val btcInr = json.optJSONObject("bitcoin")?.optLong("inr") ?: 0L
                val ethInr = json.optJSONObject("ethereum")?.optLong("inr") ?: 0L
                return@withContext "Live Crypto Rate: Bitcoin ₹$btcInr hai aur Ethereum ₹$ethInr chal raha hai, Ansh!"
            }

            val req = Request.Builder()
                .url("https://api.frankfurter.app/latest?from=USD&to=INR,EUR,GBP,JPY")
                .build()
            val json = JSONObject(client.newCall(req).execute().body?.string() ?: "{}")
            val rates = json.optJSONObject("rates") ?: return@withContext "Currency rate nahi mil paaya."
            val inr = rates.optDouble("INR", 0.0)
            val eur = rates.optDouble("EUR", 0.0)
            "Live Forex Rate: 1 US Dollar abhi ₹$inr Indian Rupees ke barabar hai (1 USD = $eur EUR)."
        } catch (e: Exception) {
            "Rate fetch karne me error aaya: ${e.message}"
        }
    }

    // 5. SCAM & PHISHING LINK GUARD (URLhaus Malware Database - Zero Auth)
    suspend fun checkUrlSafety(urlToCheck: String): String = withContext(Dispatchers.IO) {
        try {
            val formBody = FormBody.Builder().add("url", urlToCheck.trim()).build()
            val req = Request.Builder()
                .url("https://urlhaus-api.abuse.ch/v1/url/")
                .post(formBody)
                .build()
            val json = JSONObject(client.newCall(req).execute().body?.string() ?: "{}")
            val status = json.optString("query_status", "")
            when (status) {
                "ok" -> {
                    val threat = json.optString("threat", "malware/phishing")
                    "KHATRA ANSH! Ye link URLhaus malware database me pakda gaya hai ($threat). Isko bilkul open mat karna!"
                }
                "no_results" -> "Safe lag raha hai, Ansh — is link par koi known malware ya phishing report nahi mili."
                else -> "Link scan status: $status"
            }
        } catch (e: Exception) {
            "Link security check fail hua: ${e.message}"
        }
    }

    // 6. ANIME QUOTES, JOKES, FACTS & ADVICE (AnimeChan / Official Joke / Cat & Dog Facts / AdviceSlip - Zero Auth)
    suspend fun getEntertainmentItem(type: String): String = withContext(Dispatchers.IO) {
        try {
            when (type.lowercase()) {
                "anime" -> {
                    val req = Request.Builder().url("https://api.animechan.io/v1/quotes/random").build()
                    val json = JSONObject(client.newCall(req).execute().body?.string() ?: "{}")
                    val data = json.optJSONObject("data")
                    val quote = data?.optString("content", "") ?: ""
                    val charName = data?.optJSONObject("character")?.optString("name", "Anime Character") ?: ""
                    if (quote.isNotBlank()) "\"$quote\" — $charName" else "Kabhi haar mat maano, Ansh — har hero pehle gir kar hi uthta hai!"
                }
                "joke" -> {
                    val req = Request.Builder().url("https://official-joke-api.appspot.com/random_joke").build()
                    val json = JSONObject(client.newCall(req).execute().body?.string() ?: "{}")
                    val setup = json.optString("setup", "")
                    val punchline = json.optString("punchline", "")
                    "$setup ... $punchline"
                }
                "fact" -> {
                    val req = Request.Builder().url("https://uselessfacts.jsph.pl/api/v2/facts/random?language=en").build()
                    val json = JSONObject(client.newCall(req).execute().body?.string() ?: "{}")
                    "Ek mast fact suno: ${json.optString("text", "")}"
                }
                else -> {
                    val req = Request.Builder().url("https://api.adviceslip.com/advice").build()
                    val json = JSONObject(client.newCall(req).execute().body?.string() ?: "{}")
                    val advice = json.optJSONObject("slip")?.optString("advice", "") ?: ""
                    "Meri ek advice suno, Ansh: $advice"
                }
            }
        } catch (e: Exception) {
            "Hamesha khush raho aur apne sapno par focus karo, Ansh!"
        }
    }

    // 7. INSTANT QR CODE GENERATOR URL (QRServer / GoQR - Zero Auth)
    fun buildQrCodeImageUrl(content: String): String {
        val encoded = URLEncoder.encode(content.trim(), "UTF-8")
        return "https://api.qrserver.com/v1/create-qr-code/?size=512x512&data=$encoded"
    }

    // 8. IP & NETWORK DIAGNOSTICS (IPify + IP-API - Zero Auth)
    suspend fun getNetworkInfo(): String = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("http://ip-api.com/json/").build()
            val json = JSONObject(client.newCall(req).execute().body?.string() ?: "{}")
            val ip = json.optString("query", "Unknown")
            val isp = json.optString("isp", "Unknown ISP")
            val city = json.optString("city", "Patna")
            "Tumhara public IP $ip hai, network provider $isp hai aur location $city dikh rahi hai."
        } catch (e: Exception) {
            "Network info abhi fetch nahi ho paayi."
        }
    }

    // 9. OFFLINE CLASS 10 CBSE FORMULA & REVISION BANK (Zero Internet Needed)
    fun getClass10Formula(topicQuery: String): String {
        val q = topicQuery.lowercase()
        return when {
            q.contains("light") || q.contains("mirror") || q.contains("lens") ->
                "Class 10 Light Formulas: Mirror formula: 1/f = 1/v + 1/u | Magnification m = -v/u = h'/h | Lens formula: 1/f = 1/v - 1/u | Power P = 1/f (in meters, unit Dioptre) | Snell's Law: n = sin(i)/sin(r)."
            q.contains("electric") || q.contains("ohm") || q.contains("current") || q.contains("resistance") ->
                "Class 10 Electricity Formulas: V = IR (Ohm's Law) | R = ρL/A | Series: Rs = R1 + R2 + R3 | Parallel: 1/Rp = 1/R1 + 1/R2 | Power P = VI = I²R = V²/R | Heat H = I²Rt (Joule's Law)."
            q.contains("trigo") || q.contains("sin") || q.contains("cos") ->
                "Class 10 Trigonometry Identities: sin²θ + cos²θ = 1 | 1 + tan²θ = sec²θ | 1 + cot²θ = cosec²θ | tanθ = sinθ/cosθ."
            q.contains("quadratic") || q.contains("discriminant") ->
                "Class 10 Quadratic Equation (ax² + bx + c = 0): Discriminant D = b² - 4ac | Roots x = (-b ± √D) / 2a. Agar D > 0 toh 2 real distinct roots, D = 0 toh 2 equal roots."
            q.contains("ap") || q.contains("arithmetic") ->
                "Class 10 Arithmetic Progression (AP): nth term an = a + (n - 1)d | Sum of n terms Sn = (n/2)[2a + (n - 1)d] = (n/2)(a + l)."
            q.contains("circle") || q.contains("sphere") || q.contains("cylinder") || q.contains("cone") ->
                "Class 10 Mensuration: Circle Area = πr², Circumference = 2πr | Cylinder Volume = πr²h, CSA = 2πrh | Cone Volume = (1/3)πr²h, CSA = πrl | Sphere Volume = (4/3)πr³, SA = 4πr²."
            q.contains("acid") || q.contains("ph") || q.contains("chemical") ->
                "Class 10 Chemistry Key Notes: pH < 7 Acidic, pH = 7 Neutral, pH > 7 Basic | Baking Soda: NaHCO3 | Washing Soda: Na2CO3·10H2O | Plaster of Paris: CaSO4·½H2O."
            else ->
                "Class 10 CBSE Offline Vault Ready! Mujhse Light, Electricity, Trigonometry, Quadratic, AP, Mensuration, ya Chemistry formulas pooch sakte ho, Ansh!"
        }
    }

    // 10. OFFLINE MATH & UNIT EVALUATOR (Zero Internet Needed)
    fun evaluateOfflineMath(expression: String): String {
        return try {
            val clean = expression.lowercase()
                .replace("x", "*")
                .replace("×", "*")
                .replace("÷", "/")
                .replace("[^0-9+\\-*/().^%]".toRegex(), "")
            if (clean.isBlank()) return "Math expression samajh nahi aaya."
            val result = simpleEval(clean)
            if (result % 1.0 == 0.0) "Answer hai: ${result.toLong()}"
            else "Answer hai: ${String.format("%.4f", result)}"
        } catch (e: Exception) {
            "Is calculation ko solve karne me dikkat aayi."
        }
    }

    private fun simpleEval(expr: String): Double {
        return object : Any() {
            var pos = -1
            var ch = 0
            fun nextChar() { ch = if (++pos < expr.length) expr[pos].code else -1 }
            fun eat(charToEat: Int): Boolean {
                while (ch == ' '.code) nextChar()
                if (ch == charToEat) { nextChar(); return true }
                return false
            }
            fun parse(): Double {
                nextChar()
                return parseExpression()
            }
            fun parseExpression(): Double {
                var x = parseTerm()
                while (true) {
                    x = when {
                        eat('+'.code) -> x + parseTerm()
                        eat('-'.code) -> x - parseTerm()
                        else -> return x
                    }
                }
            }
            fun parseTerm(): Double {
                var x = parseFactor()
                while (true) {
                    x = when {
                        eat('*'.code) -> x * parseFactor()
                        eat('/'.code) -> x / parseFactor()
                        else -> return x
                    }
                }
            }
            fun parseFactor(): Double {
                if (eat('+'.code)) return parseFactor()
                if (eat('-'.code)) return -parseFactor()
                var x: Double
                val startPos = pos
                if (eat('('.code)) {
                    x = parseExpression()
                    eat(')'.code)
                } else if (ch in '0'.code..'9'.code || ch == '.'.code) {
                    while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                    x = expr.substring(startPos, pos).toDouble()
                } else {
                    throw RuntimeException("Unexpected: " + ch.toChar())
                }
                if (eat('^'.code)) x = x.pow(parseFactor())
                return x
            }
        }.parse()
    }

    // 11. OFFLINE ON-DEVICE ML KIT OCR + QR/BARCODE SCANNER (Zero Internet Needed)
    suspend fun scanImageOffline(bitmap: Bitmap): String = suspendCancellableCoroutine { cont ->
        val image = InputImage.fromBitmap(bitmap, 0)
        val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val barcodeScanner = BarcodeScanning.getClient()

        textRecognizer.process(image)
            .addOnSuccessListener { visionText ->
                val detectedText = visionText.text.trim()
                barcodeScanner.process(image)
                    .addOnSuccessListener { barcodes ->
                        val qrData = barcodes.mapNotNull { it.rawValue }.joinToString(" | ")
                        val report = buildString {
                            if (qrData.isNotBlank()) append("QR/Barcode mila: $qrData\n")
                            if (detectedText.isNotBlank()) append("Image Text (OCR):\n$detectedText")
                            if (isEmpty()) append("Image me koi text ya QR code nahi mila.")
                        }
                        if (cont.isActive) cont.resume(report)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(detectedText.ifBlank { "Scan complete." })
                    }
            }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resume("Offline vision scan error: ${e.message}")
            }
    }

    suspend fun scanImageUriOffline(uri: Uri): String = suspendCancellableCoroutine { cont ->
        try {
            val image = InputImage.fromFilePath(context, uri)
            val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            textRecognizer.process(image)
                .addOnSuccessListener { visionText ->
                    if (cont.isActive) cont.resume(visionText.text.trim().ifBlank { "Image me text nahi mila." })
                }
                .addOnFailureListener { e ->
                    if (cont.isActive) cont.resume("URI scan error: ${e.message}")
                }
        } catch (e: Exception) {
            if (cont.isActive) cont.resume("Image load error: ${e.message}")
        }
    }
}
