package com.agorevski.haymaker.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Crash-safe small-file persistence: write to `<name>.tmp`, fsync, keep the previous version as
 * `<name>.bak`, then atomically rename into place. Readers fall back to `.bak` if the main file is
 * missing or fails validation (e.g. power loss mid-write left a truncated file).
 */
object AtomicFileStore {

    @Throws(IOException::class)
    fun write(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        val bak = File(file.parentFile, file.name + ".bak")
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }
        if (file.exists()) {
            if (bak.exists() && !bak.delete()) throw IOException("cannot delete $bak")
            if (!file.renameTo(bak)) throw IOException("cannot back up $file")
        }
        if (!tmp.renameTo(file)) {
            // Restore the previous version so readers never see nothing.
            if (bak.exists()) bak.renameTo(file)
            throw IOException("cannot rename $tmp -> $file")
        }
    }

    /** Reads [file], or its backup when the primary is missing/invalid per [isValid]. */
    fun read(file: File, isValid: (String) -> Boolean = { true }): String? {
        val bak = File(file.parentFile, file.name + ".bak")
        for (candidate in listOf(file, bak)) {
            if (!candidate.isFile) continue
            val text = try { candidate.readText(Charsets.UTF_8) } catch (_: IOException) { continue }
            if (text.isNotBlank() && isValid(text)) return text
        }
        return null
    }

    fun delete(file: File) {
        file.delete()
        File(file.parentFile, file.name + ".bak").delete()
        File(file.parentFile, file.name + ".tmp").delete()
    }
}
