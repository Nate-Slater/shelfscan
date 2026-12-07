package com.roaringbear.shelfscan.data

/**
 * Physical condition of the copy on the shelf. [resaleFactor] is the fraction of
 * the cover price a used copy typically recovers; it feeds the heuristic
 * estimator in `value/ValueEstimator.kt` and is intentionally a single
 * documented constant per grade rather than a black box.
 */
enum class Condition(val label: String, val resaleFactor: Double) {
    NEW("New", 0.62),
    LIKE_NEW("Like new", 0.55),
    VERY_GOOD("Very good", 0.45),
    GOOD("Good", 0.33),
    FAIR("Fair", 0.20),
    POOR("Poor", 0.08);

    companion object {
        fun fromName(name: String?): Condition =
            entries.firstOrNull { it.name == name } ?: GOOD
    }
}
