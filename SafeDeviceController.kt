package com.example.controls

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import com.example.model.MapTravelMode
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed class ControlResult {
    data class Success(val message: String) : ControlResult()
    data class Failure(val message: String) : ControlResult()
}

class SafeDeviceController(private val context: Context) {

    fun openMapsSearch(query: String): ControlResult {
        val trimmed = query.trim().ifBlank { "nearby places" }
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchWithFallback(geoIntent, webIntent, "Opening Google Maps for \"$trimmed\"")
    }

    fun openDirections(
        destination: String,
        origin: String = "",
        mode: MapTravelMode = MapTravelMode.DRIVE,
    ): ControlResult {
        val dest = destination.trim()
        if (dest.isBlank()) {
            return ControlResult.Failure("Please enter a destination first.")
        }
        val encodedDest = URLEncoder.encode(dest, StandardCharsets.UTF_8.name())
        val encodedOrigin = origin.trim().takeIf { it.isNotBlank() }?.let {
            URLEncoder.encode(it, StandardCharsets.UTF_8.name())
        }
        val navIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("google.navigation:q=$encodedDest&mode=${mode.navFlag}"),
        ).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val webUrl = buildString {
            append("https://www.google.com/maps/dir/?api=1")
            if (encodedOrigin != null) {
                append("&origin=").append(encodedOrigin)
            }
            append("&destination=").append(encodedDest)
            append("&travelmode=").append(mode.webMode)
        }
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (encodedOrigin != null) {
            launchSingle(webIntent, "Opening route from \"$origin\" to \"$dest\"")
        } else {
            launchWithFallback(navIntent, webIntent, "Opening ${mode.label.lowercase()} directions to \"$dest\"")
        }
    }

    fun openGoogleSearch(query: String): ControlResult {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            return ControlResult.Failure("Enter a search query first.")
        }
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=$encoded"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSingle(intent, "Opening Google Search for \"$trimmed\"")
    }

    fun openUrl(url: String): ControlResult {
        val safeUrl = url.trim()
        if (!safeUrl.startsWith("https://") && !safeUrl.startsWith("http://")) {
            return ControlResult.Failure("Invalid web link.")
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSingle(intent, "Opening link in browser")
    }

    fun toggleFlashlight(enable: Boolean): ControlResult {
        return try {
            val cameraManager = context.getSystemService(CameraManager::class.java)
                ?: return ControlResult.Failure("Camera service unavailable.")
            val torchCameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ControlResult.Failure("No flashlight hardware available on this device.")

            cameraManager.setTorchMode(torchCameraId, enable)
            ControlResult.Success(if (enable) "Flashlight turned on." else "Flashlight turned off.")
        } catch (e: Exception) {
            ControlResult.Failure(e.localizedMessage ?: "Unable to toggle flashlight.")
        }
    }

    fun setAlarm(hour: Int = 7, minute: Int = 0, label: String = "Samia Alarm"): ControlResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSingle(intent, "Opening Clock to set alarm")
    }

    fun setTimer(seconds: Int = 300, label: String = "Samia Timer"): ControlResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSingle(intent, "Opening Clock timer (5 min)")
    }

    fun openDialer(): ControlResult {
        val intent = Intent(Intent.ACTION_DIAL).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSingle(intent, "Opening phone dialer")
    }

    fun openMessagesApp(): ControlResult {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSingle(intent, "Opening Messages app")
    }

    fun openCameraApp(): ControlResult {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSingle(intent, "Opening Camera app")
    }

    fun openCalculatorApp(): ControlResult {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_CALCULATOR)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSingle(intent, "Opening Calculator")
    }

    fun openMusicApp(): ControlResult {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_APP_MUSIC)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSingle(intent, "Opening Music app")
    }

    fun openYouTube(): ControlResult {
        val appIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")).apply {
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchWithFallback(appIntent, webIntent, "Opening YouTube")
    }

    fun openCalendarEvent(title: String = "Event with Samia"): ControlResult {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSingle(intent, "Opening Calendar")
    }

    fun openEmailComposer(): ControlResult {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSingle(intent, "Opening email app")
    }

    fun openWifiSettings(): ControlResult {
        return launchSingle(
            Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            "Opening Wi-Fi settings",
        )
    }

    fun openBluetoothSettings(): ControlResult {
        return launchSingle(
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            "Opening Bluetooth settings",
        )
    }

    fun openDisplaySettings(): ControlResult {
        return launchSingle(
            Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            "Opening Display settings",
        )
    }

    fun openSoundSettings(): ControlResult {
        return launchSingle(
            Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            "Opening Sound settings",
        )
    }

    fun openAppSettings(): ControlResult {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchSingle(intent, "Opening Samia AI app settings")
    }

    private fun launchSingle(intent: Intent, successMessage: String): ControlResult {
        return try {
            context.startActivity(intent)
            ControlResult.Success(successMessage)
        } catch (_: Exception) {
            ControlResult.Failure("No compatible app is available on this device.")
        }
    }

    private fun launchWithFallback(
        primary: Intent,
        fallback: Intent,
        successMessage: String,
    ): ControlResult {
        return try {
            context.startActivity(primary)
            ControlResult.Success(successMessage)
        } catch (_: Exception) {
            launchSingle(fallback, successMessage)
        }
    }
}
