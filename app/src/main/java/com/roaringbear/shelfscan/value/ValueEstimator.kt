package com.roaringbear.shelfscan.value

import com.roaringbear.shelfscan.data.Condition
import kotlin.math.roundToInt

/**
 * Heuristic resale estimate for one physical copy.
 *
 * This is deliberately transparent: a base retail figure, a condition factor and
 * a small age uplift, all documented below. It is an *estimate*, not a sold-price
 * comp — the UI says so and links to real sold listings. Real comps would need a
 * marketplace API key, which is left as a pluggable follow-up rather than
 * guessed at here.
 */
object ValueEstimator {

    private const val DEFAULT_TRADE_PAPERBACK = 14.0
    private const val DEFAULT_HARDCOVER = 24.0
    private const val DEFAULT_ANTIQUE = 18.0
    private const val HARDCOVER_PAGE_THRESHOLD = 420
    private const val MAX_SENSIBLE_LIST_PRICE = 400.0

    enum class Confidence { HIGH, MEDIUM, LOW }

    data class Estimate(
        val lowUsd: Double,
        val midUsd: Double,
        val highUsd: Double,
        val confidence: Confidence,
        val basis: String
    )

    fun estimate(
        listPriceUsd: Double?,
        condition: Condition,
        publishedYear: Int?,
        pageCount: Int?
    ): Estimate {
        val retail = listPriceUsd?.takeIf { it in 1.0..MAX_SENSIBLE_LIST_PRICE }
        val confidence: Confidence
        val base: Double
        val basis: String

        when {
            retail != null -> {
                base = retail
                confidence = Confidence.MEDIUM
                basis = "Publisher list price"
            }
            publishedYear != null && publishedYear < 1950 -> {
                base = DEFAULT_ANTIQUE
                confidence = Confidence.LOW
                basis = "Pre-1950 edition, no list price found"
            }
            pageCount != null && pageCount >= HARDCOVER_PAGE_THRESHOLD -> {
                base = DEFAULT_HARDCOVER
                confidence = Confidence.LOW
                basis = "Long-format edition, no list price found"
            }
            else -> {
                base = DEFAULT_TRADE_PAPERBACK
                confidence = Confidence.LOW
                basis = "Typical trade paperback, no list price found"
            }
        }

        val mid = base * condition.resaleFactor * ageUplift(publishedYear)
        return Estimate(
            lowUsd = roundCents(mid * 0.60),
            midUsd = roundCents(mid),
            highUsd = roundCents(mid * 1.50),
            confidence = confidence,
            basis = basis
        )
    }

    /** Older copies carry a small collectible premium even in used condition. */
    private fun ageUplift(year: Int?): Double = when {
        year == null -> 1.0
        year < 1900 -> 1.80
        year < 1950 -> 1.45
        year < 1980 -> 1.15
        else -> 1.0
    }

    private fun roundCents(value: Double): Double = (value * 100).roundToInt() / 100.0

    fun formatUsd(value: Double): String = "$" + String.format("%.2f", value)
}
