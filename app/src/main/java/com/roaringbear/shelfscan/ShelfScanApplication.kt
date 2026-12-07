package com.roaringbear.shelfscan

import android.app.Application
import com.roaringbear.shelfscan.audiobooks.AudioPlayer
import com.roaringbear.shelfscan.audiobooks.LibriVoxAudio
import com.roaringbear.shelfscan.data.BookRepository
import com.roaringbear.shelfscan.data.LibraryStore
import com.roaringbear.shelfscan.freecopies.FreeCopyFinder
import com.roaringbear.shelfscan.metadata.MetadataResolver
import com.roaringbear.shelfscan.util.HttpClient
import java.io.File

/**
 * Hand-rolled service locator. The app has exactly one of each service and no
 * per-screen construction, so a DI framework would add build time and nothing else.
 */
object Services {

    lateinit var repository: BookRepository
        private set
    lateinit var metadata: MetadataResolver
        private set
    lateinit var freeCopies: FreeCopyFinder
        private set
    lateinit var librivoxAudio: LibriVoxAudio
        private set
    lateinit var audioPlayer: AudioPlayer
        private set

    fun init(app: Application) {
        if (::repository.isInitialized) return
        val http = HttpClient()
        val libraryFile = File(app.filesDir, "library.json")
        repository = BookRepository(LibraryStore(libraryFile))
        metadata = MetadataResolver(http)
        freeCopies = FreeCopyFinder(http)
        librivoxAudio = LibriVoxAudio(http)
        audioPlayer = AudioPlayer(app)
    }
}

class ShelfScanApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Services.init(this)
    }
}
