package com.example.utils

import androidx.core.net.toUri

object ValidationUtils {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean {
        return email.trim().matches(EMAIL_REGEX)
    }

    fun isValidPassword(password: String): Boolean {
        return password.length >= 6
    }

    fun isValidAmount(raw: String): Boolean {
        val value = raw.toDoubleOrNull() ?: return false
        return value > 0.0 && value <= 10_000_000.0
    }

    fun isValidServerUrl(rawUrl: String, allowLocalDebugHttp: Boolean): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return false
        val uri = try {
            trimmed.toUri()
        } catch (_: Exception) {
            return false
        }
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        if (host.isBlank()) return false
        return when (scheme) {
            "https" -> true
            "http" -> allowLocalDebugHttp && (
                host == "10.0.2.2" ||
                    host == "localhost" ||
                    host == "127.0.0.1" ||
                    host.startsWith("192.168.") ||
                    host.startsWith("10.")
                )
            else -> false
        }
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }
}
