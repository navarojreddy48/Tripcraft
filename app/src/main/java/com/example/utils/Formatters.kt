package com.example.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToLong

object Formatters {
    const val DEFAULT_CURRENCY_CODE = "INR"
    const val DEFAULT_CURRENCY_SYMBOL = "₹"

    /**
     * Formats monetary values using Indian numbering rules (en-IN) by default:
     * ₹500, ₹1,500, ₹12,500, ₹1,25,000, ₹10,00,000.
     * Omits .00 for whole rupee values and preserves 2 decimals when fractional paise exist.
     */
    fun formatCurrency(amount: Double, currencyCode: String = DEFAULT_CURRENCY_CODE): String {
        val code = currencyCode.ifBlank { DEFAULT_CURRENCY_CODE }.uppercase(Locale.US)
        val isNegative = amount < -0.004
        val paise = (abs(amount) * 100.0).roundToLong()
        val rupees = paise / 100L
        val fraction = (paise % 100L).toInt()
        val symbol = when (code) {
            "INR" -> DEFAULT_CURRENCY_SYMBOL
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            else -> "$code "
        }
        val grouped = if (code == "INR") formatIndianGrouping(rupees) else formatWesternGrouping(rupees)
        val decimalSuffix = if (fraction == 0) "" else String.format(Locale.US, ".%02d", fraction)
        val sign = if (isNegative) "-" else ""
        return "$sign$symbol$grouped$decimalSuffix"
    }

    /**
     * Exact Indian numbering grouping: 500 -> "500", 1500 -> "1,500",
     * 12500 -> "12,500", 125000 -> "1,25,000", 1000000 -> "10,00,000".
     */
    fun formatIndianGrouping(wholeAmount: Long): String {
        val digits = abs(wholeAmount).toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val chunks = mutableListOf<String>()
        var idx = rest.length
        while (idx > 0) {
            val start = (idx - 2).coerceAtLeast(0)
            chunks.add(rest.substring(start, idx))
            idx = start
        }
        return chunks.reversed().joinToString(",") + "," + lastThree
    }

    private fun formatWesternGrouping(wholeAmount: Long): String {
        val digits = abs(wholeAmount).toString()
        return digits.reversed().chunked(3).joinToString(",").reversed()
    }

    /**
     * Compact Indian currency formatter (Lakhs / Crores for large totals).
     */
    fun formatCompactCurrency(amount: Double, currencyCode: String = DEFAULT_CURRENCY_CODE): String {
        val code = currencyCode.ifBlank { DEFAULT_CURRENCY_CODE }.uppercase(Locale.US)
        if (code != "INR") {
            return formatCurrency(amount, code)
        }
        val sign = if (amount < -0.004) "-" else ""
        val absVal = abs(amount)
        return when {
            absVal >= 10_000_000.0 -> String.format(Locale.US, "%s₹%.2fCr", sign, absVal / 10_000_000.0)
            absVal >= 100_000.0 -> String.format(Locale.US, "%s₹%.2fL", sign, absVal / 100_000.0)
            else -> formatCurrency(amount, DEFAULT_CURRENCY_CODE)
        }
    }

    /** Backward-compatible alias used across existing summary tiles. */
    fun formatCompactAmount(amount: Double, currencyCode: String = DEFAULT_CURRENCY_CODE): String =
        formatCompactCurrency(amount, currencyCode)

    fun formatDuration(minutes: Int): String {
        if (minutes <= 0) return "Flexible"
        val hrs = minutes / 60
        val mins = minutes % 60
        return when {
            hrs > 0 && mins > 0 -> "${hrs}h ${mins}m"
            hrs > 0 -> "${hrs}h"
            else -> "${mins}m"
        }
    }

    /** Backward-compatible alias. */
    fun formatDurationMinutes(minutes: Int): String = formatDuration(minutes)

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }

    fun initials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "TP"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.US)
            else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.US)
        }
    }

    private val utcTimestampPatterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm'Z'",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX"
    )

    private fun parseUtcTimestamp(raw: String): Date? {
        val trimmed = raw.trim()
        val utc = TimeZone.getTimeZone("UTC")
        for (pattern in utcTimestampPatterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    if (!pattern.contains("XXX")) {
                        timeZone = utc
                    }
                }.parse(trimmed)
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    fun formatRelativeTime(raw: String?, timeZone: TimeZone = TimeZone.getDefault()): String {
        if (raw.isNullOrBlank()) return "Just now"
        val parsed = parseUtcTimestamp(raw)
        if (parsed != null) {
            return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
                this.timeZone = timeZone
            }.format(parsed)
        }
        val cleaned = raw.replace("T", " ").substringBefore(".").removeSuffix("Z")
        return if (cleaned.length > 16) cleaned.take(16) else cleaned
    }

    /** Backward-compatible alias. */
    fun shortTimestamp(raw: String?, timeZone: TimeZone = TimeZone.getDefault()): String =
        formatRelativeTime(raw, timeZone)

    fun formatMillisShort(epochMillis: Long): String {
        if (epochMillis <= 0L) return "Not set"
        return try {
            val fmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)
            fmt.format(Date(epochMillis))
        } catch (_: Exception) {
            "Scheduled"
        }
    }

    /**
     * Checks whether an ISO date string (YYYY-MM-DD) is strictly before today's UTC date.
     */
    fun isDatePastToday(isoDate: String?): Boolean {
        if (isoDate.isNullOrBlank()) return false
        val trimmed = isoDate.trim()
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(trimmed)) return false
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            val todayStr = fmt.format(Date())
            trimmed < todayStr
        } catch (_: Exception) {
            false
        }
    }
}
