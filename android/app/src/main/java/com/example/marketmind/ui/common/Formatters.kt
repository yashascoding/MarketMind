package com.example.marketmind.ui.common

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {

    private const val INR_PER_USD = 84.5
    private val indianSymbols = DecimalFormatSymbols(Locale.forLanguageTag("en-IN"))
    private val usSymbols = DecimalFormatSymbols(Locale.US)
    private val currencyFormat = DecimalFormat("##,##,##0.00", indianSymbols)
    private val wholeInrFormat = DecimalFormat("##,##,##0", indianSymbols)
    private val wholeUsdFormat = DecimalFormat("#,##0", usSymbols)
    private val percentFormat = DecimalFormat("+0.00%;-0.00%", indianSymbols)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())

    fun formatPrice(value: Double?, currencyCode: String = "INR"): String {
        if (value == null) return "—"
        return if (currencyCode == "USD") {
            val usd = value / INR_PER_USD
            "$" + DecimalFormat("#,##0.00", usSymbols).format(usd)
        } else {
            "₹" + currencyFormat.format(value)
        }
    }

    fun formatCapital(amountInr: Double, currencyCode: String = "INR", compact: Boolean = false): String {
        val sign = if (amountInr < 0) "-" else ""
        val absInr = abs(amountInr)
        if (currencyCode == "USD") {
            val usd = absInr / INR_PER_USD
            return if (compact && usd >= 1_000.0) {
                String.format(Locale.US, "%s$%.1fk", sign, usd / 1_000.0)
            } else {
                "$sign$" + wholeUsdFormat.format(usd)
            }
        }
        return if (compact && absInr >= 100_000.0) {
            if (absInr >= 10_000_000.0) {
                String.format(Locale.US, "%s₹%.2fCr", sign, absInr / 10_000_000.0)
            } else {
                String.format(Locale.US, "%s₹%.2fL", sign, absInr / 100_000.0)
            }
        } else {
            "${sign}₹" + wholeInrFormat.format(absInr)
        }
    }

    fun formatIndex(value: Double?): String {
        if (value == null) return "—"
        return currencyFormat.format(value)
    }

    fun formatPercent(value: Double?): String {
        if (value == null) return "0.00%"
        val pct = value / 100.0
        return percentFormat.format(pct)
    }

    fun formatTimestamp(timestampMs: Long?): String {
        if (timestampMs == null || timestampMs <= 0) {
            return timeFormat.format(Date())
        }
        return timeFormat.format(Date(timestampMs))
    }

    fun formatDate(timestampMs: Long?): String {
        if (timestampMs == null || timestampMs <= 0) return "—"
        return dateFormat.format(Date(timestampMs))
    }
}
