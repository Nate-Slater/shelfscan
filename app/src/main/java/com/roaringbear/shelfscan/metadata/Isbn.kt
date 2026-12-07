package com.roaringbear.shelfscan.metadata

/**
 * ISBN helpers. Pure Kotlin with no Android dependencies so it can be unit tested
 * on the JVM.
 *
 * Every ISBN that reaches the library is stored as a 13 digit ISBN so that
 * duplicates coming from a 10 digit barcode and a 13 digit barcode collapse into
 * the same record.
 */
object Isbn {

    /** Strips separators and returns a valid 10 or 13 digit ISBN, or null. */
    fun normalize(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.filter { it.isDigit() || it == 'X' || it == 'x' }.uppercase()
        return when (cleaned.length) {
            10 -> if (isValidIsbn10(cleaned)) cleaned else null
            13 -> if (isValidIsbn13(cleaned)) cleaned else null
            else -> null
        }
    }

    /** Converts any valid ISBN to its 13 digit form; returns null when invalid. */
    fun toIsbn13(raw: String?): String? {
        val normalized = normalize(raw) ?: return null
        return if (normalized.length == 13) normalized else isbn10To13(normalized)
    }

    fun isValidIsbn10(isbn: String): Boolean {
        if (isbn.length != 10) return false
        var sum = 0
        for (i in 0..9) {
            val char = isbn[i]
            val digit = when {
                char.isDigit() -> char - '0'
                (char == 'X' || char == 'x') && i == 9 -> 10
                else -> return false
            }
            sum += (10 - i) * digit
        }
        return sum % 11 == 0
    }

    fun isValidIsbn13(isbn: String): Boolean {
        if (isbn.length != 13) return false
        if (isbn.any { !it.isDigit() }) return false
        var sum = 0
        for (i in 0..12) {
            val digit = isbn[i] - '0'
            sum += if (i % 2 == 0) digit else digit * 3
        }
        return sum % 10 == 0
    }

    fun isbn10To13(isbn10: String): String? {
        if (!isValidIsbn10(isbn10)) return null
        val body = "978" + isbn10.substring(0, 9)
        var sum = 0
        for (i in body.indices) {
            val digit = body[i] - '0'
            sum += if (i % 2 == 0) digit else digit * 3
        }
        val check = (10 - (sum % 10)) % 10
        return body + check
    }

    /** Formats a 13 digit ISBN as 978-0-…-…-… for display. Not a full range table. */
    fun pretty(isbn: String?): String {
        if (isbn == null || isbn.length != 13) return isbn.orEmpty()
        return "${isbn.substring(0, 3)}-${isbn.substring(3, 4)}-${isbn.substring(4, 9)}-${isbn.substring(9, 12)}-${isbn.substring(12)}"
    }
}
