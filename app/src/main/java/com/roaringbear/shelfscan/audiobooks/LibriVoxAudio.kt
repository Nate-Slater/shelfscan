package com.roaringbear.shelfscan.audiobooks

import com.roaringbear.shelfscan.freecopies.FreeCopy
import com.roaringbear.shelfscan.util.HttpClient
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLEncoder

/**
 * Turns a LibriVox result into playable mp3 URLs.
 *
 * LibriVox items live on archive.org; the details page is HTML, so the track
 * list comes from the item's JSON metadata endpoint:
 *   https://archive.org/metadata/<identifier>
 * Every mp3 is then served from https://archive.org/download/<identifier>/<file>,
 * which supports range requests, so MediaPlayer can stream and seek.
 */
class LibriVoxAudio(private val http: HttpClient) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /** Resolves a catalogue result; null when it is not a LibriVox item. */
    suspend fun resolve(copy: FreeCopy): Audiobook? {
        val id = copy.identifier ?: identifierFromUrl(copy.url) ?: return null
        return resolveIdentifier(id, copy.title)
    }

    /** Resolves a bare archive.org identifier. */
    suspend fun resolveIdentifier(identifier: String, fallbackTitle: String? = null): Audiobook? {
        val id = identifier.trim()
        if (id.isBlank()) return null
        val url = "https://archive.org/metadata/${encodePath(id)}"
        val body = http.getText(url) ?: return null
        val response = runCatching { json.decodeFromString<ArchiveMetadata>(body) }.getOrNull()
            ?: return null
        val files = response.files.orEmpty()
        val title = response.metadata?.title?.takeIf { it.isNotBlank() }
            ?: fallbackTitle
            ?: id
        val tracks = mp3Tracks(files, id)
        if (tracks.isEmpty()) return null
        return Audiobook(identifier = id, title = title, tracks = tracks)
    }

    /** Public domain LibriVox items are always identifer `..._librivox` style. */
    private fun identifierFromUrl(url: String): String? {
        val marker = "/details/"
        val index = url.indexOf(marker)
        if (index < 0) return null
        return url.substring(index + marker.length)
            .substringBefore('?')
            .substringBefore('/')
            .takeIf { it.isNotBlank() }
    }

    private fun mp3Tracks(files: List<ArchiveFile>, identifier: String): List<AudioTrack> {
        val mp3s = files.filter { file ->
            val name = file.name ?: return@filter false
            name.endsWith(".mp3", ignoreCase = true) && !name.startsWith("__ia_thumb")
        }
        val names = mp3s.mapNotNull { it.name }
        // Some items carry the same chapter at several bitrates; keep one copy.
        val lowerQuality = names.filter { it.contains("_64kb.", ignoreCase = true) || it.contains("_128kb.", ignoreCase = true) }
            .map { it.substringBeforeLast('_', missingDelimiterValue = "") }
            .toSet()
        val chosen = mp3s.filter { file ->
            val name = file.name ?: return@filter false
            val stem = name.substringBeforeLast('_', missingDelimiterValue = "")
            if (name.contains("_64kb.", true) || name.contains("_128kb.", true)) {
                // Keep the low-bitrate copy only when the base file is absent.
                stem !in names.map { it.removeSuffix(".mp3") }
            } else {
                true
            }
        }.ifEmpty { mp3s }
        if (lowerQuality.isEmpty() && chosen.isEmpty()) return emptyList()

        return chosen
            .distinctBy { it.name }
            .sortedWith(compareBy({ it.track ?: Int.MAX_VALUE }, { it.name.orEmpty() }))
            .mapNotNull { file ->
                val name = file.name ?: return@mapNotNull null
                AudioTrack(
                    title = file.title?.takeIf { it.isNotBlank() }
                        ?: chapterLabel(file, name),
                    url = "https://archive.org/download/${encodePath(identifier)}/${encodePath(name)}"
                )
            }
    }

    private fun chapterLabel(file: ArchiveFile, name: String): String {
        val track = file.track ?: file.name?.substringAfterLast('_', "")?.take(4)?.toIntOrNull()
        return if (track != null && track > 0) "Chapter $track" else name.removeSuffix(".mp3")
    }

    /** Encodes a path segment for a URL; spaces must be %20, not '+'. */
    private fun encodePath(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20").replace("%2F", "/")

    // ------------------------------------------------------------------- payloads

    @Serializable
    private data class ArchiveMetadata(
        val files: List<ArchiveFile>? = null,
        val metadata: ArchiveItemMetadata? = null
    )

    @Serializable
    private data class ArchiveItemMetadata(
        val title: String? = null
    )

    @Serializable
    private data class ArchiveFile(
        val name: String? = null,
        val title: String? = null,
        val track: Int? = null,
        val format: String? = null,
        @SerialName("source") val source: String? = null
    )
}
