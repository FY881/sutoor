package app.sutoor.reader.tts

/** What ReaderTts reads before every sentence (#90–#93, #97). Built by [TrackDReader.ttsConfig]. */
data class TtsConfig(
    val lexicon: Lexicon = Lexicon(emptyList()),
    val skipFootnotes: Boolean = true,
    val skipHeadings: Boolean = false,
    val langSwitch: Boolean = true,
    val sentenceHighlight: Boolean = true,
    /** Voice name for a language tag (per-book voice first, then the default Arabic voice); null = engine default. */
    val voiceFor: (String?) -> String? = { null },
)

/** Lets the media notification / lock screen / headset drive the reader's TTS (#94). */
interface TtsControls {
    val playing: Boolean
    val title: String
    val subtitle: String
    fun toggle()
    fun next()
    fun prev()
    fun stop()
}

object TtsBridge {
    @Volatile var controls: TtsControls? = null
    @Volatile var bookId: Long = -1
}
