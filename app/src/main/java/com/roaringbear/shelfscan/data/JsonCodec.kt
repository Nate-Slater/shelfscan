package com.roaringbear.shelfscan.data

import kotlinx.serialization.json.Json

/** Single configured JSON codec. Tolerant of extra fields so older libraries keep loading. */
internal object JsonCodec {
    val instance: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        prettyPrint = true
    }
}
