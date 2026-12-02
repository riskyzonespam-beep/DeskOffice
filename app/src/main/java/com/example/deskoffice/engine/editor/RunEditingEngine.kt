package com.example.deskoffice.engine.editor

import com.example.deskoffice.model.*
import java.text.BreakIterator
import java.util.Locale
import java.util.UUID

/**
 * Grapheme-cluster and Bengali conjunct (যুক্তাক্ষর) boundary utilities so cursor
 * navigation, range selection, and deletion never split surrogate pairs or Bengali clusters.
 */
object GraphemeClusterHelper {

    private fun isBengaliConsonant(ch: Char): Boolean =
        ch in '\u0995'..'\u09B9' ||
            ch == '\u09DC' || ch == '\u09DD' || ch == '\u09DF' ||
            ch == '\u09CE' || ch == '\u09F0' || ch == '\u09F1'

    private fun isBengaliAttachableMark(ch: Char): Boolean =
        ch in '\u0981'..'\u0983' ||
            ch == '\u09BC' ||
            ch in '\u09BE'..'\u09CD' ||
            ch == '\u09D7' ||
            ch == '\u09E2' || ch == '\u09E3'

    private fun isBengaliBase(ch: Char): Boolean =
        isBengaliConsonant(ch) || ch in '\u0985'..'\u0994' || ch == '\u09E0' || ch == '\u09E1'

    fun clusterBoundaries(text: String): List<Int> {
        if (text.isEmpty()) return listOf(0)
        val bi = BreakIterator.getCharacterInstance(Locale.forLanguageTag("bn-BD"))
        bi.setText(text)
        val raw = mutableListOf<Int>()
        var boundary = bi.first()
        while (boundary != BreakIterator.DONE) {
            raw.add(boundary)
            boundary = bi.next()
        }
        if (raw.isEmpty()) return listOf(0, text.length)

        val merged = mutableListOf<Int>()
        merged.add(raw[0])
        for (i in 1 until raw.size) {
            val prevStart = merged.last()
            val curBreak = raw[i]
            if (curBreak >= text.length) {
                merged.add(text.length)
                break
            }
            val nextChar = text[curBreak]
            val prevLast = text[curBreak - 1]
            val prevPrev = if (curBreak - 2 >= prevStart) text[curBreak - 2] else null

            val shouldMerge =
                // Virama linking consonant conjunct: C + ্ + C (or C + ্ + ZWJ + C)
                (prevLast == '\u09CD' && isBengaliConsonant(nextChar)) ||
                    (prevLast == '\u200D' && prevPrev == '\u09CD' && isBengaliConsonant(nextChar)) ||
                    // Ya-phala / Ra-phala with ZWJ before virama: র + ZWJ + ্ + য
                    (prevLast == '\u200D' && nextChar == '\u09CD') ||
                    // Dependent vowel signs / modifiers / nukta / virama attached to preceding Bengali base/mark
                    ((isBengaliBase(prevLast) || isBengaliAttachableMark(prevLast) || prevLast == '\u200D') &&
                        isBengaliAttachableMark(nextChar))

            if (!shouldMerge) {
                merged.add(curBreak)
            }
        }
        if (merged.last() != text.length) merged.add(text.length)
        return merged
    }

    fun previousClusterStart(text: String, offset: Int): Int {
        val clamped = offset.coerceIn(0, text.length)
        if (clamped == 0) return 0
        val bounds = clusterBoundaries(text)
        for (i in bounds.lastIndex downTo 0) {
            if (bounds[i] < clamped) return bounds[i]
        }
        return 0
    }

    fun nextClusterEnd(text: String, offset: Int): Int {
        val clamped = offset.coerceIn(0, text.length)
        if (clamped >= text.length) return text.length
        val bounds = clusterBoundaries(text)
        for (b in bounds) {
            if (b > clamped) return b
        }
        return text.length
    }

    fun snapOffsetToCluster(text: String, offset: Int): Int {
        val clamped = offset.coerceIn(0, text.length)
        if (text.isEmpty()) return 0
        val bounds = clusterBoundaries(text)
        if (bounds.contains(clamped)) return clamped
        var best = 0
        var bestDist = Int.MAX_VALUE
        for (b in bounds) {
            val d = kotlin.math.abs(b - clamped)
            if (d < bestDist) {
                bestDist = d
                best = b
            }
        }
        return best
    }

    fun snapRangeToClusters(text: String, start: Int, end: Int): Pair<Int, Int> {
        val lo = minOf(start, end).coerceIn(0, text.length)
        val hi = maxOf(start, end).coerceIn(0, text.length)
        if (lo == hi) {
            val s = snapOffsetToCluster(text, lo)
            return s to s
        }
        val bounds = clusterBoundaries(text)
        var snappedStart = 0
        for (b in bounds) {
            if (b <= lo) snappedStart = b else break
        }
        var snappedEnd = text.length
        for (b in bounds) {
            if (b >= hi) {
                snappedEnd = b
                break
            }
        }
        return snappedStart to snappedEnd
    }
}

/**
 * Pure run-based editing operations for Word-compatible rich-text paragraphs.
 */
object RunEditingEngine {

    fun visibleRuns(para: ParagraphBlock): List<TextRun> =
        para.runs.filter { !it.isTrackedDeletion && !it.hidden }

    fun mergeAdjacentRuns(runs: List<TextRun>, fallbackStyle: TextRun = TextRun()): List<TextRun> {
        val nonEmpty = runs.filter { it.text.isNotEmpty() || it.isTrackedDeletion || it.hidden }
        if (nonEmpty.isEmpty()) {
            val base = runs.firstOrNull() ?: fallbackStyle
            return listOf(base.copy(text = ""))
        }
        val result = mutableListOf<TextRun>()
        for (run in nonEmpty) {
            val prev = result.lastOrNull()
            if (prev != null && !prev.isTrackedDeletion && !prev.hidden &&
                !run.isTrackedDeletion && !run.hidden &&
                prev.hasSameFormatting(run)
            ) {
                result[result.lastIndex] = prev.copy(text = prev.text + run.text)
            } else {
                result.add(run)
            }
        }
        return result
    }

    fun effectiveRunAt(para: ParagraphBlock, cursor: Int, pendingStyle: TextRun? = null): TextRun {
        if (pendingStyle != null) return pendingStyle.copy(text = "")
        val runs = visibleRuns(para)
        if (runs.isEmpty()) return para.runs.firstOrNull() ?: TextRun()
        val total = runs.sumOf { it.text.length }
        if (total == 0) return runs.first()
        val targetOffset = if (cursor <= 0) 0 else (cursor - 1).coerceIn(0, total - 1)
        var pos = 0
        for (r in runs) {
            val end = pos + r.text.length
            if (targetOffset < end) return r.copy(text = "")
            pos = end
        }
        return runs.last().copy(text = "")
    }

    fun runsInRange(para: ParagraphBlock, selStart: Int, selEnd: Int, pendingStyle: TextRun? = null): List<TextRun> {
        val runs = visibleRuns(para)
        val total = runs.sumOf { it.text.length }
        val start = minOf(selStart, selEnd).coerceIn(0, total)
        val end = maxOf(selStart, selEnd).coerceIn(0, total)
        if (start == end) {
            return listOf(effectiveRunAt(para, start, pendingStyle))
        }
        val overlapping = mutableListOf<TextRun>()
        var pos = 0
        for (r in runs) {
            val rEnd = pos + r.text.length
            val ovStart = maxOf(pos, start)
            val ovEnd = minOf(rEnd, end)
            if (ovEnd > ovStart) {
                overlapping.add(r.copy(text = r.text.substring(ovStart - pos, ovEnd - pos)))
            }
            pos = rEnd
        }
        return overlapping.ifEmpty { listOf(effectiveRunAt(para, start, pendingStyle)) }
    }

    fun extractRunsSlice(para: ParagraphBlock, selStart: Int, selEnd: Int): List<TextRun> {
        val runs = visibleRuns(para)
        val total = runs.sumOf { it.text.length }
        val start = minOf(selStart, selEnd).coerceIn(0, total)
        val end = maxOf(selStart, selEnd).coerceIn(0, total)
        if (start == end) return emptyList()
        val sliced = mutableListOf<TextRun>()
        var pos = 0
        for (r in runs) {
            val rEnd = pos + r.text.length
            val ovStart = maxOf(pos, start)
            val ovEnd = minOf(rEnd, end)
            if (ovEnd > ovStart) {
                sliced.add(r.copy(id = UUID.randomUUID().toString(), text = r.text.substring(ovStart - pos, ovEnd - pos)))
            }
            pos = rEnd
        }
        return mergeAdjacentRuns(sliced)
    }

    fun applyCharFormat(
        para: ParagraphBlock,
        selStart: Int,
        selEnd: Int,
        transform: (TextRun) -> TextRun
    ): ParagraphBlock {
        val text = para.plainText()
        if (text.isEmpty()) {
            val base = para.runs.firstOrNull() ?: TextRun()
            return para.copy(runs = listOf(transform(base).copy(text = "")))
        }
        val (start, end) = GraphemeClusterHelper.snapRangeToClusters(text, selStart, selEnd)
        if (start == end) {
            return para // Collapsed cursor uses pending style in ViewModel
        }
        val hiddenAndDeleted = para.runs.filter { it.isTrackedDeletion || it.hidden }
        val newRuns = mutableListOf<TextRun>()
        var pos = 0
        for (r in visibleRuns(para)) {
            val rEnd = pos + r.text.length
            if (rEnd <= start || pos >= end) {
                newRuns.add(r)
            } else {
                val beforeEnd = minOf(rEnd, start)
                if (beforeEnd > pos) {
                    newRuns.add(r.copy(id = UUID.randomUUID().toString(), text = r.text.substring(0, beforeEnd - pos)))
                }
                val midStart = maxOf(pos, start)
                val midEnd = minOf(rEnd, end)
                if (midEnd > midStart) {
                    val midText = r.text.substring(midStart - pos, midEnd - pos)
                    newRuns.add(transform(r.copy(id = UUID.randomUUID().toString(), text = midText)).copy(text = midText))
                }
                val afterStart = maxOf(pos, end)
                if (rEnd > afterStart) {
                    newRuns.add(r.copy(id = UUID.randomUUID().toString(), text = r.text.substring(afterStart - pos)))
                }
            }
            pos = rEnd
        }
        val merged = mergeAdjacentRuns(newRuns, para.runs.firstOrNull() ?: TextRun())
        return para.copy(runs = merged + hiddenAndDeleted)
    }

    fun computeTextDiff(
        oldText: String,
        oldSelStart: Int,
        oldSelEnd: Int,
        newText: String,
        newSelStart: Int,
        newSelEnd: Int
    ): Triple<Int, Int, String> {
        val oldLen = oldText.length
        val newLen = newText.length
        val oldLo = minOf(oldSelStart, oldSelEnd).coerceIn(0, oldLen)
        val oldHi = maxOf(oldSelStart, oldSelEnd).coerceIn(0, oldLen)
        val newLo = minOf(newSelStart, newSelEnd).coerceIn(0, newLen)

        // Exact cursor-anchored insertion (handles repeated characters like inserting 'a' inside "aaa")
        if (oldLo == oldHi && newLen > oldLen && minOf(newSelStart, newSelEnd) == maxOf(newSelStart, newSelEnd)) {
            val insLen = newLen - oldLen
            if (oldLo + insLen == newLo &&
                oldText.regionMatches(0, newText, 0, oldLo) &&
                oldText.regionMatches(oldLo, newText, oldLo + insLen, oldLen - oldLo)
            ) {
                return Triple(oldLo, oldLo, newText.substring(oldLo, oldLo + insLen))
            }
        }

        // Exact cursor-anchored deletion (handles repeated characters like deleting one 'l' in "hello")
        if (oldLo == oldHi && newLen < oldLen && minOf(newSelStart, newSelEnd) == maxOf(newSelStart, newSelEnd)) {
            val delLen = oldLen - newLen
            if (newLo + delLen <= oldLen &&
                oldText.regionMatches(0, newText, 0, newLo) &&
                oldText.regionMatches(newLo + delLen, newText, newLo, oldLen - (newLo + delLen))
            ) {
                return Triple(newLo, newLo + delLen, "")
            }
        }

        // Selection replacement
        if (oldHi > oldLo) {
            val suffixLen = oldLen - oldHi
            if (newLen >= oldLo + suffixLen &&
                oldText.regionMatches(0, newText, 0, oldLo) &&
                oldText.regionMatches(oldHi, newText, newLen - suffixLen, suffixLen)
            ) {
                return Triple(oldLo, oldHi, newText.substring(oldLo, newLen - suffixLen))
            }
        }

        var lcp = 0
        val minLen = minOf(oldLen, newLen)
        while (lcp < minLen && oldText[lcp] == newText[lcp]) {
            lcp++
        }
        var lcs = 0
        while (lcs < (minLen - lcp) &&
            oldText[oldLen - 1 - lcs] == newText[newLen - 1 - lcs]
        ) {
            lcs++
        }
        val deleteEnd = oldLen - lcs
        val inserted = newText.substring(lcp, newLen - lcs)
        return Triple(lcp, deleteEnd, inserted)
    }

    data class TextEditResult(
        val paragraph: ParagraphBlock,
        val consumedPendingStyle: Boolean,
        val newCursor: Int
    )

    fun applyTextEdit(
        para: ParagraphBlock,
        oldText: String,
        oldSelStart: Int,
        oldSelEnd: Int,
        newText: String,
        newSelStart: Int,
        newSelEnd: Int,
        pendingStyle: TextRun? = null,
        trackChanges: Boolean = false
    ): TextEditResult {
        val (delStart, delEnd, inserted) = computeTextDiff(
            oldText = oldText,
            oldSelStart = oldSelStart,
            oldSelEnd = oldSelEnd,
            newText = newText,
            newSelStart = newSelStart,
            newSelEnd = newSelEnd
        )
        return applySplice(
            para = para,
            deleteStart = delStart,
            deleteEnd = delEnd,
            insertedRuns = if (inserted.isEmpty()) emptyList() else {
                val baseStyle = pendingStyle ?: effectiveRunAt(para, if (delEnd > delStart) delStart + 1 else delStart)
                val styled = if (trackChanges) baseStyle.copy(isTrackedInsertion = true) else baseStyle
                listOf(styled.copy(id = UUID.randomUUID().toString(), text = inserted))
            },
            fallbackStyle = pendingStyle ?: effectiveRunAt(para, delStart),
            consumedPending = pendingStyle != null && inserted.isNotEmpty()
        )
    }

    fun applySplice(
        para: ParagraphBlock,
        deleteStart: Int,
        deleteEnd: Int,
        insertedRuns: List<TextRun>,
        fallbackStyle: TextRun = effectiveRunAt(para, deleteStart),
        consumedPending: Boolean = false
    ): TextEditResult {
        val visible = visibleRuns(para)
        val hiddenAndDeleted = para.runs.filter { it.isTrackedDeletion || it.hidden }
        val total = visible.sumOf { it.text.length }
        val s = minOf(deleteStart, deleteEnd).coerceIn(0, total)
        val e = maxOf(deleteStart, deleteEnd).coerceIn(0, total)

        val beforeRuns = mutableListOf<TextRun>()
        val afterRuns = mutableListOf<TextRun>()
        var pos = 0
        for (r in visible) {
            val rEnd = pos + r.text.length
            if (rEnd <= s) {
                beforeRuns.add(r)
            } else if (pos < s) {
                beforeRuns.add(r.copy(id = UUID.randomUUID().toString(), text = r.text.substring(0, s - pos)))
            }
            if (pos >= e) {
                afterRuns.add(r)
            } else if (rEnd > e) {
                afterRuns.add(r.copy(id = UUID.randomUUID().toString(), text = r.text.substring(e - pos)))
            }
            pos = rEnd
        }

        val combined = beforeRuns + insertedRuns + afterRuns
        val merged = mergeAdjacentRuns(combined, fallbackStyle)
        val insertedLen = insertedRuns.sumOf { it.text.length }
        return TextEditResult(
            paragraph = para.copy(runs = merged + hiddenAndDeleted),
            consumedPendingStyle = consumedPending,
            newCursor = s + insertedLen
        )
    }

    fun deleteBackwardCluster(para: ParagraphBlock, selStart: Int, selEnd: Int): TextEditResult {
        val text = para.plainText()
        val s = minOf(selStart, selEnd).coerceIn(0, text.length)
        val e = maxOf(selStart, selEnd).coerceIn(0, text.length)
        if (s != e) {
            val (snappedS, snappedE) = GraphemeClusterHelper.snapRangeToClusters(text, s, e)
            return applySplice(para, snappedS, snappedE, emptyList(), effectiveRunAt(para, snappedS + 1))
        }
        if (s == 0) return TextEditResult(para, consumedPendingStyle = false, newCursor = 0)
        val prevStart = GraphemeClusterHelper.previousClusterStart(text, s)
        val style = effectiveRunAt(para, s)
        return applySplice(para, prevStart, s, emptyList(), style)
    }

    fun deleteForwardCluster(para: ParagraphBlock, selStart: Int, selEnd: Int): TextEditResult {
        val text = para.plainText()
        val s = minOf(selStart, selEnd).coerceIn(0, text.length)
        val e = maxOf(selStart, selEnd).coerceIn(0, text.length)
        if (s != e) {
            val (snappedS, snappedE) = GraphemeClusterHelper.snapRangeToClusters(text, s, e)
            return applySplice(para, snappedS, snappedE, emptyList(), effectiveRunAt(para, snappedS + 1))
        }
        if (s >= text.length) return TextEditResult(para, consumedPendingStyle = false, newCursor = text.length)
        val nextEnd = GraphemeClusterHelper.nextClusterEnd(text, s)
        val style = effectiveRunAt(para, s + 1)
        return applySplice(para, s, nextEnd, emptyList(), style)
    }

    fun splitParagraphAt(
        para: ParagraphBlock,
        selStart: Int,
        selEnd: Int,
        pendingStyle: TextRun? = null
    ): Pair<ParagraphBlock, ParagraphBlock> {
        val text = para.plainText()
        val lo = minOf(selStart, selEnd).coerceIn(0, text.length)
        val hi = maxOf(selStart, selEnd).coerceIn(0, text.length)
        val base = if (lo != hi) {
            applySplice(para, lo, hi, emptyList()).paragraph
        } else para

        val splitOffset = lo.coerceIn(0, base.plainText().length)
        val activeStyle = pendingStyle ?: effectiveRunAt(base, splitOffset)
        val visible = visibleRuns(base)
        val before = mutableListOf<TextRun>()
        val after = mutableListOf<TextRun>()
        var pos = 0
        for (r in visible) {
            val rEnd = pos + r.text.length
            if (rEnd <= splitOffset) {
                before.add(r)
            } else if (pos >= splitOffset) {
                after.add(r)
            } else {
                val cut = splitOffset - pos
                before.add(r.copy(id = UUID.randomUUID().toString(), text = r.text.substring(0, cut)))
                after.add(r.copy(id = UUID.randomUUID().toString(), text = r.text.substring(cut)))
            }
            pos = rEnd
        }

        val firstPara = base.copy(
            runs = mergeAdjacentRuns(before, activeStyle)
        )
        val secondPara = base.copy(
            id = UUID.randomUUID().toString(),
            dropCap = false,
            dropCapInMargin = false,
            runs = mergeAdjacentRuns(after, activeStyle)
        )
        return firstPara to secondPara
    }

    fun mergeParagraphs(first: ParagraphBlock, second: ParagraphBlock): Pair<ParagraphBlock, Int> {
        val joinOffset = first.plainText().length
        val firstVisible = visibleRuns(first).filter { it.text.isNotEmpty() }
        val secondVisible = visibleRuns(second).filter { it.text.isNotEmpty() }
        val fallback = first.runs.firstOrNull() ?: second.runs.firstOrNull() ?: TextRun()
        val mergedRuns = mergeAdjacentRuns(firstVisible + secondVisible, fallback)
        val hidden = (first.runs + second.runs).filter { it.isTrackedDeletion || it.hidden }
        val targetStyleName = if (joinOffset == 0 && second.styleName != "Normal") second.styleName else first.styleName
        val mergedPara = first.copy(
            styleName = targetStyleName,
            runs = mergedRuns + hidden
        )
        return mergedPara to joinOffset
    }

    fun computeSelectionFormatState(
        paragraphs: List<ParagraphBlock>,
        blockRanges: Map<String, Pair<Int, Int>>,
        pendingStyle: TextRun? = null
    ): SelectionFormatState {
        if (paragraphs.isEmpty()) return SelectionFormatState()

        val collectedRuns = mutableListOf<TextRun>()
        paragraphs.forEach { p ->
            val range = blockRanges[p.id]
            if (range == null) {
                collectedRuns.addAll(visibleRuns(p).ifEmpty { listOf(TextRun()) })
            } else {
                val (s, e) = range
                collectedRuns.addAll(runsInRange(p, s, e, if (paragraphs.size == 1 && s == e) pendingStyle else null))
            }
        }
        if (collectedRuns.isEmpty()) collectedRuns.add(pendingStyle ?: TextRun())

        val fontFamilies = collectedRuns.map { it.fontFamily }.distinct()
        val fontSizes = collectedRuns.map { it.fontSizePt }.distinct()
        val effects = collectedRuns.map { it.textEffect }.distinct()
        val effectPresets = collectedRuns.map { it.textEffectPreset }.distinct()
        val effectColors = collectedRuns.map { it.textEffectColorHex }.distinct()
        val colors = collectedRuns.map { it.colorHex }.distinct()
        val highlights = collectedRuns.map { it.highlightHex }.distinct()
        val uStyles = collectedRuns.map { it.effectiveUnderlineStyle() }.distinct()
        val uColors = collectedRuns.map { it.underlineColorHex }.distinct()
        val scales = collectedRuns.map { it.textScalePercent }.distinct()
        val spacings = collectedRuns.map { it.characterSpacingEm }.distinct()
        val spacingTypes = collectedRuns.map { run ->
            if (run.spacingType != CharacterSpacingType.NORMAL) run.spacingType
            else when {
                run.characterSpacingEm > 0.001f -> CharacterSpacingType.EXPANDED
                run.characterSpacingEm < -0.001f -> CharacterSpacingType.CONDENSED
                else -> CharacterSpacingType.NORMAL
            }
        }.distinct()
        val spacingPts = collectedRuns.map { run ->
            kotlin.math.abs(run.effectiveSpacingPt())
        }.distinct()
        val shifts = collectedRuns.map { it.effectivePositionPt() }.distinct()
        val positionTypes = collectedRuns.map { run ->
            if (run.positionType != CharacterPositionType.NORMAL) run.positionType
            else when {
                run.baselineShiftPt > 0.05f -> CharacterPositionType.RAISED
                run.baselineShiftPt < -0.05f -> CharacterPositionType.LOWERED
                else -> CharacterPositionType.NORMAL
            }
        }.distinct()
        val positionPts = collectedRuns.map { run ->
            kotlin.math.abs(run.effectivePositionPt())
        }.distinct()
        val kernEnabledList = collectedRuns.map { it.kerningEnabled || it.kerningMinPt != null }.distinct()
        val kerns = collectedRuns.map { it.kerningMinPt }.distinct()
        val ligs = collectedRuns.map { it.ligatures }.distinct()
        val numSpacings = collectedRuns.map { it.numberSpacing }.distinct()
        val numForms = collectedRuns.map { it.numberForms }.distinct()
        val styleSets = collectedRuns.map { it.stylisticSet }.distinct()
        val ctxAlts = collectedRuns.map { it.contextualAlternates }.distinct()

        val fontFamily = if (fontFamilies.size == 1) fontFamilies.first() else null
        val fontSizePt = if (fontSizes.size == 1) fontSizes.first() else null
        val textEffect = if (effects.size == 1) effects.first() else null
        val textEffectPreset = if (effectPresets.size == 1) effectPresets.first() else null
        val textEffectColorHex = if (effectColors.size == 1) effectColors.first() else null
        val isColorMixed = colors.size > 1
        val colorHex = if (!isColorMixed) colors.first() else null
        val isAutomaticColor = !isColorMixed && colorHex == null
        val hasCustomColor = !isColorMixed && colorHex != null
        val highlightHex = if (highlights.size == 1) highlights.first() else null
        val underlineStyle = if (uStyles.size == 1) uStyles.first() else null
        val underlineColorHex = if (uColors.size == 1) uColors.first() else null
        val underlineColorMixed = uColors.size > 1

        val allBold = collectedRuns.all { it.bold }
        val allItalic = collectedRuns.all { it.italic }
        val allUnderline = collectedRuns.all { it.hasAnyUnderline() && it.effectiveUnderlineStyle() != UnderlineStyle.DOUBLE }
        val allDoubleUnderline = collectedRuns.all { it.effectiveUnderlineStyle() == UnderlineStyle.DOUBLE }
        val allStrike = collectedRuns.all { it.strikethrough }
        val allDoubleStrike = collectedRuns.all { it.doubleStrikethrough }
        val allSub = collectedRuns.all { it.subscript }
        val allSup = collectedRuns.all { it.superscript }
        val allCaps = collectedRuns.all { it.allCaps }
        val allSmallCaps = collectedRuns.all { it.smallCaps }
        val allHidden = collectedRuns.all { it.hidden }
        val allHighlight = collectedRuns.all { it.highlightHex != null }

        val boldMixed = collectedRuns.map { it.bold }.distinct().size > 1
        val italicMixed = collectedRuns.map { it.italic }.distinct().size > 1
        val underlineMixed = uStyles.size > 1
        val strikeMixed = collectedRuns.map { it.strikethrough }.distinct().size > 1
        val doubleStrikeMixed = collectedRuns.map { it.doubleStrikethrough }.distinct().size > 1
        val subMixed = collectedRuns.map { it.subscript }.distinct().size > 1
        val supMixed = collectedRuns.map { it.superscript }.distinct().size > 1
        val allCapsMixed = collectedRuns.map { it.allCaps }.distinct().size > 1
        val smallCapsMixed = collectedRuns.map { it.smallCaps }.distinct().size > 1
        val hiddenMixed = collectedRuns.map { it.hidden }.distinct().size > 1
        val capsMixed = allCapsMixed || smallCapsMixed
        val kerningMixed = kernEnabledList.size > 1 || kerns.size > 1

        val alignments = paragraphs.map { it.alignment }.distinct()
        val listTypes = paragraphs.map { it.listType }.distinct()
        val lineSpacings = paragraphs.map { it.lineSpacing }.distinct()
        val spaceBefores = paragraphs.map { it.spaceBeforePt }.distinct()
        val spaceAfters = paragraphs.map { it.spaceAfterPt }.distinct()
        val shadings = paragraphs.map { it.shadingColorHex }.distinct()
        val styleNames = paragraphs.map { it.styleName }.distinct()

        return SelectionFormatState(
            fontFamily = fontFamily,
            fontSizePt = fontSizePt,
            bold = allBold,
            boldMixed = boldMixed,
            italic = allItalic,
            italicMixed = italicMixed,
            underline = allUnderline,
            doubleUnderline = allDoubleUnderline,
            underlineStyle = underlineStyle,
            underlineColorHex = underlineColorHex,
            underlineColorMixed = underlineColorMixed,
            strikethrough = allStrike,
            strikethroughMixed = strikeMixed,
            doubleStrikethrough = allDoubleStrike,
            doubleStrikethroughMixed = doubleStrikeMixed,
            subscript = allSub,
            subscriptMixed = subMixed,
            superscript = allSup,
            superscriptMixed = supMixed,
            allCaps = allCaps,
            allCapsMixed = allCapsMixed,
            smallCaps = allSmallCaps,
            smallCapsMixed = smallCapsMixed,
            hidden = allHidden,
            hiddenMixed = hiddenMixed,
            textScalePercent = if (scales.size == 1) scales.first() else null,
            characterSpacingEm = if (spacings.size == 1) spacings.first() else null,
            spacingType = if (spacingTypes.size == 1) spacingTypes.first() else null,
            spacingByPt = if (spacingPts.size == 1) spacingPts.first() else null,
            baselineShiftPt = if (shifts.size == 1) shifts.first() else null,
            positionType = if (positionTypes.size == 1) positionTypes.first() else null,
            positionByPt = if (positionPts.size == 1) positionPts.first() else null,
            kerningEnabled = if (kernEnabledList.size == 1) kernEnabledList.first() else null,
            kerningMinPt = if (kerns.size == 1) kerns.first() else null,
            kerningMixed = kerningMixed,
            ligatures = if (ligs.size == 1) ligs.first() else null,
            numberSpacing = if (numSpacings.size == 1) numSpacings.first() else null,
            numberForms = if (numForms.size == 1) numForms.first() else null,
            stylisticSet = if (styleSets.size == 1) styleSets.first() else null,
            contextualAlternates = if (ctxAlts.size == 1) ctxAlts.first() else null,
            textEffect = textEffect,
            textEffectPreset = textEffectPreset,
            textEffectColorHex = textEffectColorHex,
            highlightHex = highlightHex,
            hasHighlight = allHighlight,
            colorHex = colorHex,
            isAutomaticColor = isAutomaticColor,
            isColorMixed = isColorMixed,
            hasCustomColor = hasCustomColor,
            alignment = if (alignments.size == 1) alignments.first() else null,
            listType = if (listTypes.size == 1) listTypes.first() else null,
            lineSpacing = if (lineSpacings.size == 1) lineSpacings.first() else null,
            spaceBeforePt = if (spaceBefores.size == 1) spaceBefores.first() else null,
            spaceAfterPt = if (spaceAfters.size == 1) spaceAfters.first() else null,
            shadingColorHex = if (shadings.size == 1) shadings.first() else null,
            hasShading = paragraphs.all { it.shadingColorHex != null },
            hasBorders = paragraphs.all { it.borders.top || it.borders.bottom || it.borders.left || it.borders.right },
            styleName = if (styleNames.size == 1) styleNames.first() else null,
            isMixed = fontFamily == null || fontSizePt == null || textEffect == null || isColorMixed ||
                boldMixed || italicMixed || underlineMixed || strikeMixed || doubleStrikeMixed ||
                subMixed || supMixed || capsMixed || hiddenMixed ||
                spacingTypes.size > 1 || positionTypes.size > 1 || kerningMixed ||
                ligs.size > 1 || numSpacings.size > 1 || numForms.size > 1 || styleSets.size > 1 || ctxAlts.size > 1 ||
                (paragraphs.size > 1 && styleNames.size > 1)
        )
    }

    private fun isCombiningMark(ch: Char): Boolean {
        val t = Character.getType(ch)
        return t == Character.NON_SPACING_MARK.toInt() ||
            t == Character.COMBINING_SPACING_MARK.toInt() ||
            t == Character.ENCLOSING_MARK.toInt()
    }

    private fun isBengaliCodePoint(ch: Char): Boolean = ch.code in 0x0980..0x09FF

    private fun isWordChar(ch: Char): Boolean = ch.isLetterOrDigit() || isCombiningMark(ch)

    private fun isStandaloneEnglishPronounI(text: String, index: Int): Boolean {
        val ch = text[index]
        if (ch != 'i' && ch != 'I') return false
        val prevOk = index == 0 || !isWordChar(text[index - 1])
        if (!prevOk) return false
        if (index + 1 >= text.length) return true
        val next = text[index + 1]
        if (!isWordChar(next)) {
            if ((next == '\'' || next == '’') && index + 2 < text.length) {
                val tail = text.substring(index + 2).lowercase()
                return tail.startsWith("m") || tail.startsWith("d") ||
                    tail.startsWith("ll") || tail.startsWith("ve") ||
                    tail.startsWith("s") || tail.startsWith("re")
            }
            return true
        }
        return false
    }

    fun transformCaseString(slice: String, mode: String): String {
        return mapCasePerChar(slice, mode).joinToString("")
    }

    private fun mapCasePerChar(slice: String, mode: String): List<String> {
        if (slice.isEmpty()) return emptyList()
        val out = ArrayList<String>(slice.length)
        when (mode) {
            "UPPER" -> {
                for (ch in slice) {
                    if (isBengaliCodePoint(ch) || isCombiningMark(ch)) out.add(ch.toString())
                    else out.add(ch.toString().uppercase(java.util.Locale.US))
                }
            }
            "lower" -> {
                for (ch in slice) {
                    if (isBengaliCodePoint(ch) || isCombiningMark(ch)) out.add(ch.toString())
                    else out.add(ch.toString().lowercase(java.util.Locale.US))
                }
            }
            "Title" -> {
                var newWord = true
                for (i in slice.indices) {
                    val ch = slice[i]
                    when {
                        isCombiningMark(ch) -> out.add(ch.toString())
                        isBengaliCodePoint(ch) -> {
                            out.add(ch.toString())
                            newWord = !(ch.isLetterOrDigit() || isCombiningMark(ch))
                        }
                        ch.isLetter() -> {
                            out.add(
                                if (newWord) ch.toString().uppercase(java.util.Locale.US)
                                else ch.toString().lowercase(java.util.Locale.US)
                            )
                            newWord = false
                        }
                        ch.isDigit() -> {
                            out.add(ch.toString())
                            newWord = false
                        }
                        (ch == '\'' || ch == '’') && i > 0 && i + 1 < slice.length &&
                            slice[i - 1].isLetter() && slice[i + 1].isLetter() -> {
                            out.add(ch.toString())
                            newWord = false
                        }
                        else -> {
                            out.add(ch.toString())
                            newWord = true
                        }
                    }
                }
            }
            "Sentence" -> {
                var capNext = true
                for (i in slice.indices) {
                    val ch = slice[i]
                    when {
                        isCombiningMark(ch) -> out.add(ch.toString())
                        isBengaliCodePoint(ch) -> {
                            out.add(ch.toString())
                            if (ch == '।' || ch == '॥') {
                                capNext = true
                            } else if (ch.isLetter()) {
                                capNext = false
                            }
                        }
                        ch.isLetter() -> {
                            val transformedChar = when {
                                capNext -> {
                                    capNext = false
                                    ch.toString().uppercase(java.util.Locale.US)
                                }
                                isStandaloneEnglishPronounI(slice, i) -> {
                                    "I"
                                }
                                else -> {
                                    ch.toString().lowercase(java.util.Locale.US)
                                }
                            }
                            out.add(transformedChar)
                        }
                        else -> {
                            out.add(ch.toString())
                            val isDecimalDot = ch == '.' && i > 0 && i + 1 < slice.length &&
                                slice[i - 1].isDigit() && slice[i + 1].isDigit()
                            if (!isDecimalDot && (ch == '.' || ch == '!' || ch == '?' || ch == '\n')) {
                                capNext = true
                            }
                        }
                    }
                }
            }
            "tOGGLE" -> {
                for (ch in slice) {
                    when {
                        isBengaliCodePoint(ch) || isCombiningMark(ch) -> out.add(ch.toString())
                        ch.isUpperCase() -> out.add(ch.toString().lowercase(java.util.Locale.US))
                        ch.isLowerCase() -> out.add(ch.toString().uppercase(java.util.Locale.US))
                        else -> out.add(ch.toString())
                    }
                }
            }
            else -> {
                for (ch in slice) out.add(ch.toString())
            }
        }
        return out
    }

    fun applyCaseToRuns(para: ParagraphBlock, selStart: Int, selEnd: Int, mode: String): ParagraphBlock {
        val text = para.plainText()
        if (text.isEmpty()) return para
        val s = minOf(selStart, selEnd).coerceIn(0, text.length)
        val e = maxOf(selStart, selEnd).coerceIn(0, text.length)
        val (targetStart, targetEnd) = if (s < e) {
            GraphemeClusterHelper.snapRangeToClusters(text, s, e)
        } else {
            0 to text.length
        }
        if (targetEnd <= targetStart) return para
        val slice = text.substring(targetStart, targetEnd)
        val perChar = mapCasePerChar(slice, mode)
        val transformed = perChar.joinToString("")
        if (transformed == slice) return para

        val hiddenAndDeleted = para.runs.filter { it.isTrackedDeletion || it.hidden }
        val newRuns = mutableListOf<TextRun>()
        var pos = 0
        for (r in visibleRuns(para)) {
            val rEnd = pos + r.text.length
            if (rEnd <= targetStart || pos >= targetEnd) {
                newRuns.add(r)
            } else {
                val beforeEnd = minOf(rEnd, targetStart)
                if (beforeEnd > pos) {
                    newRuns.add(r.copy(id = UUID.randomUUID().toString(), text = r.text.substring(0, beforeEnd - pos)))
                }
                val midStart = maxOf(pos, targetStart)
                val midEnd = minOf(rEnd, targetEnd)
                if (midEnd > midStart) {
                    val sb = StringBuilder()
                    for (idx in midStart until midEnd) {
                        sb.append(perChar[idx - targetStart])
                    }
                    newRuns.add(r.copy(id = UUID.randomUUID().toString(), text = sb.toString()))
                }
                val afterStart = maxOf(pos, targetEnd)
                if (rEnd > afterStart) {
                    newRuns.add(r.copy(id = UUID.randomUUID().toString(), text = r.text.substring(afterStart - pos)))
                }
            }
            pos = rEnd
        }
        return para.copy(runs = mergeAdjacentRuns(newRuns, para.runs.firstOrNull() ?: TextRun()) + hiddenAndDeleted)
    }
}

object WordFontSizeSteps {
    val DROPDOWN_SIZES = listOf(
        8f, 9f, 10f, 10.5f, 11f, 12f, 14f, 16f, 18f, 20f, 22f, 24f, 26f, 28f, 36f, 48f, 72f
    )
    private val STEP_TABLE = listOf(
        1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f, 10f, 11f, 12f,
        14f, 16f, 18f, 20f, 22f, 24f, 26f, 28f, 36f, 48f, 72f, 80f, 88f, 96f
    )

    fun clamp(pt: Float): Float = pt.coerceIn(1f, 1638f)

    fun grow(currentPt: Float): Float {
        val c = clamp(currentPt)
        if (c < 96f) {
            return STEP_TABLE.firstOrNull { it > c + 0.001f } ?: 96f
        }
        val next = (((c + 0.001f) / 8f).toInt() + 1) * 8f
        return next.coerceIn(96f, 1638f)
    }

    fun shrink(currentPt: Float): Float {
        val c = clamp(currentPt)
        if (c <= 96f) {
            return STEP_TABLE.lastOrNull { it < c - 0.001f } ?: 1f
        }
        val prev = (((c - 0.001f) / 8f).toInt()) * 8f
        return prev.coerceAtLeast(96f)
    }

    fun format(pt: Float): String {
        val rounded = (kotlin.math.round(pt * 100f) / 100f)
        val intPart = rounded.toInt()
        return if (kotlin.math.abs(rounded - intPart) < 0.005f) {
            intPart.toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
        }
    }
}
