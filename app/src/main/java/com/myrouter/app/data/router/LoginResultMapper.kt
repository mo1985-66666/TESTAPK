package com.myrouter.app.data.router

import com.myrouter.app.R
import org.json.JSONObject

enum class LoginResultCode(val code: Int) {
    SUCCESS(0),
    ALREADY_LOGGED_IN(1),
    TOO_MANY_ATTEMPTS(2),
    ACCOUNT_DISABLED(3),
    WRONG_CREDENTIALS(4),
    ACCOUNT_UNAVAILABLE(9),
    LOGIN_FAILED(100)
}

object LoginResultMapper {

    fun fromCode(code: Int?): LoginResultCode = when (code) {
        0 -> LoginResultCode.SUCCESS
        1 -> LoginResultCode.ALREADY_LOGGED_IN
        2 -> LoginResultCode.TOO_MANY_ATTEMPTS
        3 -> LoginResultCode.ACCOUNT_DISABLED
        4 -> LoginResultCode.WRONG_CREDENTIALS
        9 -> LoginResultCode.ACCOUNT_UNAVAILABLE
        100 -> LoginResultCode.LOGIN_FAILED
        else -> LoginResultCode.LOGIN_FAILED
    }

    fun fromHintText(hint: String?): LoginResultCode {
        val text = hint?.lowercase().orEmpty()
        return when {
            text.contains("already") || text.contains("another user") || text.contains("in use") || text.contains("مسجل") ->
                LoginResultCode.ALREADY_LOGGED_IN
            text.contains("too many") || text.contains("locked") || text.contains("attempts") || text.contains("wait") || text.contains("محاولات") ->
                LoginResultCode.TOO_MANY_ATTEMPTS
            text.contains("disabled") || text.contains("معط") ->
                LoginResultCode.ACCOUNT_DISABLED
            text.contains("unavailable") || text.contains("غير متاح") ->
                LoginResultCode.ACCOUNT_UNAVAILABLE
            text.contains("wrong") || text.contains("invalid") || text.contains("incorrect") || text.contains("password") || text.contains("خطأ") ->
                LoginResultCode.WRONG_CREDENTIALS
            else -> LoginResultCode.LOGIN_FAILED
        }
    }

    fun extractLoginResultCode(rawJson: String): Int? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val root = JSONObject(rawJson)
            if (root.has("login_result")) {
                root.opt("login_result")?.toString()?.toIntOrNull()
            } else {
                root.optJSONObject("data")
                    ?.opt("login_result")
                    ?.toString()
                    ?.toIntOrNull()
            }
        }.getOrNull()
    }

    fun toMessageResId(result: LoginResultCode): Int = when (result) {
        LoginResultCode.SUCCESS -> R.string.status_connected
        LoginResultCode.ALREADY_LOGGED_IN -> R.string.err_login_already_in_use
        LoginResultCode.TOO_MANY_ATTEMPTS -> R.string.err_login_locked
        LoginResultCode.ACCOUNT_DISABLED -> R.string.err_login_disabled
        LoginResultCode.WRONG_CREDENTIALS -> R.string.err_login_wrong_creds
        LoginResultCode.ACCOUNT_UNAVAILABLE -> R.string.err_login_unavailable
        LoginResultCode.LOGIN_FAILED -> R.string.err_login_failed
    }
}
