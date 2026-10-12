package app.sutoor.reader.formats

import app.sutoor.reader.convert.BookContent

/** [track-a] CHM (#50) placeholder until the ITSF/LZX reader lands. */
object Chm {
    fun convert(bytes: ByteArray, title: String): BookContent = throw FormatRouter.Unsupported("chm")
}
