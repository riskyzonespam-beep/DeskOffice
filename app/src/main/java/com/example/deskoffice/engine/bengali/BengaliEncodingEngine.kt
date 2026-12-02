package com.example.deskoffice.engine.bengali

import com.example.deskoffice.model.DocBlock
import com.example.deskoffice.model.OfficeDocument
import com.example.deskoffice.model.ParagraphBlock
import com.example.deskoffice.model.TableBlock

/**
 * Genuine bidirectional Bengali Unicode <-> Bijoy ANSI (SutonnyMJ) Encoding Conversion Engine.
 * Performs full cluster analysis, pre-base kar reordering (ি, ে, ৈ, ো, ৌ),
 * Ref (র্ -> ©) placement, fola mapping, and multi-consonant conjunct ligature conversion.
 */
object BengaliEncodingEngine {

    private const val HASANT = '\u09CD'
    private const val REF_CHAR = '©'

    private val PRE_KARS_UNICODE = setOf('\u09BF', '\u09C7', '\u09C8') // ি, ে, ৈ
    private const val KAR_AA = '\u09BE' // া
    private const val KAR_O = '\u09CB'  // ো -> ে + া
    private const val KAR_OU = '\u09CC' // ৌ -> ে + ৗ
    private const val AU_LENGTH_MARK = '\u09D7' // ৗ

    private val BENGALI_CONSONANTS = setOf(
        'ক', 'খ', 'গ', 'ঘ', 'ঙ',
        'চ', 'ছ', 'জ', 'ঝ', 'ঞ',
        'ট', 'ঠ', 'ড', 'ঢ', 'ণ',
        'ত', 'থ', 'দ', 'ধ', 'ন',
        'প', 'ফ', 'ব', 'ভ', 'ম',
        'য', 'র', 'ল', 'শ', 'ষ',
        'স', 'হ', '\u09DC', '\u09DD', '\u09DF'
    )

    // Conjunct ligatures (ordered longest first) -> Bijoy ANSI codes
    private val unicodeConjunctToBijoy: List<Pair<String, String>> = listOf(
        "ক্ষ্ণ" to "ÿè",
        "ক্ষ্ম" to "ÿ¥",
        "ক্ষ" to "¶",
        "জ্ঞ" to "Á",
        "ঞ্জ" to "Ä",
        "ঞ্চ" to "Â",
        "ঞ্ছ" to "Ã",
        "ঞ্ঝ" to "Å",
        "ঙ্গ" to "½",
        "ঙ্ক" to "¼",
        "ঙ্খ" to "•",
        "ঙ্ঘ" to "–",
        "ক্ত" to "³",
        "ক্ল" to "K¬",
        "ক্র" to "µ",
        "ক্ম" to "K¥",
        "ক্স" to "·",
        "ক্ট" to "±",
        "ক্ক" to "°",
        "গ্ধ" to "»",
        "গ্ল" to "Mø",
        "গ্র" to "MÖ",
        "গ্ন" to "Mœ",
        "গ্ম" to "M¥",
        "ঘ্ন" to "Nœ",
        "ঘ্র" to "Nª",
        "চ্চ" to "”P",
        "চ্ছ" to "”Q",
        "জ্জ" to "¾",
        "জ্ব" to "R¡",
        "জ্র" to "Rª",
        "ট্ট" to "Æ",
        "ড্ড" to "Ç",
        "ণ্ট" to "È",
        "ণ্ঠ" to "É",
        "ণ্ড" to "Ê",
        "ণ্ণ" to "Ë",
        "ত্ত" to "Ë",
        "ত্থ" to "Ì",
        "ত্ম" to "Z¥",
        "ত্র" to "Î",
        "ত্ব" to "Z¡",
        "ত্ন" to "Zœ",
        "দ্দ" to "Ï",
        "দ্ধ" to "×",
        "দ্ব" to "Ø",
        "দ্ম" to "`¥",
        "দ্র" to "`ª",
        "ধ্ব" to "a¡",
        "ধ্র" to "aª",
        "ন্ত" to "šÍ",
        "ন্থ" to "š’",
        "ন্দ" to "›`",
        "ন্ধ" to "Ü",
        "ন্ন" to "bœ",
        "ন্ম" to "b¥",
        "ন্ব" to "b¡",
        "ন্স" to "Ý",
        "প্ট" to "Þ",
        "প্ত" to "ß",
        "প্ন" to "cœ",
        "প্প" to "à",
        "প্ল" to "cø",
        "প্র" to "cÖ",
        "প্স" to "á",
        "ফ্ল" to "d¬",
        "ফ্র" to "d«",
        "ব্জ" to "â",
        "ব্দ" to "ã",
        "ব্ধ" to "ä",
        "ব্ব" to "eŸ",
        "ব্ল" to "eø",
        "ব্র" to "eª",
        "ভ্ল" to "f¬",
        "ভ্র" to "å",
        "ম্ন" to "gœ",
        "ম্প" to "¤ú",
        "ম্ফ" to "¤¢",
        "ম্ব" to "¤^",
        "ম্ভ" to "¤¢",
        "ম্ম" to "¤§",
        "ম্ল" to "gø",
        "ম্র" to "gª",
        "ল্ক" to "é",
        "ল্গ" to "ê",
        "ল্ট" to "ë",
        "ল্ড" to "ì",
        "ল্প" to "í",
        "ল্ম" to "î",
        "ল্ল" to "jø",
        "শ্ল" to "kø",
        "শ্র" to "kÖ",
        "শ্ন" to "kœ",
        "শ্ব" to "k¡",
        "শ্ম" to "k¥",
        "শ্চ" to "ð",
        "ষ্ক" to "®‹",
        "ষ্ট" to "ó",
        "ষ্ঠ" to "ô",
        "ষ্ণ" to "ò",
        "ষ্প" to "®ú",
        "ষ্ফ" to "®¢",
        "ষ্ম" to "®§",
        "স্ক" to "¯‹",
        "স্ত" to "¯Í",
        "স্থ" to "¯’",
        "স্ন" to "mœ",
        "স্প" to "¯ú",
        "স্ফ" to "¯¢",
        "স্ব" to "¯^",
        "স্ম" to "¯§",
        "স্র" to "mª",
        "স্ল" to "mø",
        "হ্ণ" to "nè",
        "হ্ন" to "nœ",
        "হ্ম" to "þ",
        "হ্ল" to "n¬",
        "হ্র" to "nª",
        // Folas
        "্য" to "¨",
        "্র" to "ª",
        "্ল" to "ø",
        "্ব" to "¡",
        "্ম" to "¥",
        "্ন" to "œ"
    ).sortedByDescending { it.first.length }

    private val unicodeSingleToBijoy: Map<Char, String> = mapOf(
        // Vowels
        'অ' to "A",
        'আ' to "Av",
        'ই' to "B",
        'ঈ' to "C",
        'উ' to "D",
        'ঊ' to "E",
        'ঋ' to "F",
        'এ' to "G",
        'ঐ' to "H",
        'ও' to "I",
        'ঔ' to "J",
        // Consonants
        'ক' to "K",
        'খ' to "L",
        'গ' to "M",
        'ঘ' to "N",
        'ঙ' to "O",
        'চ' to "P",
        'ছ' to "Q",
        'জ' to "R",
        'ঝ' to "S",
        'ঞ' to "T",
        'ট' to "U",
        'ঠ' to "V",
        'ড' to "W",
        'ঢ' to "X",
        'ণ' to "Y",
        'ত' to "Z",
        'থ' to "_",
        'দ' to "`",
        'ধ' to "a",
        'ন' to "b",
        'প' to "c",
        'ফ' to "d",
        'ব' to "e",
        'ভ' to "f",
        'ম' to "g",
        'য' to "h",
        'র' to "i",
        'ল' to "j",
        'শ' to "k",
        'ষ' to "l",
        'স' to "m",
        'হ' to "n",
        '\u09DC' to "o",
        '\u09DD' to "p",
        '\u09DF' to "q",
        'ৎ' to "r",
        'ং' to "s",
        'ঃ' to "t",
        'ঁ' to "u",
        // Kars
        'া' to "v",
        'ি' to "w",
        'ী' to "x",
        'ু' to "y",
        'ূ' to "~",
        'ৃ' to "…",
        'ে' to "†",
        'ৈ' to "‰",
        'ৗ' to "Š",
        // Digits
        '০' to "0",
        '১' to "1",
        '২' to "2",
        '৩' to "3",
        '৪' to "4",
        '৫' to "5",
        '৬' to "6",
        '৭' to "7",
        '৮' to "8",
        '৯' to "9",
        // Punctuation
        '।' to "|",
        '৳' to "$"
    )

    // Reverse lookup for Bijoy ANSI -> Unicode
    private val bijoyConjunctToUnicode: List<Pair<String, String>> =
        (unicodeConjunctToBijoy.map { it.second to it.first } + listOf(
            "Av" to "আ",
            "G¨v" to "অ্যা",
            "A¨v" to "অ্যা"
        )).distinctBy { it.first }.sortedByDescending { it.first.length }

    private val bijoySingleToUnicode: Map<String, Char> = buildMap {
        unicodeSingleToBijoy.forEach { (uni, bij) ->
            if (bij.length == 1 && !containsKey(bij)) {
                put(bij, uni)
            }
        }
        put("Š", 'ৗ')
        put("‹", 'ক')
        put("•", 'খ')
        put("–", 'ঘ')
        put("¡", 'ব')
        put("¥", 'ম')
        put("¨", 'য')
        put("ª", 'র')
        put("ø", 'ল')
        put("œ", 'ন')
    }

    private val bijoyPreKars = mapOf(
        "w" to '\u09BF', // ি
        "†" to '\u09C7', // ে
        "‰" to '\u09C8'  // ৈ
    )

    /**
     * Converts Bengali Unicode text into genuine Bijoy ANSI (SutonnyMJ) byte-mapped string.
     * English ASCII characters remain intact unless mapped as Bengali numerals/punctuation.
     */
    fun toBijoyAnsi(unicodeText: String): String {
        if (unicodeText.isEmpty()) return unicodeText
        val normalized = normalizeDecomposedBengali(unicodeText)
        val out = StringBuilder(normalized.length)
        var i = 0
        while (i < normalized.length) {
            val ch = normalized[i]
            if (!isBengaliChar(ch)) {
                out.append(ch)
                i++
                continue
            }

            // Check for Ref: র + ্ + consonant...
            var hasRef = false
            if (ch == 'র' && i + 2 < normalized.length && normalized[i + 1] == HASANT &&
                BENGALI_CONSONANTS.contains(normalized[i + 2]) && normalized[i + 2] != 'য'
            ) {
                hasRef = true
                i += 2
            }

            // Parse consonant cluster (C (HASANT C)*)
            val clusterStart = i
            if (BENGALI_CONSONANTS.contains(normalized[i])) {
                i++
                while (i + 1 < normalized.length && normalized[i] == HASANT && BENGALI_CONSONANTS.contains(normalized[i + 1])) {
                    i += 2
                }
            } else {
                i++
            }
            val cluster = normalized.substring(clusterStart, i)

            // Parse attached kars after cluster
            var preKar: String? = null
            val postKars = StringBuilder()
            while (i < normalized.length) {
                val k = normalized[i]
                when {
                    PRE_KARS_UNICODE.contains(k) -> {
                        preKar = unicodeSingleToBijoy[k]
                        i++
                    }
                    k == KAR_O -> {
                        preKar = unicodeSingleToBijoy['\u09C7'] // ে
                        postKars.append(unicodeSingleToBijoy[KAR_AA]) // া
                        i++
                    }
                    k == KAR_OU -> {
                        preKar = unicodeSingleToBijoy['\u09C7'] // ে
                        postKars.append(unicodeSingleToBijoy[AU_LENGTH_MARK]) // ৗ
                        i++
                    }
                    k == 'া' || k == 'ী' || k == 'ু' || k == 'ূ' || k == 'ৃ' || k == 'ৗ' -> {
                        postKars.append(unicodeSingleToBijoy[k] ?: "")
                        i++
                    }
                    k == 'ঁ' || k == 'ং' || k == 'ঃ' -> {
                        postKars.append(unicodeSingleToBijoy[k] ?: "")
                        i++
                    }
                    else -> break
                }
            }

            // Emit in Bijoy order: [preKar] + [mapped cluster] + [Ref ©] + [postKars]
            if (preKar != null) out.append(preKar)
            out.append(mapClusterToBijoy(cluster))
            if (hasRef) out.append(REF_CHAR)
            out.append(postKars)
        }
        return out.toString()
    }

    private fun mapClusterToBijoy(cluster: String): String {
        if (cluster.length == 1) {
            return unicodeSingleToBijoy[cluster[0]] ?: cluster
        }
        val sb = StringBuilder()
        var idx = 0
        while (idx < cluster.length) {
            var matched = false
            for ((uConj, bCode) in unicodeConjunctToBijoy) {
                if (cluster.startsWith(uConj, idx)) {
                    sb.append(bCode)
                    idx += uConj.length
                    matched = true
                    break
                }
            }
            if (!matched) {
                val c = cluster[idx]
                if (c != HASANT) {
                    sb.append(unicodeSingleToBijoy[c] ?: c.toString())
                }
                idx++
            }
        }
        return sb.toString()
    }

    /**
     * Converts Bijoy ANSI / SutonnyMJ encoded string back to canonical Bengali Unicode.
     */
    fun fromBijoyAnsi(ansiText: String): String {
        if (ansiText.isEmpty()) return ansiText
        val out = StringBuilder(ansiText.length)
        var i = 0
        var inEnglishRun = false
        while (i < ansiText.length) {
            val ch = ansiText[i]

            // Preserve isolated English words (e.g. "English", "DeskOffice") and immediately following numbers (e.g. "English 123")
            if (ch.isLetter() && ch.code < 128 && (i == 0 || !ansiText[i - 1].isLetterOrDigit())) {
                var end = i
                while (end < ansiText.length && ansiText[end].isLetter() && ansiText[end].code < 128) {
                    end++
                }
                val token = ansiText.substring(i, end)
                val nextIsBijoyMarker = end < ansiText.length && ansiText[end] in setOf('©', '¨', 'ª', 'ø', '¡', '¥', 'œ', '`', '_', 'v', 'w', 'x', 'y', '~', '…', '†', '‰', 'Š')
                if (!nextIsBijoyMarker && isLikelyEnglishAsciiWord(token)) {
                    out.append(token)
                    i = end
                    inEnglishRun = true
                    continue
                }
            }

            if (inEnglishRun && ch in '0'..'9') {
                while (i < ansiText.length && ansiText[i] in '0'..'9') {
                    out.append(ansiText[i])
                    i++
                }
                continue
            }

            if (!ch.isWhitespace() && ch != '-' && ch != '/' && ch != '.') {
                inEnglishRun = false
            }

            val chStr = ch.toString()

            // Check if this is a Bijoy pre-kar (w = ি, † = ে, ‰ = ৈ)
            val pendingPreKar = bijoyPreKars[chStr]
            if (pendingPreKar != null) {
                i++
                // Read the following consonant/conjunct cluster
                val (clusterUnicode, nextIdx) = readBijoyCluster(ansiText, i)
                i = nextIdx
                // Check for Ref © immediately after cluster
                val hasRef = if (i < ansiText.length && ansiText[i] == REF_CHAR) {
                    i++
                    true
                } else false

                if (hasRef) out.append("র্")
                out.append(clusterUnicode)

                // Check split kar (ে + া = ো, ে + ৗ = ৌ)
                if (pendingPreKar == '\u09C7' && i < ansiText.length) {
                    when (ansiText[i]) {
                        'v' -> {
                            out.append(KAR_O)
                            i++
                        }
                        'Š' -> {
                            out.append(KAR_OU)
                            i++
                        }
                        else -> out.append(pendingPreKar)
                    }
                } else {
                    out.append(pendingPreKar)
                }
                continue
            }

            // Normal cluster or character
            val (tokenUnicode, nextIdx) = readBijoyCluster(ansiText, i)
            if (nextIdx > i) {
                i = nextIdx
                val hasRef = if (i < ansiText.length && ansiText[i] == REF_CHAR) {
                    i++
                    true
                } else false
                if (hasRef) out.append("র্")
                out.append(tokenUnicode)
            } else {
                out.append(ch)
                i++
            }
        }
        return normalizeDecomposedBengali(out.toString())
    }

    private fun isLikelyEnglishAsciiWord(word: String): Boolean {
        if (word.length < 4) return false
        // Reject words containing common Bijoy ASCII vowel/conjunct/consonant markers
        val bijoyMarkers = setOf('v', 'w', 'x', 'y', 'A', 'B', 'C', 'D', 'F', 'G', 'H', 'I', 'J', 'K', 'M', 'P', 'R', 'U', 'Z')
        if (word.any { it in bijoyMarkers }) return false
        val hasTitleOrCamel = word[0] in 'A'..'Z' && word.drop(1).all { it in 'a'..'z' }
        val hasEnglishVowel = word.any { it in "aeiouAEIOU" }
        return hasTitleOrCamel && hasEnglishVowel
    }

    private fun readBijoyCluster(text: String, start: Int): Pair<String, Int> {
        if (start >= text.length) return "" to start
        var idx = start
        val sb = StringBuilder()

        // Match longest Bijoy conjunct first
        for ((bCode, uConj) in bijoyConjunctToUnicode) {
            if (text.startsWith(bCode, idx)) {
                sb.append(uConj)
                idx += bCode.length
                // Check trailing fola (¨, ª, ø, ¡, ¥, œ)
                while (idx < text.length) {
                    val fola = matchBijoyFola(text[idx])
                    if (fola != null) {
                        sb.append(fola)
                        idx++
                    } else break
                }
                return sb.toString() to idx
            }
        }

        val firstChar = text[idx].toString()
        val uniChar = bijoySingleToUnicode[firstChar]
        if (uniChar != null) {
            sb.append(uniChar)
            idx++
            // Check trailing fola attached to single consonant
            while (idx < text.length) {
                val fola = matchBijoyFola(text[idx])
                if (fola != null) {
                    sb.append(fola)
                    idx++
                } else break
            }
            return sb.toString() to idx
        }

        return "" to start
    }

    private fun matchBijoyFola(c: Char): String? = when (c) {
        '¨' -> "্য"
        'ª' -> "্র"
        'ø' -> "্ল"
        '¡' -> "্ব"
        '¥' -> "্ম"
        'œ' -> "্ন"
        else -> null
    }

    private fun normalizeDecomposedBengali(text: String): String {
        return text
            .replace("\u09AF\u09BC", "\u09DF")
            .replace("\u09A1\u09BC", "\u09DC")
            .replace("\u09A2\u09BC", "\u09DD")
            .replace("\u09C7\u09BE", "\u09CB")
            .replace("\u09C7\u09D7", "\u09CC")
    }

    fun isBengaliChar(c: Char): Boolean {
        val code = c.code
        return code in 0x0980..0x09FF
    }

    fun containsBengaliUnicode(text: String): Boolean = text.any { isBengaliChar(it) }

    /**
     * Heuristic detector for legacy Bijoy/SutonnyMJ ANSI encoded documents.
     */
    fun isLikelyBijoyAnsi(text: String): Boolean {
        if (text.isBlank() || containsBengaliUnicode(text)) return false
        val strongMarkers = setOf('†', '‰', 'Š', '¶', 'Á', '¨', 'ª', 'ø', '¯', '®', '¤', 'š', '›', 'ÿ', '»', '¼', '½', '¾')
        if (text.any { it in strongMarkers }) return true
        val secondaryMarkers = setOf('©', '•', '–', '”', '‘', '’', '…', '~')
        return text.count { it in secondaryMarkers } >= 2
    }

    fun convertDocumentEncoding(
        document: OfficeDocument,
        toBijoy: Boolean
    ): OfficeDocument {
        val convertText: (String) -> String = { s ->
            if (toBijoy) toBijoyAnsi(s) else fromBijoyAnsi(s)
        }
        val targetFont = if (toBijoy) "SutonnyMJ" else "SolaimanLipi"

        val updatedBlocks: List<DocBlock> = document.blocks.map { block ->
            when (block) {
                is ParagraphBlock -> block.copy(
                    runs = block.runs.map { run ->
                        val shouldConvert = if (toBijoy) {
                            containsBengaliUnicode(run.text)
                        } else {
                            isLikelyBijoyAnsi(run.text) ||
                                run.fontFamily.contains("Sutonny", ignoreCase = true) ||
                                run.fontFamily.contains("Bijoy", ignoreCase = true)
                        }
                        if (!shouldConvert) {
                            run
                        } else {
                            run.copy(
                                text = convertText(run.text),
                                fontFamily = targetFont
                            )
                        }
                    }
                )
                is TableBlock -> block.copy(
                    rows = block.rows.map { row ->
                        row.copy(
                            cells = row.cells.map { cell ->
                                val shouldConvert = if (toBijoy) {
                                    containsBengaliUnicode(cell.text)
                                } else {
                                    isLikelyBijoyAnsi(cell.text) ||
                                        cell.fontFamily.contains("Sutonny", ignoreCase = true) ||
                                        cell.fontFamily.contains("Bijoy", ignoreCase = true)
                                }
                                if (!shouldConvert) cell else cell.copy(
                                    text = convertText(cell.text),
                                    fontFamily = targetFont
                                )
                            }
                        )
                    }
                )
                else -> block
            }
        }
        val updatedSections = document.sections.map { sec ->
            sec.copy(
                headerText = if ((toBijoy && containsBengaliUnicode(sec.headerText)) || (!toBijoy && isLikelyBijoyAnsi(sec.headerText))) {
                    convertText(sec.headerText)
                } else sec.headerText,
                footerText = if ((toBijoy && containsBengaliUnicode(sec.footerText)) || (!toBijoy && isLikelyBijoyAnsi(sec.footerText))) {
                    convertText(sec.footerText)
                } else sec.footerText
            )
        }
        return document.copy(
            blocks = updatedBlocks,
            sections = updatedSections,
            modifiedAt = System.currentTimeMillis()
        )
    }

    fun toggleBengaliDigits(text: String): String {
        if (text.isEmpty()) return text
        val hasEnDigit = text.any { it in '0'..'9' }
        val hasBnDigit = text.any { it in '০'..'৯' }
        val toBengali = hasEnDigit || !hasBnDigit
        return buildString(text.length) {
            for (ch in text) {
                when {
                    toBengali && ch in '0'..'9' -> append(('০'.code + (ch - '0')).toChar())
                    !toBengali && ch in '০'..'৯' -> append(('0'.code + (ch - '০')).toChar())
                    else -> append(ch)
                }
            }
        }
    }

    fun convertRunEncoding(run: com.example.deskoffice.model.TextRun, toBijoy: Boolean): com.example.deskoffice.model.TextRun {
        val converted = if (toBijoy) toBijoyAnsi(run.text) else fromBijoyAnsi(run.text)
        val targetFont = if (toBijoy) "SutonnyMJ" else {
            if (run.fontFamily.contains("Sutonny", ignoreCase = true) || run.fontFamily.contains("Bijoy", ignoreCase = true)) {
                "SolaimanLipi"
            } else run.fontFamily
        }
        return run.copy(text = converted, fontFamily = targetFont)
    }
}
