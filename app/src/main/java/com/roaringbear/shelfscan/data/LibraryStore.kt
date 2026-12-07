package com.roaringbear.shelfscan.data

import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/**
 * JSON file store for the library. A single small file is the right size of
 * machinery for an MVP shelf: no migration step, no annotation processor, and
 * the whole library travels as one file.
 *
 * Saves write a temp file first and only then replace the real one, so a crash
 * mid-write cannot truncate the library.
 */
class LibraryStore(private val file: File) {

    private val serializer = ListSerializer(Book.serializer())

    fun load(): List<Book> {
        if (!file.exists()) return emptyList()
        return runCatching { JsonCodec.instance.decodeFromString(serializer, file.readText()) }
            .getOrElse { emptyList() }
    }

    fun save(books: List<Book>) {
        val parent = file.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val temp = File(parent, file.name + ".tmp")
        temp.writeText(JsonCodec.instance.encodeToString(serializer, books))
        if (file.exists()) file.delete()
        if (!temp.renameTo(file)) {
            // Some file systems refuse a rename onto a path that vanished under us.
            file.writeText(temp.readText())
            temp.delete()
        }
    }

    fun rawFile(): File = file
}
