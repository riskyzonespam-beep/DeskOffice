package com.example.deskoffice.engine.table

import com.example.deskoffice.model.TableBlock
import com.example.deskoffice.model.TableCell
import com.example.deskoffice.model.TableRow
import java.util.Locale

/**
 * Evaluates Microsoft Word-style table formulas (=SUM(ABOVE), =AVERAGE(LEFT), =A1+B1, etc.)
 * and executes structural table operations (add/delete row/col, merge, split, sort).
 */
object TableFormulaEngine {

    fun recalculateTable(table: TableBlock): TableBlock {
        val updatedRows = table.rows.mapIndexed { rIdx, row ->
            val updatedCells = row.cells.mapIndexed { cIdx, cell ->
                val formula = cell.formula?.trim()
                if (!formula.isNullOrEmpty() && formula.startsWith("=")) {
                    val result = evaluateFormula(formula, table, rIdx, cIdx)
                    cell.copy(text = result)
                } else {
                    cell
                }
            }
            row.copy(cells = updatedCells)
        }
        return table.copy(rows = updatedRows)
    }

    fun evaluateFormula(formula: String, table: TableBlock, rowIdx: Int, colIdx: Int): String {
        val expr = formula.removePrefix("=").trim().uppercase(Locale.US)
        return try {
            val funcMatch = Regex("""^(SUM|AVERAGE|AVG|COUNT|MIN|MAX)\(([^)]+)\)$""").find(expr)
            if (funcMatch != null) {
                val fn = funcMatch.groupValues[1]
                val arg = funcMatch.groupValues[2].trim()
                val values = resolveRangeValues(arg, table, rowIdx, colIdx)
                val num = when (fn) {
                    "SUM" -> values.sum()
                    "AVERAGE", "AVG" -> if (values.isEmpty()) 0.0 else values.average()
                    "COUNT" -> values.size.toDouble()
                    "MIN" -> values.minOrNull() ?: 0.0
                    "MAX" -> values.maxOrNull() ?: 0.0
                    else -> 0.0
                }
                formatNumber(num)
            } else {
                // Binary or cell reference expression e.g. A1+B1 or A1*2
                val replaced = Regex("""([A-Z]+)(\d+)""").replace(expr) { m ->
                    val c = colLettersToIndex(m.groupValues[1])
                    val r = m.groupValues[2].toInt() - 1
                    val valNum = table.rows.getOrNull(r)?.cells?.getOrNull(c)?.text?.toDoubleOrNull() ?: 0.0
                    valNum.toString()
                }
                formatNumber(evalSimpleMath(replaced))
            }
        } catch (_: Exception) {
            "!ERR"
        }
    }

    private fun resolveRangeValues(arg: String, table: TableBlock, rowIdx: Int, colIdx: Int): List<Double> {
        return when (arg) {
            "ABOVE" -> (0 until rowIdx).mapNotNull { r -> table.rows.getOrNull(r)?.cells?.getOrNull(colIdx)?.text?.trim()?.toDoubleOrNull() }
            "BELOW" -> (rowIdx + 1 until table.rows.size).mapNotNull { r -> table.rows.getOrNull(r)?.cells?.getOrNull(colIdx)?.text?.trim()?.toDoubleOrNull() }
            "LEFT" -> (0 until colIdx).mapNotNull { c -> table.rows.getOrNull(rowIdx)?.cells?.getOrNull(c)?.text?.trim()?.toDoubleOrNull() }
            "RIGHT" -> {
                val row = table.rows.getOrNull(rowIdx) ?: return emptyList()
                (colIdx + 1 until row.cells.size).mapNotNull { c -> row.cells[c].text.trim().toDoubleOrNull() }
            }
            else -> {
                val rangeParts = arg.split(":")
                if (rangeParts.size == 2) {
                    val (r1, c1) = parseCellRef(rangeParts[0].trim()) ?: return emptyList()
                    val (r2, c2) = parseCellRef(rangeParts[1].trim()) ?: return emptyList()
                    val list = mutableListOf<Double>()
                    for (r in minOf(r1, r2)..maxOf(r1, r2)) {
                        for (c in minOf(c1, c2)..maxOf(c1, c2)) {
                            table.rows.getOrNull(r)?.cells?.getOrNull(c)?.text?.trim()?.toDoubleOrNull()?.let { list.add(it) }
                        }
                    }
                    list
                } else {
                    arg.split(",").mapNotNull { token ->
                        val ref = parseCellRef(token.trim())
                        if (ref != null) {
                            table.rows.getOrNull(ref.first)?.cells?.getOrNull(ref.second)?.text?.trim()?.toDoubleOrNull()
                        } else {
                            token.trim().toDoubleOrNull()
                        }
                    }
                }
            }
        }
    }

    private fun parseCellRef(ref: String): Pair<Int, Int>? {
        val m = Regex("""^([A-Z]+)(\d+)$""").find(ref) ?: return null
        val col = colLettersToIndex(m.groupValues[1])
        val row = m.groupValues[2].toIntOrNull()?.minus(1) ?: return null
        return row to col
    }

    private fun colLettersToIndex(letters: String): Int {
        var result = 0
        for (ch in letters) {
            result = result * 26 + (ch - 'A' + 1)
        }
        return result - 1
    }

    private fun evalSimpleMath(expr: String): Double {
        val clean = expr.replace(" ", "")
        val tokens = mutableListOf<String>()
        var numBuf = StringBuilder()
        for (i in clean.indices) {
            val ch = clean[i]
            if (ch.isDigit() || ch == '.') {
                numBuf.append(ch)
            } else if (ch in setOf('+', '-', '*', '/')) {
                if (numBuf.isNotEmpty()) {
                    tokens.add(numBuf.toString())
                    numBuf = StringBuilder()
                }
                tokens.add(ch.toString())
            }
        }
        if (numBuf.isNotEmpty()) tokens.add(numBuf.toString())
        if (tokens.isEmpty()) return 0.0

        // First pass: * and /
        val reduced = mutableListOf<String>()
        var idx = 0
        while (idx < tokens.size) {
            val t = tokens[idx]
            if ((t == "*" || t == "/") && reduced.isNotEmpty() && idx + 1 < tokens.size) {
                val left = reduced.removeAt(reduced.lastIndex).toDoubleOrNull() ?: 0.0
                val right = tokens[idx + 1].toDoubleOrNull() ?: 1.0
                val res = if (t == "*") left * right else if (right != 0.0) left / right else 0.0
                reduced.add(res.toString())
                idx += 2
            } else {
                reduced.add(t)
                idx++
            }
        }
        // Second pass: + and -
        var acc = reduced.firstOrNull()?.toDoubleOrNull() ?: 0.0
        idx = 1
        while (idx + 1 < reduced.size) {
            val op = reduced[idx]
            val rhs = reduced[idx + 1].toDoubleOrNull() ?: 0.0
            acc = if (op == "+") acc + rhs else acc - rhs
            idx += 2
        }
        return acc
    }

    private fun formatNumber(value: Double): String {
        return if (value == value.toLong().toDouble()) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value)
        }
    }

    fun addRow(table: TableBlock, afterRowIndex: Int = table.rows.lastIndex): TableBlock {
        val colCount = table.rows.firstOrNull()?.cells?.size ?: 3
        val newCells = List(colCount) { TableCell() }
        val insertAt = (afterRowIndex + 1).coerceIn(0, table.rows.size)
        val newRows = table.rows.toMutableList().apply { add(insertAt, TableRow(cells = newCells)) }
        return recalculateTable(table.copy(rows = newRows))
    }

    fun deleteRow(table: TableBlock, rowIndex: Int): TableBlock {
        if (table.rows.size <= 1 || rowIndex !in table.rows.indices) return table
        val newRows = table.rows.toMutableList().apply { removeAt(rowIndex) }
        return recalculateTable(table.copy(rows = newRows))
    }

    fun addColumn(table: TableBlock, afterColIndex: Int = (table.rows.firstOrNull()?.cells?.lastIndex ?: 0)): TableBlock {
        val newRows = table.rows.mapIndexed { rIdx, row ->
            val insertAt = (afterColIndex + 1).coerceIn(0, row.cells.size)
            val newCell = if (rIdx == 0) TableCell(text = "Col ${insertAt + 1}", bold = true) else TableCell()
            row.copy(cells = row.cells.toMutableList().apply { add(insertAt, newCell) })
        }
        return recalculateTable(table.copy(rows = newRows))
    }

    fun deleteColumn(table: TableBlock, colIndex: Int): TableBlock {
        val colCount = table.rows.firstOrNull()?.cells?.size ?: 0
        if (colCount <= 1 || colIndex !in 0 until colCount) return table
        val newRows = table.rows.map { row ->
            row.copy(cells = row.cells.filterIndexed { i, _ -> i != colIndex })
        }
        return recalculateTable(table.copy(rows = newRows))
    }

    fun mergeRight(table: TableBlock, rowIndex: Int, colIndex: Int): TableBlock {
        val row = table.rows.getOrNull(rowIndex) ?: return table
        val cell = row.cells.getOrNull(colIndex) ?: return table
        val targetIdx = colIndex + cell.colSpan
        val nextCell = row.cells.getOrNull(targetIdx) ?: return table
        if (nextCell.isMergedPlaceholder) return table
        val combinedText = listOf(cell.text, nextCell.text).filter { it.isNotBlank() }.joinToString(" ")
        val updatedCells = row.cells.mapIndexed { idx, c ->
            when (idx) {
                colIndex -> c.copy(text = combinedText, colSpan = cell.colSpan + nextCell.colSpan)
                targetIdx -> c.copy(text = "", isMergedPlaceholder = true)
                else -> c
            }
        }
        val newRows = table.rows.mapIndexed { r, rw -> if (r == rowIndex) rw.copy(cells = updatedCells) else rw }
        return table.copy(rows = newRows)
    }

    fun splitCell(table: TableBlock, rowIndex: Int, colIndex: Int): TableBlock {
        val row = table.rows.getOrNull(rowIndex) ?: return table
        val cell = row.cells.getOrNull(colIndex) ?: return table
        if (cell.colSpan <= 1) return table
        val updatedCells = row.cells.mapIndexed { idx, c ->
            when {
                idx == colIndex -> c.copy(colSpan = 1)
                idx in (colIndex + 1) until (colIndex + cell.colSpan) -> c.copy(isMergedPlaceholder = false)
                else -> c
            }
        }
        val newRows = table.rows.mapIndexed { r, rw -> if (r == rowIndex) rw.copy(cells = updatedCells) else rw }
        return table.copy(rows = newRows)
    }

    fun sortByColumn(table: TableBlock, colIndex: Int, ascending: Boolean, hasHeaderRow: Boolean = true): TableBlock {
        if (table.rows.size <= 1) return table
        val header = if (hasHeaderRow) listOf(table.rows.first()) else emptyList()
        val dataRows = if (hasHeaderRow) table.rows.drop(1) else table.rows
        val comparator = Comparator<TableRow> { a, b ->
            val sa = a.cells.getOrNull(colIndex)?.text?.trim() ?: ""
            val sb = b.cells.getOrNull(colIndex)?.text?.trim() ?: ""
            val da = sa.toDoubleOrNull()
            val db = sb.toDoubleOrNull()
            val cmp = if (da != null && db != null) da.compareTo(db) else sa.compareTo(sb, ignoreCase = true)
            if (ascending) cmp else -cmp
        }
        return table.copy(rows = header + dataRows.sortedWith(comparator))
    }
}
