package com.example.deskoffice.engine.review

import com.example.deskoffice.model.OfficeDocument
import com.example.deskoffice.model.ParagraphBlock

data class SpellIssue(
    val blockId: String,
    val word: String,
    val suggestions: List<String>,
    val message: String,
    val isGrammar: Boolean = false
)

/**
 * Offline English & Bengali Spelling, Grammar & Thesaurus engine.
 */
object OfflineSpellChecker {

    private val commonTypos = mapOf(
        "teh" to listOf("the"),
        "recieve" to listOf("receive"),
        "seperate" to listOf("separate"),
        "occured" to listOf("occurred"),
        "definately" to listOf("definitely"),
        "goverment" to listOf("government"),
        "enviroment" to listOf("environment"),
        "acommodate" to listOf("accommodate"),
        "untill" to listOf("until"),
        "wich" to listOf("which"),
        "becuase" to listOf("because"),
        "adress" to listOf("address"),
        "documnet" to listOf("document"),
        "offcie" to listOf("office"),
        "bengoli" to listOf("Bengali"),
        // Common Bengali spelling slips
        "বাংলাদেশর" to listOf("বাংলাদেশের"),
        "করতেছি" to listOf("করছি"),
        "ভাল" to listOf("ভালো"),
        "মতোন" to listOf("মতো")
    )

    private val thesaurusMap = mapOf(
        "good" to listOf("excellent", "effective", "favorable", "superior", "commendable"),
        "bad" to listOf("adverse", "poor", "deficient", "unfavorable", "substandard"),
        "big" to listOf("substantial", "extensive", "major", "considerable", "immense"),
        "small" to listOf("compact", "modest", "concise", "minimal", "minor"),
        "fast" to listOf("rapid", "swift", "efficient", "expeditious", "prompt"),
        "important" to listOf("critical", "essential", "pivotal", "significant", "vital"),
        "write" to listOf("compose", "draft", "author", "inscribe", "document"),
        "create" to listOf("generate", "establish", "produce", "design", "construct"),
        "improve" to listOf("enhance", "refine", "optimize", "upgrade", "strengthen"),
        "report" to listOf("analysis", "bulletin", "dossier", "summary", "memorandum"),
        "সুন্দর" to listOf("মনোরম", "চমৎকার", "দৃষ্টিনন্দন", "সুবিন্যস্ত"),
        "বড়" to listOf("বৃহৎ", "বিশাল", "গুরুত্বপূর্ণ", "ব্যাপক"),
        "কাজ" to listOf("কর্ম", "দায়িত্ব", "কার্যক্রম", "প্রকল্প")
    )

    fun checkDocument(doc: OfficeDocument): List<SpellIssue> {
        val issues = mutableListOf<SpellIssue>()
        doc.blocks.filterIsInstance<ParagraphBlock>().forEach { block ->
            val text = block.plainText()
            if (text.isBlank()) return@forEach

            // Double space grammar check
            if (text.contains("  ")) {
                issues.add(
                    SpellIssue(
                        blockId = block.id,
                        word = "  ",
                        suggestions = listOf(" "),
                        message = "Double space detected between words",
                        isGrammar = true
                    )
                )
            }

            // Repeated word check (e.g. "the the")
            val words = text.split(Regex("\\s+"))
            for (i in 0 until words.size - 1) {
                val w1 = words[i].trim(',', '.', ';', ':', '!', '?', '।')
                val w2 = words[i + 1].trim(',', '.', ';', ':', '!', '?', '।')
                if (w1.isNotEmpty() && w1.equals(w2, ignoreCase = true)) {
                    issues.add(
                        SpellIssue(
                            blockId = block.id,
                            word = "$w1 $w2",
                            suggestions = listOf(w1),
                            message = "Repeated word \"$w1\"",
                            isGrammar = true
                        )
                    )
                }
            }

            // Common typo dictionary lookup
            words.forEach { raw ->
                val clean = raw.trim(',', '.', ';', ':', '!', '?', '"', '\'', '(', ')', '।')
                val fix = commonTypos[clean.lowercase()]
                if (fix != null) {
                    issues.add(
                        SpellIssue(
                            blockId = block.id,
                            word = clean,
                            suggestions = fix,
                            message = "Possible spelling error: \"$clean\"",
                            isGrammar = false
                        )
                    )
                }
            }
        }
        return issues
    }

    fun lookupSynonyms(word: String): List<String> {
        val key = word.trim().lowercase()
        return thesaurusMap[key] ?: emptyList()
    }
}
