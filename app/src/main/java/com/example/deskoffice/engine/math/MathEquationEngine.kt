package com.example.deskoffice.engine.math

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.max

sealed interface MathNode {
    data class Row(val items: List<MathNode>) : MathNode
    data class Text(val text: String, val isItalic: Boolean = false) : MathNode
    data class Fraction(val numerator: MathNode, val denominator: MathNode) : MathNode
    data class Sqrt(val radicand: MathNode, val index: MathNode? = null) : MathNode
    data class SupSub(val base: MathNode, val sup: MathNode? = null, val sub: MathNode? = null) : MathNode
    data class BigOp(val symbol: String, val upper: MathNode? = null, val lower: MathNode? = null) : MathNode
    data class Matrix(val rows: List<List<MathNode>>, val leftDelim: String, val rightDelim: String) : MathNode
}

/**
 * Offline LaTeX Parser & Native Canvas Renderer for fractions, roots, integrals, summations,
 * limits, powers, subscripts, matrices, determinants, Greek letters, and mathematical operators.
 */
object MathEquationEngine {

    private val latexSymbols: Map<String, String> = mapOf(
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ε",
        "zeta" to "ζ", "eta" to "η", "theta" to "θ", "iota" to "ι", "kappa" to "κ",
        "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ", "pi" to "π",
        "rho" to "ρ", "sigma" to "σ", "tau" to "τ", "upsilon" to "υ", "phi" to "φ",
        "chi" to "χ", "psi" to "ψ", "omega" to "ω",
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ", "Xi" to "Ξ",
        "Pi" to "Π", "Sigma" to "Σ", "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
        "pm" to "±", "mp" to "∓", "times" to "×", "div" to "÷", "cdot" to "·",
        "leq" to "≤", "geq" to "≥", "neq" to "≠", "approx" to "≈", "equiv" to "≡",
        "infty" to "∞", "partial" to "∂", "nabla" to "∇", "forall" to "∀", "exists" to "∃",
        "in" to "∈", "notin" to "∉", "subset" to "⊂", "subseteq" to "⊆", "cup" to "∪", "cap" to "∩",
        "emptyset" to "∅", "rightarrow" to "→", "leftarrow" to "←", "Rightarrow" to "⇒", "iff" to "⇔",
        "therefore" to "∴", "because" to "∵", "angle" to "∠", "perp" to "⊥", "parallel" to "∥",
        "sin" to "sin", "cos" to "cos", "tan" to "tan", "cot" to "cot", "sec" to "sec", "csc" to "csc",
        "log" to "log", "ln" to "ln", "exp" to "exp", "det" to "det", "deg" to "°",
        "int" to "∫", "iint" to "∬", "iiint" to "∭", "oint" to "∮",
        "sum" to "∑", "prod" to "∏", "lim" to "lim"
    )

    private val bigOps = setOf("int", "iint", "iiint", "oint", "sum", "prod", "lim")

    fun parse(latex: String): MathNode {
        val parser = LatexParser(latex.trim())
        return parser.parseSequence(stopTokens = emptySet())
    }

    private class LatexParser(private val src: String) {
        private var pos = 0

        fun parseSequence(stopTokens: Set<String>): MathNode {
            val items = mutableListOf<MathNode>()
            while (pos < src.length) {
                skipSpaces()
                if (pos >= src.length) break
                val matchedStop = stopTokens.firstOrNull { src.startsWith(it, pos) }
                if (matchedStop != null) break
                if (src[pos] == '}') break

                val atom = parseAtom()
                if (atom != null) {
                    val decorated = parseSupSub(atom)
                    items.add(decorated)
                }
            }
            return if (items.size == 1) items[0] else MathNode.Row(items)
        }

        private fun parseAtom(): MathNode? {
            skipSpaces()
            if (pos >= src.length) return null
            val ch = src[pos]
            if (ch == '{') {
                pos++
                val inner = parseSequence(setOf("}"))
                if (pos < src.length && src[pos] == '}') pos++
                return inner
            }
            if (ch == '\\') {
                pos++
                val cmd = readCommand()
                return when (cmd) {
                    "frac", "dfrac" -> {
                        val num = parseGroupOrToken()
                        val den = parseGroupOrToken()
                        MathNode.Fraction(num, den)
                    }
                    "sqrt" -> {
                        skipSpaces()
                        var indexNode: MathNode? = null
                        if (pos < src.length && src[pos] == '[') {
                            pos++
                            indexNode = parseSequence(setOf("]"))
                            if (pos < src.length && src[pos] == ']') pos++
                        }
                        val rad = parseGroupOrToken()
                        MathNode.Sqrt(rad, indexNode)
                    }
                    "begin" -> parseEnvironment()
                    "left", "right" -> {
                        skipSpaces()
                        if (pos < src.length) {
                            val d = src[pos++]
                            MathNode.Text(if (d == '.') "" else d.toString())
                        } else MathNode.Text("")
                    }
                    in bigOps -> {
                        val sym = latexSymbols[cmd] ?: cmd
                        var sub: MathNode? = null
                        var sup: MathNode? = null
                        repeat(2) {
                            skipSpaces()
                            if (pos < src.length && src[pos] == '_') {
                                pos++
                                sub = parseGroupOrToken()
                            } else if (pos < src.length && src[pos] == '^') {
                                pos++
                                sup = parseGroupOrToken()
                            }
                        }
                        MathNode.BigOp(sym, sup, sub)
                    }
                    "text", "mathrm" -> {
                        val inner = parseGroupOrToken()
                        inner
                    }
                    else -> {
                        val sym = latexSymbols[cmd] ?: "\\$cmd"
                        MathNode.Text(sym, isItalic = false)
                    }
                }
            }
            pos++
            return MathNode.Text(ch.toString(), isItalic = ch.isLetter())
        }

        private fun parseSupSub(base: MathNode): MathNode {
            var sup: MathNode? = null
            var sub: MathNode? = null
            repeat(2) {
                skipSpaces()
                if (pos < src.length && src[pos] == '^') {
                    pos++
                    sup = parseGroupOrToken()
                } else if (pos < src.length && src[pos] == '_') {
                    pos++
                    sub = parseGroupOrToken()
                }
            }
            return if (sup != null || sub != null) MathNode.SupSub(base, sup, sub) else base
        }

        private fun parseGroupOrToken(): MathNode {
            skipSpaces()
            if (pos >= src.length) return MathNode.Text("")
            return if (src[pos] == '{') {
                pos++
                val node = parseSequence(setOf("}"))
                if (pos < src.length && src[pos] == '}') pos++
                node
            } else {
                parseAtom() ?: MathNode.Text("")
            }
        }

        private fun parseEnvironment(): MathNode {
            skipSpaces()
            if (pos < src.length && src[pos] == '{') pos++
            val envEnd = src.indexOf('}', pos)
            val envName = if (envEnd >= 0) {
                val n = src.substring(pos, envEnd)
                pos = envEnd + 1
                n
            } else ""

            val endTag = "\\end{$envName}"
            val rows = mutableListOf<List<MathNode>>()
            var currentRow = mutableListOf<MathNode>()

            while (pos < src.length && !src.startsWith(endTag, pos)) {
                val cell = parseSequence(setOf("&", "\\\\", endTag))
                currentRow.add(cell)
                when {
                    src.startsWith("&", pos) -> pos++
                    src.startsWith("\\\\", pos) -> {
                        pos += 2
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    src.startsWith(endTag, pos) -> break
                    else -> break
                }
            }
            if (currentRow.isNotEmpty()) rows.add(currentRow)
            if (src.startsWith(endTag, pos)) pos += endTag.length

            val (leftD, rightD) = when (envName) {
                "pmatrix" -> "(" to ")"
                "bmatrix" -> "[" to "]"
                "vmatrix" -> "|" to "|"
                "Bmatrix" -> "{" to "}"
                else -> "[" to "]"
            }
            return MathNode.Matrix(rows, leftD, rightD)
        }

        private fun readCommand(): String {
            val start = pos
            if (pos < src.length && !src[pos].isLetter()) {
                pos++
                return src.substring(start, pos)
            }
            while (pos < src.length && src[pos].isLetter()) pos++
            return src.substring(start, pos)
        }

        private fun skipSpaces() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }

    data class BoxMetrics(
        val width: Float,
        val ascent: Float,
        val descent: Float
    ) {
        val height: Float get() = ascent + descent
    }

    fun measure(node: MathNode, fontSizePx: Float, paint: Paint): BoxMetrics {
        paint.textSize = fontSizePx
        return when (node) {
            is MathNode.Text -> {
                val w = paint.measureText(node.text) + if (node.text.isNotEmpty()) 1f else 0f
                val fm = paint.fontMetrics
                BoxMetrics(w, -fm.ascent, fm.descent)
            }
            is MathNode.Row -> {
                if (node.items.isEmpty()) return BoxMetrics(0f, fontSizePx * 0.8f, fontSizePx * 0.2f)
                var totalW = 0f
                var maxA = 0f
                var maxD = 0f
                node.items.forEach {
                    val m = measure(it, fontSizePx, paint)
                    totalW += m.width
                    maxA = max(maxA, m.ascent)
                    maxD = max(maxD, m.descent)
                }
                BoxMetrics(totalW, maxA, maxD)
            }
            is MathNode.Fraction -> {
                val subSize = fontSizePx * 0.82f
                val numM = measure(node.numerator, subSize, paint)
                val denM = measure(node.denominator, subSize, paint)
                val w = max(numM.width, denM.width) + fontSizePx * 0.4f
                val gap = fontSizePx * 0.2f
                BoxMetrics(w, numM.height + gap + fontSizePx * 0.25f, denM.height + gap)
            }
            is MathNode.Sqrt -> {
                val innerM = measure(node.radicand, fontSizePx, paint)
                val idxW = node.index?.let { measure(it, fontSizePx * 0.55f, paint).width } ?: 0f
                val hookW = fontSizePx * 0.6f + idxW
                BoxMetrics(innerM.width + hookW + fontSizePx * 0.2f, innerM.ascent + fontSizePx * 0.28f, innerM.descent + 2f)
            }
            is MathNode.SupSub -> {
                val baseM = measure(node.base, fontSizePx, paint)
                val scriptSize = fontSizePx * 0.68f
                val supM = node.sup?.let { measure(it, scriptSize, paint) }
                val subM = node.sub?.let { measure(it, scriptSize, paint) }
                val extraW = max(supM?.width ?: 0f, subM?.width ?: 0f) + 2f
                val a = max(baseM.ascent, (supM?.height ?: 0f) + baseM.ascent * 0.45f)
                val d = max(baseM.descent, (subM?.height ?: 0f) + baseM.descent * 0.35f)
                BoxMetrics(baseM.width + extraW, a, d)
            }
            is MathNode.BigOp -> {
                val opSize = fontSizePx * 1.45f
                paint.textSize = opSize
                val symW = paint.measureText(node.symbol)
                val limitSize = fontSizePx * 0.65f
                val upM = node.upper?.let { measure(it, limitSize, paint) }
                val lowM = node.lower?.let { measure(it, limitSize, paint) }
                val w = max(symW, max(upM?.width ?: 0f, lowM?.width ?: 0f)) + fontSizePx * 0.3f
                val a = opSize * 0.65f + (upM?.height ?: 0f)
                val d = opSize * 0.35f + (lowM?.height ?: 0f)
                BoxMetrics(w, a, d)
            }
            is MathNode.Matrix -> {
                val cellSize = fontSizePx * 0.88f
                val colCount = node.rows.maxOfOrNull { it.size } ?: 1
                val colWidths = FloatArray(colCount)
                var totalH = 0f
                node.rows.forEach { row ->
                    var rowH = cellSize * 1.2f
                    row.forEachIndexed { cIdx, cell ->
                        val m = measure(cell, cellSize, paint)
                        colWidths[cIdx] = max(colWidths[cIdx], m.width)
                        rowH = max(rowH, m.height + 6f)
                    }
                    totalH += rowH
                }
                val contentW = colWidths.sum() + (colCount - 1).coerceAtLeast(0) * fontSizePx * 0.6f
                val delimW = fontSizePx * 0.8f
                BoxMetrics(contentW + delimW, totalH * 0.55f, totalH * 0.45f)
            }
        }
    }

    fun draw(
        canvas: Canvas,
        node: MathNode,
        x: Float,
        baselineY: Float,
        fontSizePx: Float,
        paint: Paint
    ) {
        paint.textSize = fontSizePx
        when (node) {
            is MathNode.Text -> {
                val prevTypeface = paint.typeface
                paint.typeface = if (node.isItalic) {
                    Typeface.create(prevTypeface ?: Typeface.SERIF, Typeface.ITALIC)
                } else {
                    Typeface.create(prevTypeface ?: Typeface.SERIF, Typeface.NORMAL)
                }
                canvas.drawText(node.text, x, baselineY, paint)
                paint.typeface = prevTypeface
            }
            is MathNode.Row -> {
                var cx = x
                node.items.forEach { item ->
                    val m = measure(item, fontSizePx, paint)
                    draw(canvas, item, cx, baselineY, fontSizePx, paint)
                    cx += m.width
                }
            }
            is MathNode.Fraction -> {
                val subSize = fontSizePx * 0.82f
                val numM = measure(node.numerator, subSize, paint)
                val denM = measure(node.denominator, subSize, paint)
                val totalW = max(numM.width, denM.width) + fontSizePx * 0.4f
                val barY = baselineY - fontSizePx * 0.32f
                val prevStroke = paint.strokeWidth
                paint.strokeWidth = max(1.5f, fontSizePx * 0.06f)
                canvas.drawLine(x + 2f, barY, x + totalW - 2f, barY, paint)
                paint.strokeWidth = prevStroke
                val numX = x + (totalW - numM.width) / 2f
                val denX = x + (totalW - denM.width) / 2f
                draw(canvas, node.numerator, numX, barY - numM.descent - fontSizePx * 0.1f, subSize, paint)
                draw(canvas, node.denominator, denX, barY + denM.ascent + fontSizePx * 0.14f, subSize, paint)
            }
            is MathNode.Sqrt -> {
                val innerM = measure(node.radicand, fontSizePx, paint)
                val idxM = node.index?.let { measure(it, fontSizePx * 0.55f, paint) }
                val idxW = idxM?.width ?: 0f
                val hookStartX = x + idxW
                val hookW = fontSizePx * 0.6f
                val topY = baselineY - innerM.ascent - fontSizePx * 0.14f
                val botY = baselineY + innerM.descent

                idxM?.let {
                    draw(canvas, node.index!!, x, topY + (botY - topY) * 0.42f, fontSizePx * 0.55f, paint)
                }

                val prevStroke = paint.strokeWidth
                paint.strokeWidth = max(1.5f, fontSizePx * 0.06f)
                val midY = (topY + botY) * 0.55f
                canvas.drawLine(hookStartX, midY, hookStartX + hookW * 0.35f, botY, paint)
                canvas.drawLine(hookStartX + hookW * 0.35f, botY, hookStartX + hookW, topY, paint)
                canvas.drawLine(hookStartX + hookW, topY, hookStartX + hookW + innerM.width + fontSizePx * 0.12f, topY, paint)
                paint.strokeWidth = prevStroke

                draw(canvas, node.radicand, hookStartX + hookW + fontSizePx * 0.06f, baselineY, fontSizePx, paint)
            }
            is MathNode.SupSub -> {
                val baseM = measure(node.base, fontSizePx, paint)
                draw(canvas, node.base, x, baselineY, fontSizePx, paint)
                val scriptSize = fontSizePx * 0.68f
                val sx = x + baseM.width + 1f
                node.sup?.let {
                    draw(canvas, it, sx, baselineY - baseM.ascent * 0.52f, scriptSize, paint)
                }
                node.sub?.let {
                    draw(canvas, it, sx, baselineY + fontSizePx * 0.25f, scriptSize, paint)
                }
            }
            is MathNode.BigOp -> {
                val opSize = fontSizePx * 1.45f
                val limitSize = fontSizePx * 0.65f
                val upM = node.upper?.let { measure(it, limitSize, paint) }
                val lowM = node.lower?.let { measure(it, limitSize, paint) }
                paint.textSize = opSize
                val symW = paint.measureText(node.symbol)
                val totalW = max(symW, max(upM?.width ?: 0f, lowM?.width ?: 0f)) + fontSizePx * 0.3f

                val symX = x + (totalW - symW) / 2f
                canvas.drawText(node.symbol, symX, baselineY + opSize * 0.14f, paint)

                node.upper?.let {
                    val ux = x + (totalW - (upM?.width ?: 0f)) / 2f
                    draw(canvas, it, ux, baselineY - opSize * 0.62f, limitSize, paint)
                }
                node.lower?.let {
                    val lx = x + (totalW - (lowM?.width ?: 0f)) / 2f
                    draw(canvas, it, lx, baselineY + opSize * 0.45f + (lowM?.ascent ?: 0f) * 0.5f, limitSize, paint)
                }
            }
            is MathNode.Matrix -> {
                val m = measure(node, fontSizePx, paint)
                val cellSize = fontSizePx * 0.88f
                val colCount = node.rows.maxOfOrNull { it.size } ?: 1
                val colWidths = FloatArray(colCount)
                val rowHeights = FloatArray(node.rows.size)
                node.rows.forEachIndexed { rIdx, row ->
                    var rh = cellSize * 1.2f
                    row.forEachIndexed { cIdx, cell ->
                        val cm = measure(cell, cellSize, paint)
                        colWidths[cIdx] = max(colWidths[cIdx], cm.width)
                        rh = max(rh, cm.height + 6f)
                    }
                    rowHeights[rIdx] = rh
                }

                val topY = baselineY - m.ascent
                val botY = baselineY + m.descent
                val prevStroke = paint.strokeWidth
                paint.strokeWidth = max(1.5f, fontSizePx * 0.06f)

                // Draw left delimiter
                val lx = x + fontSizePx * 0.2f
                val rx = x + m.width - fontSizePx * 0.2f
                drawBracket(canvas, node.leftDelim, lx, topY, botY, true, paint)
                drawBracket(canvas, node.rightDelim, rx, topY, botY, false, paint)
                paint.strokeWidth = prevStroke

                var cy = topY
                node.rows.forEachIndexed { rIdx, row ->
                    var cx = x + fontSizePx * 0.45f
                    val rh = rowHeights[rIdx]
                    row.forEachIndexed { cIdx, cell ->
                        val cm = measure(cell, cellSize, paint)
                        val cellBaseY = cy + (rh - cm.height) / 2f + cm.ascent
                        val cellX = cx + (colWidths[cIdx] - cm.width) / 2f
                        draw(canvas, cell, cellX, cellBaseY, cellSize, paint)
                        cx += colWidths[cIdx] + fontSizePx * 0.6f
                    }
                    cy += rh
                }
            }
        }
    }

    private fun drawBracket(
        canvas: Canvas,
        delim: String,
        x: Float,
        topY: Float,
        botY: Float,
        isLeft: Boolean,
        paint: Paint
    ) {
        val arm = 6f * (if (isLeft) 1f else -1f)
        when (delim) {
            "[" -> {
                canvas.drawLine(x, topY, x, botY, paint)
                canvas.drawLine(x, topY, x + arm, topY, paint)
                canvas.drawLine(x, botY, x + arm, botY, paint)
            }
            "|" -> {
                canvas.drawLine(x, topY, x, botY, paint)
            }
            else -> {
                val midY = (topY + botY) / 2f
                canvas.drawLine(x + arm, topY, x, midY, paint)
                canvas.drawLine(x, midY, x + arm, botY, paint)
            }
        }
    }
}
