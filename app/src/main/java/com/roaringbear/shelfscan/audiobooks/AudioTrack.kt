package com.roaringbear.shelfscan.audiobooks

/** One streamable chapter of a LibriVox recording. */
data class AudioTrack(
    val title: String,
    val url: String
)

/** A resolved audiobook: an ordered list of tracks that MediaPlayer can stream. */
data class Audiobook(
    val identifier: String,
    val title: String,
    val tracks: List<AudioTrack>
) {
    val isEmpty: Boolean get() = tracks.isEmpty()
}
