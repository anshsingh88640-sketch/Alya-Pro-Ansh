package com.ansh.alya

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat

class JarvisHardwareController(private val context: Context) {

    fun toggleTorch(enable: Boolean): String {
        return try {
            val camManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = camManager.cameraIdList.firstOrNull { id ->
                camManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "Is phone me flashlight hardware nahi mila, Ansh."
            camManager.setTorchMode(cameraId, enable)
            if (enable) "Torch on kar di hai, Ansh!" else "Torch band kar di hai."
        } catch (e: Exception) {
            "Flashlight control karne me dikkat aayi: ${e.message}"
        }
    }

    @SuppressLint("MissingPermission")
    fun toggleBluetooth(enable: Boolean): String {
        return try {
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = btManager?.adapter ?: return "Bluetooth hardware available nahi hai."
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
            ) {
                openSystemPanel(Settings.ACTION_BLUETOOTH_SETTINGS)
                return "Bluetooth permission ke liye settings khol di hai, wahan se allow kar do."
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                openSystemPanel(Settings.ACTION_BLUETOOTH_SETTINGS)
                return "Android 13+ security ki wajah se Bluetooth panel khol diya hai, Ansh."
            }
            @Suppress("DEPRECATION")
            val ok = if (enable) adapter.enable() else adapter.disable()
            if (ok) {
                if (enable) "Bluetooth on kar diya hai!" else "Bluetooth off kar diya hai!"
            } else {
                openSystemPanel(Settings.ACTION_BLUETOOTH_SETTINGS)
                "Bluetooth settings khol di hain."
            }
        } catch (e: Exception) {
            openSystemPanel(Settings.ACTION_BLUETOOTH_SETTINGS)
            "Bluetooth panel khol diya hai, Ansh."
        }
    }

    fun openWifiPanel(): String {
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Settings.Panel.ACTION_WIFI
        } else {
            Settings.ACTION_WIFI_SETTINGS
        }
        openSystemPanel(action)
        return "Wi-Fi control panel khol diya hai!"
    }

    fun setBrightness(percent: Int): String {
        if (!Settings.System.canWrite(context)) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return "Brightness badalne ke liye 'Modify system settings' permission on kar do, Ansh."
        }
        val clamped = percent.coerceIn(5, 100)
        val value = (clamped * 255) / 100
        Settings.System.putInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        )
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
        return "Screen brightness $clamped percent par set kar di hai."
    }

    fun adjustVolume(mode: String): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return when (mode.lowercase()) {
            "up", "increase", "badhao" -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                "Media volume badha diya hai."
            }
            "down", "decrease", "kam" -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                "Media volume kam kar diya hai."
            }
            "max", "full" -> {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, max, AudioManager.FLAG_SHOW_UI)
                "Volume full kar diya hai, Ansh!"
            }
            "mute", "silent" -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                "Phone mute kar diya hai."
            }
            else -> "Volume adjust kar diya hai."
        }
    }

    fun setDoNotDisturb(enable: Boolean): String {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return "DND mode ke liye Do Not Disturb access allow kar do, Ansh."
        }
        nm.setInterruptionFilter(
            if (enable) NotificationManager.INTERRUPTION_FILTER_PRIORITY
            else NotificationManager.INTERRUPTION_FILTER_ALL
        )
        return if (enable) "Do Not Disturb on kar diya hai, ab padhai par focus karo!" else "Do Not Disturb off kar diya hai."
    }

    fun setAlarm(hour: Int, minute: Int, label: String = "Alya Alarm"): String {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            val formattedMin = String.format("%02d", minute.coerceIn(0, 59))
            "$hour:$formattedMin ka alarm set kar diya hai, Ansh!"
        } catch (e: Exception) {
            "Alarm set nahi ho paaya: ${e.message}"
        }
    }

    fun setTimer(seconds: Int, label: String = "Alya Focus Timer"): String {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(5))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            "${seconds / 60} minute ${seconds % 60} second ka timer chalu kar diya hai!"
        } catch (e: Exception) {
            "Timer start nahi ho paaya."
        }
    }

    fun callContactByName(queryName: String): String {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED
        ) {
            return "Call lagane ke liye Contacts aur Phone permission allow karo, Ansh."
        }
        val cleanQuery = queryName.trim()
        var matchedName: String? = null
        var matchedNumber: String? = null

        val cursor = context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$cleanQuery%"),
            null
        )

        cursor?.use {
            if (it.moveToFirst()) {
                matchedName = it.getString(0)
                matchedNumber = it.getString(1)
            }
        }

        if (matchedNumber.isNullOrBlank()) {
            return "Contacts me '$cleanQuery' naam ka koi number nahi mila, Ansh."
        }

        val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$matchedNumber")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(callIntent)
        return "$matchedName ko call laga rahi hoon, Ansh!"
    }

    fun playOnYouTube(query: String): String {
        val intent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            "YouTube par '$query' search karke chala rahi hoon!"
        } catch (e: Exception) {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(webIntent)
            "Browser me YouTube par '$query' khol diya hai!"
        }
    }

    fun searchWeb(query: String): String {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
        return "Google par '$query' search kar diya hai, Ansh!"
    }

    fun getBatteryReport(): String {
        val statusIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = statusIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = statusIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        return if (isCharging) {
            "Phone abhi $pct percent charged hai aur charging par laga hua hai, Ansh!"
        } else {
            "Abhi battery $pct percent bachi hai${if (pct < 20) ", jaldi charger laga lo warna main so jaungi!" else "."}"
        }
    }

    private fun openSystemPanel(action: String) {
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(intent)
    }
}
