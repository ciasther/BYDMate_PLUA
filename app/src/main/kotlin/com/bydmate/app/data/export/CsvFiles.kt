package com.bydmate.app.data.export

import java.io.File
import java.io.IOException
import java.time.LocalDate

object CsvFiles {
    /** Atomically writes `bydmate_<kind>_<date>.csv` (or `_2`, `_3`... when taken) into [dir]. */
    fun write(dir: File, kind: String, date: LocalDate, bytes: ByteArray): File {
        if (!dir.exists()) dir.mkdirs()
        val base = "bydmate_${kind}_$date"
        var file = File(dir, "$base.csv")
        var n = 2
        while (file.exists()) {
            file = File(dir, "${base}_$n.csv")
            n++
        }
        val tmp = File(dir, ".${file.name}.tmp")
        try {
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(file)) throw IOException("cannot rename ${tmp.name} to ${file.name}")
        } finally {
            tmp.delete()
        }
        return file
    }
}
