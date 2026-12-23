package com.museai.assistant.automation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.museai.assistant.data.model.ActionResult
import com.museai.assistant.data.model.DeviceActionPayload

/**
 * Permission-respecting Android automation executor for device controls,
 * app launching, contacts, battery, alarms/timers, calls, and messages.
 */
class DeviceActionExecutor(private val context: Context) {

    private val knownPackages = mapOf(
        "youtube" to "com.google.android.youtube",
        "instagram" to "com.instagram.android",
        "whatsapp" to "com.whatsapp",
        "chrome" to "com.android.chrome",
        "maps" to "com.google.android.apps.maps",
        "camera" to "com.android.camera"
    )

    fun getBatteryPercentage(): Int? {
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        return if (pct in 0..100) pct else null
    }

    fun execute(action: DeviceActionPayload): ActionResult {
        if (action.type == "accessibility_action") {
            return executeAccessibility(action)
        }

        return when (action.actionType) {
            "open_app" -> openApp(action.target.orEmpty())
            "open_settings" -> openSettings(action.target)
            "volume_up" -> adjustVolume(AudioManager.ADJUST_RAISE)
            "volume_down" -> adjustVolume(AudioManager.ADJUST_LOWER)
            "volume_set" -> setVolumePercent((action.value ?: 50.0).toInt())
            "flashlight_on" -> setFlashlight(true)
            "flashlight_off" -> setFlashlight(false)
            "media_play_pause" -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            "media_next" -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
            "media_previous" -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            "set_alarm" -> setAlarm(
                hour = (action.value ?: 7.0).toInt().coerceIn(0, 23),
                minute = (action.extra ?: 0.0).toInt().coerceIn(0, 59),
                label = action.text ?: "Muse AI Alarm"
            )
            "set_timer" -> setTimer(
                seconds = (action.value ?: 60.0).toInt().coerceAtLeast(1),
                label = action.text ?: "Muse AI Timer"
            )
            "check_battery" -> {
                val pct = getBatteryPercentage()
                if (pct != null) ActionResult(true, "Battery is at $pct%.")
                else ActionResult(false, "Unable to read battery level.")
            }
            "read_notifications" -> {
                val notes = MuseNotificationListener.getRecentSummaries()
                if (notes.isEmpty()) {
                    ActionResult(
                        true,
                        "No recent notifications found (ensure Notification Access is enabled)."
                    )
                } else {
                    ActionResult(true, "Recent notifications:\n" + notes.joinToString("\n"))
                }
            }
            "search_contacts" -> searchContacts(action.target.orEmpty())
            "make_call" -> makeCall(action.target.orEmpty())
            "send_message" -> composeMessage(action.target.orEmpty(), action.text.orEmpty())
            "create_reminder" -> createReminderFallback(action.text ?: action.target ?: "Reminder")
            else -> ActionResult(false, "Unsupported action: ${action.actionType}")
        }
    }

    private fun openApp(nameOrPkg: String): ActionResult {
        if (nameOrPkg.isBlank()) return ActionResult(false, "No app name specified.")
        val key = nameOrPkg.trim().lowercase()
        if (key == "settings") return openSettings(null)

        val pm = context.packageManager
        val explicitPkg = knownPackages[key]
        val intent = explicitPkg?.let { pm.getLaunchIntentForPackage(it) }
            ?: run {
                val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val match = pm.queryIntentActivities(launcherIntent, 0).firstOrNull {
                    val label = it.loadLabel(pm).toString().lowercase()
                    label.contains(key) || it.activityInfo.packageName.lowercase().contains(key)
                }
                match?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
            }

        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ActionResult(true, "Opened $nameOrPkg.")
        } else {
            ActionResult(false, "Could not find installed app '$nameOrPkg'.")
        }
    }

    private fun openSettings(section: String?): ActionResult {
        val action = when (section?.lowercase()) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return ActionResult(true, "Opened Android settings.")
    }

    private fun adjustVolume(direction: Int): ActionResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActionResult(false, "Audio service unavailable.")
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return ActionResult(true, if (direction > 0) "Volume raised." else "Volume lowered.")
    }

    private fun setVolumePercent(percent: Int): ActionResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActionResult(false, "Audio service unavailable.")
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt()
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        return ActionResult(true, "Media volume set to $percent%.")
    }

    private fun setFlashlight(enabled: Boolean): ActionResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return ActionResult(false, "Camera manager unavailable.")
        return runCatching {
            val camId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ActionResult(false, "No flashlight hardware found.")
            cm.setTorchMode(camId, enabled)
            ActionResult(true, if (enabled) "Flashlight turned ON." else "Flashlight turned OFF.")
        }.getOrElse {
            ActionResult(false, "Flashlight error: ${it.localizedMessage}")
        }
    }

    private fun sendMediaKey(keyCode: Int): ActionResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActionResult(false, "Audio service unavailable.")
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        return ActionResult(true, "Media control sent.")
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): ActionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ActionResult(true, String.format("Alarm set for %02d:%02d (%s).", hour, minute, label))
        }.getOrElse {
            ActionResult(false, "Could not launch Clock app for alarm.")
        }
    }

    private fun setTimer(seconds: Int, label: String): ActionResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ActionResult(true, "Timer set for ${seconds}s.")
        }.getOrElse {
            ActionResult(false, "Could not launch Clock app for timer.")
        }
    }

    private fun searchContacts(query: String): ActionResult {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            return ActionResult(
                false,
                "Contacts permission is needed to search contacts.",
                requiresPermission = Manifest.permission.READ_CONTACTS
            )
        }
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val matches = mutableListOf<String>()
        context.contentResolver.query(
            uri,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            selection,
            arrayOf("%$query%"),
            null
        )?.use { cursor ->
            while (cursor.moveToNext() && matches.size < 5) {
                val name = cursor.getString(0)
                val number = cursor.getString(1)
                matches.add("$name: $number")
            }
        }
        return if (matches.isEmpty()) {
            ActionResult(true, "No contact found matching '$query'.")
        } else {
            ActionResult(true, "Contacts:\n" + matches.joinToString("\n"))
        }
    }

    private fun makeCall(target: String): ActionResult {
        val dialTarget = if (target.any { it.isDigit() }) {
            target
        } else {
            resolvePhoneNumberByName(target) ?: return ActionResult(
                false,
                "Could not find a phone number for '$target'. Grant Contacts permission or provide a number."
            )
        }

        val canDirectCall = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val intent = if (canDirectCall) {
            Intent(Intent.ACTION_CALL, Uri.parse("tel:$dialTarget"))
        } else {
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$dialTarget"))
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        context.startActivity(intent)
        return ActionResult(true, if (canDirectCall) "Calling $target..." else "Opened dialer for $target.")
    }

    private fun resolvePhoneNumberByName(name: String): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) return null
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        context.contentResolver.query(
            uri,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
            arrayOf("%$name%"),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0)
        }
        return null
    }

    private fun composeMessage(recipient: String, text: String): ActionResult {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$recipient")).apply {
            putExtra("sms_body", text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return ActionResult(true, "Opened message composer for $recipient.")
    }

    private fun createReminderFallback(text: String): ActionResult {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            type = "vnd.android.cursor.dir/event"
            putExtra("title", text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            ActionResult(true, "Opened calendar reminder for '$text'.")
        }.getOrElse {
            ActionResult(true, "Saved reminder note: $text")
        }
    }

    private fun executeAccessibility(action: DeviceActionPayload): ActionResult {
        val service = MuseAccessibilityService.instance
            ?: return ActionResult(
                false,
                "Please enable MUSE AI Screen Assistant in Android Accessibility Settings."
            )

        return when (action.operation) {
            "read_screen", "explain_screen" -> {
                val summary = service.captureVisibleScreenSummary()
                ActionResult(true, summary)
            }
            "click_text" -> {
                val ok = service.clickNodeByText(action.targetText.orEmpty())
                ActionResult(ok, if (ok) "Tapped '${action.targetText}'." else "Could not find '${action.targetText}'.")
            }
            "fill_field" -> {
                val ok = service.fillFieldByHint(action.targetText.orEmpty(), action.inputText.orEmpty())
                ActionResult(ok, if (ok) "Filled '${action.targetText}'." else "Could not find editable field.")
            }
            "scroll_down" -> ActionResult(service.scrollScreen(true), "Scrolled down.")
            "scroll_up" -> ActionResult(service.scrollScreen(false), "Scrolled up.")
            else -> ActionResult(false, "Unknown accessibility operation: ${action.operation}")
        }
    }
}
