package com.roaringbear.shelfscan.freecopies

/** A free, legally distributable copy found on a public-domain host. */
data class FreeCopy(
    val title: String,
    val creator: String? = null,
    val provider: String,
    val format: FreeFormat,
    val url: String,
    val note: String? = null,
    /** archive.org item id, when this copy can be streamed in the app. */
    val identifier: String? = null
)

enum class FreeFormat(val label: String) {
    EBOOK("ebook"),
    AUDIOBOOK("audiobook"),
    TEXT("full text")
}