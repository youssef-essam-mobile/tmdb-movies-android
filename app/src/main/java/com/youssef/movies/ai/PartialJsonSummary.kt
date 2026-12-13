package com.youssef.movies.ai

/**
 * Pulls the `summary` field out of a JSON answer that is still arriving.
 *
 * The streamed text is a JSON object in pieces, so it is not parseable until the last byte. This
 * keeps the text that has arrived so far and reads the summary string out of it, decoding escapes
 * only when they are complete: a `\` or a `\u0645` cut in half is dropped instead of shown.
 *
 * The first `"summary"` in the text is the key, because the answer schema puts the summary first.
 */
class PartialJsonSummary {

    private val text = StringBuilder()

    /** Everything received so far, for the final parse once the stream ends. */
    val rawText: String get() = text.toString()

    /** The summary as far as it has arrived. Empty until the key and its opening quote are in. */
    val summary: String get() = extract(text.toString())

    fun append(delta: String) {
        text.append(delta)
    }

    companion object {

        private const val KEY = "\"summary\""

        fun extract(json: String): String {
            val keyAt = json.indexOf(KEY)
            if (keyAt < 0) return ""

            var index = keyAt + KEY.length
            while (index < json.length && json[index].isWhitespace()) index++
            if (index >= json.length || json[index] != ':') return ""
            index++
            while (index < json.length && json[index].isWhitespace()) index++
            if (index >= json.length || json[index] != '"') return ""
            index++

            val out = StringBuilder()
            while (index < json.length) {
                val char = json[index]
                when {
                    char == '"' -> return out.toString()
                    char == '\\' -> {
                        if (index + 1 >= json.length) return out.toString()
                        when (val escape = json[index + 1]) {
                            'n' -> { out.append('\n'); index += 2 }
                            't' -> { out.append('\t'); index += 2 }
                            'r' -> { out.append('\r'); index += 2 }
                            'b' -> { out.append('\b'); index += 2 }
                            'f' -> { out.append('\u000C'); index += 2 }
                            '"' -> { out.append('"'); index += 2 }
                            '\\' -> { out.append('\\'); index += 2 }
                            '/' -> { out.append('/'); index += 2 }
                            'u' -> {
                                // A four-digit escape can be split across two events: wait for it.
                                if (index + 6 > json.length) return out.toString()
                                val code = json.substring(index + 2, index + 6).toIntOrNull(16)
                                    ?: return out.toString()
                                out.append(code.toChar())
                                index += 6
                            }
                            else -> { out.append(escape); index += 2 }
                        }
                    }
                    else -> { out.append(char); index++ }
                }
            }
            return out.toString()
        }
    }
}
