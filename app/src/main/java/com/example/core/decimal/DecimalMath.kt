package com.example.core.decimal

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Exact decimal arithmetic utility for financial accounting.
 * Strictly prohibits Float/Double anywhere in accounting calculations.
 */
object DecimalMath {
    const val INTERNAL_SCALE = 4
    const val RATE_SCALE = 6
    val ROUNDING: RoundingMode = RoundingMode.HALF_UP

    val ZERO: BigDecimal = BigDecimal.ZERO.setScale(INTERNAL_SCALE, ROUNDING)
    val ONE: BigDecimal = BigDecimal.ONE.setScale(RATE_SCALE, ROUNDING)

    fun parseOrZero(raw: String?): BigDecimal {
        if (raw.isNullOrBlank()) return ZERO
        val cleaned = raw.trim().replace(",", "")
        return try {
            BigDecimal(cleaned).setScale(INTERNAL_SCALE, ROUNDING)
        } catch (_: NumberFormatException) {
            ZERO
        }
    }

    fun parseStrict(raw: String): BigDecimal {
        val cleaned = raw.trim().replace(",", "")
        return BigDecimal(cleaned).setScale(INTERNAL_SCALE, ROUNDING)
    }

    fun parseRateStrict(raw: String): BigDecimal {
        val cleaned = raw.trim().replace(",", "")
        return BigDecimal(cleaned).setScale(RATE_SCALE, ROUNDING)
    }

    fun scaleAmount(value: BigDecimal, decimals: Int = INTERNAL_SCALE): BigDecimal =
        value.setScale(decimals, ROUNDING)

    fun scaleRate(value: BigDecimal): BigDecimal =
        value.setScale(RATE_SCALE, ROUNDING)

    fun convertToBase(
        foreignAmount: BigDecimal,
        exchangeRate: BigDecimal,
        baseDecimals: Int = 2
    ): BigDecimal {
        val raw = foreignAmount.multiply(exchangeRate)
        return raw.setScale(baseDecimals, ROUNDING).setScale(INTERNAL_SCALE, ROUNDING)
    }

    fun isZero(value: BigDecimal): Boolean = value.compareTo(BigDecimal.ZERO) == 0

    fun isPositive(value: BigDecimal): Boolean = value.compareTo(BigDecimal.ZERO) > 0

    fun isNegative(value: BigDecimal): Boolean = value.compareTo(BigDecimal.ZERO) < 0

    fun isBalanced(totalDebit: BigDecimal, totalCredit: BigDecimal): Boolean =
        totalDebit.compareTo(totalCredit) == 0 && isPositive(totalDebit)

    fun sum(values: Iterable<BigDecimal>): BigDecimal {
        var total = ZERO
        for (v in values) {
            total = total.add(v)
        }
        return total.setScale(INTERNAL_SCALE, ROUNDING)
    }

    fun formatMoney(value: BigDecimal, decimals: Int = 2, currencySymbol: String? = null): String {
        val scaled = value.setScale(decimals, ROUNDING)
        val symbols = DecimalFormatSymbols(Locale.US).apply {
            groupingSeparator = ','
            decimalSeparator = '.'
        }
        val pattern = if (decimals > 0) {
            "#,##0." + "0".repeat(decimals)
        } else {
            "#,##0"
        }
        val formatted = DecimalFormat(pattern, symbols).format(scaled)
        return if (currencySymbol.isNullOrBlank()) formatted else "$formatted $currencySymbol"
    }

    fun formatRate(rate: BigDecimal): String {
        val stripped = rate.stripTrailingZeros()
        val displayScale = maxOf(2, stripped.scale().coerceAtMost(RATE_SCALE))
        return rate.setScale(displayScale, ROUNDING).toPlainString()
    }
}
