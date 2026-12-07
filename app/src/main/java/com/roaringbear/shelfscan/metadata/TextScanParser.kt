package com.roaringbear.shelfscan.metadata

/**
 * Turns raw on-device OCR text (from a photo of a cover or copyright page) into a
 * small set of candidate fields. Deliberately conservative: it only reports what
 * it can see, and the UI asks for a title search rather than inventing data.
 */
object TextScanParser {

    data class ScanText(
        val isbns: List<String> = emptyList(),
        val titleGuess: String? = null,
        val authorGuess: String? = null
    )

    private val isbn13Regex = Regex("""(?<!\d)(97[89](?:[-\s]?\d){10})(?!\d)""")
    private val isbn10Regex = Regex("""(?<!\d)(\d(?:[-\s]?\d){8}[-\s]?[\dXx])(?!\d)""")
    private val byLineRegex = Regex("""(?i)^(?:by|written by|author:)\s+(.{2,80})$""")
    private val noiseRegex = Regex("""(?i)^(isbn|copyright|©|all rights|printed in|first published)""")

    fun parse(rawText: String): ScanText {
        val text = rawText.replace('\u00A0', ' ')
        val isbnMatches = (isbn13Regex.findAll(text) + isbn10Regex.findAll(text))
            .map { it.value }
            .mapNotNull { Isbn.toIsbn13(it) }
            .distinct()
            .toList()

        val lines = text.split('\n')
            .map { it.trim().replace(Regex("""\s{2,}"""), " ") }
            .filter { it.length in 3..120 }

        val title = lines.firstOrNull { line ->
            line.any { it.isLetter() } &&
                !noiseRegex.containsMatchIn(line) &&
                !byLineRegex.matches(line) &&
                line.count { it.isDigit() } <= line.length / 3
        }

        val author = lines.asSequence()
            .mapNotNull { byLineRegex.find(it)?.groupValues?.getOrNull(1)?.trim() }
            .firstOrNull { it.isNotBlank() }

        return ScanText(isbns = isbnMatches, titleGuess = title, authorGuess = author)
    }
}
