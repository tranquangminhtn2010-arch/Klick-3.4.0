package com.buzbuz.smartautoclicker.core.base

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

enum class AccessMode {
    LOCKED,
    GUEST,
    ADMIN,
}

sealed class KeyCheckResult {
    data class Success(val message: String, val isOffline: Boolean = false) : KeyCheckResult()
    data class Error(val message: String) : KeyCheckResult()
}

object AppAccessSession {

    private const val PREFS_NAME = "klick_access_prefs"
    private const val KEY_SAVED_LICENSE = "saved_license_key"
    private const val KEY_DEVICE_FALLBACK = "fallback_device_id"
    private const val KEY_LAST_ONLINE_OK_MS = "last_online_ok_ms"
    private const val KEY_EXPIRES_AT_MS = "expires_at_ms"
    private const val KEY_GRACE_HOURS = "offline_grace_hours"
    private const val KEY_BUNDLED_HASH = "bundled_tool_hash"

    private const val CHECK_API_URL = "https://key-web-gamma.vercel.app/api/check"
    private const val ADMIN_PASSWORD = "0812"

    private const val KEY_ADMIN_FAILS = "admin_pin_fails"
    private const val KEY_ADMIN_LOCK_UNTIL_MS = "admin_pin_lock_until_ms"
    private const val ADMIN_MAX_FAILS = 3
    private const val ADMIN_LOCK_DURATION_MS = 2L * 60L * 60L * 1000L

    @Volatile
    private var currentMode: AccessMode = AccessMode.LOCKED

    fun isUnlocked(): Boolean = currentMode != AccessMode.LOCKED

    fun isAdmin(): Boolean = currentMode == AccessMode.ADMIN

    fun lock() {
        currentMode = AccessMode.LOCKED
    }

    fun verifyAdminPassword(password: String): Boolean {
        return if (password == ADMIN_PASSWORD) {
            currentMode = AccessMode.ADMIN
            true
        } else {
            false
        }
    }

    /** Remaining time (ms) before the Admin passcode can be tried again, 0 if it is not locked. */
    fun getAdminLockRemainingMs(context: Context): Long {
        val until = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_ADMIN_LOCK_UNTIL_MS, 0L)
        val remaining = until - System.currentTimeMillis()
        // A lock further away than the lock duration means the phone clock was moved back: cap it.
        return remaining.coerceIn(0L, ADMIN_LOCK_DURATION_MS)
    }

    /**
     * Checks a 4 digits Admin passcode. 3 wrong codes in a row lock the passcode for 2 hours.
     * @return the number of attempts left (>= 0) when wrong, -1 when correct, -2 when locked.
     */
    fun verifyAdminPin(context: Context, pin: String): Int {
        if (getAdminLockRemainingMs(context) > 0L) return -2

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (pin == ADMIN_PASSWORD) {
            prefs.edit().putInt(KEY_ADMIN_FAILS, 0).putLong(KEY_ADMIN_LOCK_UNTIL_MS, 0L).apply()
            currentMode = AccessMode.ADMIN
            return -1
        }

        val fails = prefs.getInt(KEY_ADMIN_FAILS, 0) + 1
        return if (fails >= ADMIN_MAX_FAILS) {
            prefs.edit()
                .putInt(KEY_ADMIN_FAILS, 0)
                .putLong(KEY_ADMIN_LOCK_UNTIL_MS, System.currentTimeMillis() + ADMIN_LOCK_DURATION_MS)
                .apply()
            0
        } else {
            prefs.edit().putInt(KEY_ADMIN_FAILS, fails).apply()
            ADMIN_MAX_FAILS - fails
        }
    }

    /**
     * Expiration date of the last validated key, in epoch milliseconds.
     * 0 when the server did not give any expiration date (or no key was validated yet).
     */
    fun getKeyExpiresAtMs(context: Context): Long {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_EXPIRES_AT_MS, 0L)
    }

    fun getSavedGuestKey(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SAVED_LICENSE, "") ?: ""
    }

    fun getImportedBundledHash(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_BUNDLED_HASH, "") ?: ""
    }

    fun setImportedBundledHash(context: Context, hash: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BUNDLED_HASH, hash)
            .apply()
    }

    fun verifyGuestKey(
        context: Context,
        rawKey: String,
        onResult: (KeyCheckResult) -> Unit,
    ) {
        val appContext = context.applicationContext
        val key = rawKey.trim().uppercase(Locale.US)
        val mainHandler = Handler(Looper.getMainLooper())

        if (key.isEmpty()) {
            onResult(KeyCheckResult.Error("Vui lòng nhập key."))
            return
        }

        val deviceId = getOrCreateDeviceId(appContext)
        Thread {
            val result = checkKeyBlocking(appContext, key, deviceId)
            mainHandler.post { onResult(result) }
        }.start()
    }

    private fun checkKeyBlocking(context: Context, key: String, deviceId: String): KeyCheckResult {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedKey = prefs.getString(KEY_SAVED_LICENSE, "") ?: ""
        val lastOnlineOkMs = prefs.getLong(KEY_LAST_ONLINE_OK_MS, 0L)
        val savedExpiresMs = prefs.getLong(KEY_EXPIRES_AT_MS, 0L)
        val savedGraceHours = prefs.getLong(KEY_GRACE_HOURS, 6L).coerceAtLeast(1L)

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(CHECK_API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
            }

            val payload = JSONObject().apply {
                put("key", key)
                put("device", deviceId)
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val bodyText = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }

            val json = try {
                if (bodyText.isNotBlank()) JSONObject(bodyText) else JSONObject()
            } catch (_: Exception) {
                JSONObject()
            }

            val hasOkFlag = if (json.has("ok")) json.optBoolean("ok", false)
            else if (json.has("valid")) json.optBoolean("valid", false)
            else true

            if (status in 200..299 && hasOkFlag) {
                val graceHours = json.optLong("offline_grace_hours", 6L).coerceAtLeast(1L)
                val expiresRaw = json.optString("expires_at", json.optString("expiresAt", ""))
                val expiresMs = parseIsoUtcMillis(expiresRaw)

                prefs.edit()
                    .putString(KEY_SAVED_LICENSE, key)
                    .putLong(KEY_LAST_ONLINE_OK_MS, System.currentTimeMillis())
                    .putLong(KEY_EXPIRES_AT_MS, expiresMs)
                    .putLong(KEY_GRACE_HOURS, graceHours)
                    .apply()

                currentMode = AccessMode.GUEST
                return KeyCheckResult.Success("Key hợp lệ")
            }

            if (status in 400..499 || (status in 200..299 && !hasOkFlag)) {
                if (key == savedKey) {
                    prefs.edit().remove(KEY_LAST_ONLINE_OK_MS).apply()
                }
                val errMsg = json.optString("error")
                    .ifBlank { json.optString("message") }
                    .ifBlank { "Key không hợp lệ, đã khóa hoặc hết hạn (mã $status)." }
                return KeyCheckResult.Error(errMsg)
            }

            return tryOfflineGrace(
                key = key,
                savedKey = savedKey,
                lastOnlineOkMs = lastOnlineOkMs,
                savedExpiresMs = savedExpiresMs,
                graceHours = savedGraceHours,
                fallbackError = "Máy chủ lỗi (HTTP $status). Vui lòng thử lại sau.",
            )
        } catch (_: Exception) {
            return tryOfflineGrace(
                key = key,
                savedKey = savedKey,
                lastOnlineOkMs = lastOnlineOkMs,
                savedExpiresMs = savedExpiresMs,
                graceHours = savedGraceHours,
                fallbackError = "Không có kết nối mạng để kiểm tra key.",
            )
        } finally {
            conn?.disconnect()
        }
    }

    private fun tryOfflineGrace(
        key: String,
        savedKey: String,
        lastOnlineOkMs: Long,
        savedExpiresMs: Long,
        graceHours: Long,
        fallbackError: String,
    ): KeyCheckResult {
        val now = System.currentTimeMillis()
        val graceLimitMs = graceHours * 3_600_000L
        val withinGrace = key == savedKey &&
            lastOnlineOkMs > 0L &&
            now >= lastOnlineOkMs &&
            (now - lastOnlineOkMs) <= graceLimitMs &&
            (savedExpiresMs == 0L || now < savedExpiresMs)

        return if (withinGrace) {
            currentMode = AccessMode.GUEST
            KeyCheckResult.Success("Đang chạy tạm ngoại tuyến (tối đa $graceHours giờ)", isOffline = true)
        } else {
            KeyCheckResult.Error(fallbackError)
        }
    }

    private fun getOrCreateDeviceId(context: Context): String {
        val androidId = try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        } catch (_: Exception) {
            null
        }
        if (!androidId.isNullOrBlank() && androidId != "9774d56d682e549c") {
            return androidId
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_FALLBACK, null)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_DEVICE_FALLBACK, generated).apply()
        return generated
    }

    private fun parseIsoUtcMillis(raw: String): Long {
        if (raw.isBlank()) return 0L
        return try {
            var cleaned = raw.trim().replace("+00:00", "Z")
            val dotIdx = cleaned.indexOf('.')
            if (dotIdx != -1) {
                val zIdx = cleaned.indexOf('Z', dotIdx)
                cleaned = if (zIdx != -1) {
                    cleaned.substring(0, dotIdx) + "Z"
                } else {
                    cleaned.substring(0, dotIdx)
                }
            }
            val pattern = if (cleaned.endsWith("Z")) "yyyy-MM-dd'T'HH:mm:ss'Z'" else "yyyy-MM-dd'T'HH:mm:ss"
            SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(cleaned)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }
}
