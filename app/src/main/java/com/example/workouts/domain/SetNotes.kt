package com.example.workouts.domain

/**
 * A set's note is one string (`SetEntry.note`), so the backup format and the Keep-style export
 * stay as they are. The app writes it as tokens joined by " · ": "hard" or "easy", "drop set",
 * then any free text. Notes imported from Keep ("was hard to do 7", "+ drop set till failure")
 * are recognised by their words and left untouched unless the user edits them.
 */
object SetNotes {
    enum class Feel(val label: String) { EASY("easy"), HARD("hard") }

    /** `feelInText` / `dropInText`: the flag comes from the free text itself, not a token. */
    data class Parsed(val feel: Feel?, val drop: Boolean, val text: String, val feelInText: Boolean, val dropInText: Boolean)

    const val DROP = "drop set"
    private const val SEP = " · "
    private val notHard = Regex("""\bnot\s+(?:that\s+|so\s+|too\s+|very\s+)?(?:hard|tough)\b""", RegexOption.IGNORE_CASE)
    private val hardWord = Regex("""\b(?:hard|tough)\b""", RegexOption.IGNORE_CASE)
    private val easyWord = Regex("""\beasy\b""", RegexOption.IGNORE_CASE)
    private val dropWord = Regex("""\bdrop\b""", RegexOption.IGNORE_CASE)
    private val feelPhrase = Regex(
        """(?:\b(?:it\s+)?(?:was|felt|is)\s+)?(?:\b(?:very|really|veey|so|pretty|quite|kinda|not\s+that|not\s+so|not\s+too|not)\s+)?\b(?:hard|tough|easy)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val dropPhrase = Regex(
        """\+?\s*(?:\b(?:and|then|with|plus)\s+)?\bdrop\s*sets?\b(?:\s*(?:un?til|till|to)\s*(?:fail|failure))?""",
        RegexOption.IGNORE_CASE,
    )

    fun feelIn(text: String): Feel? = when {
        hardWord.containsMatchIn(text) && !notHard.containsMatchIn(text) -> Feel.HARD
        easyWord.containsMatchIn(text) -> Feel.EASY
        else -> null
    }

    fun dropIn(text: String): Boolean = dropWord.containsMatchIn(text)

    fun parse(note: String): Parsed {
        var feel: Feel? = null
        var drop = false
        val rest = mutableListOf<String>()
        note.split(SEP).map { it.trim() }.filter { it.isNotEmpty() }.forEach { part ->
            when (part.lowercase()) {
                Feel.HARD.label -> feel = Feel.HARD
                Feel.EASY.label -> feel = Feel.EASY
                DROP -> drop = true
                else -> rest += part
            }
        }
        val text = rest.joinToString(SEP)
        val textFeel = feelIn(text)
        val textDrop = dropIn(text)
        return Parsed(
            feel = feel ?: textFeel, drop = drop || textDrop, text = text,
            feelInText = feel == null && textFeel != null, dropInText = !drop && textDrop,
        )
    }

    /** Builds the stored note; strips a legacy phrase from the text only when the user changes that flag. */
    fun encode(feel: Feel?, drop: Boolean, text: String): String {
        var t = text.trim()
        val tokens = mutableListOf<String>()
        val textFeel = feelIn(t)
        if (feel == null) {
            if (textFeel != null) t = strip(t, feelPhrase)
        } else if (textFeel != feel) {
            if (textFeel != null) t = strip(t, feelPhrase)
            tokens += feel.label
        }
        if (!drop) {
            if (dropIn(t)) t = strip(t, dropPhrase)
        } else if (!dropIn(t)) {
            tokens += DROP
        }
        return (tokens + listOfNotNull(t.takeIf { it.isNotEmpty() })).joinToString(SEP).take(200)
    }

    /** "hard · drop set · left felt weak"; a legacy note reads as written. */
    fun display(note: String): String {
        val n = parse(note)
        return listOfNotNull(
            n.feel?.label?.takeIf { !n.feelInText },
            DROP.takeIf { n.drop && !n.dropInText },
            n.text.takeIf { it.isNotBlank() },
        ).joinToString(SEP)
    }

    private fun strip(text: String, phrase: Regex): String =
        phrase.replace(text, " ").replace(Regex("""\s+"""), " ").trim(' ', '-', ',', '+', '·', '.')
}
