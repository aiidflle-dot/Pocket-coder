package com.pocketcoder.app.domain

import com.pocketcoder.app.data.model.DiffLine
import com.pocketcoder.app.data.model.DiffLineType
import com.pocketcoder.app.data.model.DiffResult
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin line diff engine optimized for smartphone unified diff views.
 * Computes exact LCS diffs for typical source files and gracefully falls back
 * to prefix/suffix trimming on very large files to avoid O(n*m) memory spikes.
 */
object DiffEngine {

    private const val MAX_LCS_CELLS = 400_000

    fun compute(
        oldText: String?,
        newText: String,
        contextLines: Int = 3,
        fullFile: Boolean = false
    ): DiffResult {
        val oldLines = splitLines(oldText ?: "")
        val newLines = splitLines(newText)

        if (oldText == null) {
            val lines = if (newText.isEmpty()) {
                emptyList()
            } else {
                newLines.mapIndexed { idx, line ->
                    DiffLine(DiffLineType.ADDED, null, idx + 1, line)
                }
            }
            return DiffResult(lines = lines, addedCount = lines.size, removedCount = 0)
        }

        if (oldLines == newLines) {
            val lines = if (fullFile) {
                oldLines.mapIndexed { idx, line ->
                    DiffLine(DiffLineType.CONTEXT, idx + 1, idx + 1, line)
                }
            } else {
                emptyList()
            }
            return DiffResult(lines = lines, addedCount = 0, removedCount = 0)
        }

        // Trim common prefix and suffix for speed and minimal DP table size.
        var prefixLen = 0
        val minLen = min(oldLines.size, newLines.size)
        while (prefixLen < minLen && oldLines[prefixLen] == newLines[prefixLen]) {
            prefixLen++
        }

        var oldEnd = oldLines.size
        var newEnd = newLines.size
        while (oldEnd > prefixLen && newEnd > prefixLen &&
            oldLines[oldEnd - 1] == newLines[newEnd - 1]
        ) {
            oldEnd--
            newEnd--
        }

        val middleOld = oldLines.subList(prefixLen, oldEnd)
        val middleNew = newLines.subList(prefixLen, newEnd)

        val allLines = mutableListOf<DiffLine>()
        var added = 0
        var removed = 0
        var truncated = false

        // Prefix context
        for (i in 0 until prefixLen) {
            allLines.add(DiffLine(DiffLineType.CONTEXT, i + 1, i + 1, oldLines[i]))
        }

        val cells = middleOld.size.toLong() * middleNew.size.toLong()
        if (cells <= MAX_LCS_CELLS) {
            val middleDiff = computeLcsDiff(middleOld, middleNew, prefixLen + 1, prefixLen + 1)
            for (d in middleDiff) {
                allLines.add(d)
                when (d.type) {
                    DiffLineType.ADDED -> added++
                    DiffLineType.REMOVED -> removed++
                    else -> Unit
                }
            }
        } else {
            // Memory-safe fallback for huge files: show removed block then added block.
            truncated = true
            val maxBlock = 300
            middleOld.take(maxBlock).forEachIndexed { idx, line ->
                allLines.add(DiffLine(DiffLineType.REMOVED, prefixLen + idx + 1, null, line))
                removed++
            }
            if (middleOld.size > maxBlock) {
                allLines.add(
                    DiffLine(
                        DiffLineType.HUNK_HEADER,
                        null,
                        null,
                        "... ${middleOld.size - maxBlock} more removed lines omitted ..."
                    )
                )
            }
            middleNew.take(maxBlock).forEachIndexed { idx, line ->
                allLines.add(DiffLine(DiffLineType.ADDED, null, prefixLen + idx + 1, line))
                added++
            }
            if (middleNew.size > maxBlock) {
                allLines.add(
                    DiffLine(
                        DiffLineType.HUNK_HEADER,
                        null,
                        null,
                        "... ${middleNew.size - maxBlock} more added lines omitted ..."
                    )
                )
            }
        }

        // Suffix context
        val suffixCount = oldLines.size - oldEnd
        for (i in 0 until suffixCount) {
            allLines.add(
                DiffLine(
                    DiffLineType.CONTEXT,
                    oldEnd + i + 1,
                    newEnd + i + 1,
                    oldLines[oldEnd + i]
                )
            )
        }

        val finalLines = if (fullFile) {
            allLines
        } else {
            collapseContext(allLines, contextLines)
        }

        return DiffResult(
            lines = finalLines,
            addedCount = added,
            removedCount = removed,
            isTruncated = truncated
        )
    }

    private fun computeLcsDiff(
        oldLines: List<String>,
        newLines: List<String>,
        oldOffset: Int,
        newOffset: Int
    ): List<DiffLine> {
        val m = oldLines.size
        val n = newLines.size
        val dp = Array(m + 1) { IntArray(n + 1) }

        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (oldLines[i] == newLines[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    max(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val result = mutableListOf<DiffLine>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                oldLines[i] == newLines[j] -> {
                    result.add(DiffLine(DiffLineType.CONTEXT, oldOffset + i, newOffset + j, oldLines[i]))
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    result.add(DiffLine(DiffLineType.REMOVED, oldOffset + i, null, oldLines[i]))
                    i++
                }
                else -> {
                    result.add(DiffLine(DiffLineType.ADDED, null, newOffset + j, newLines[j]))
                    j++
                }
            }
        }
        while (i < m) {
            result.add(DiffLine(DiffLineType.REMOVED, oldOffset + i, null, oldLines[i]))
            i++
        }
        while (j < n) {
            result.add(DiffLine(DiffLineType.ADDED, null, newOffset + j, newLines[j]))
            j++
        }
        return result
    }

    private fun collapseContext(lines: List<DiffLine>, contextLines: Int): List<DiffLine> {
        if (lines.isEmpty()) return emptyList()
        val changeIndices = lines.indices.filter { lines[it].type != DiffLineType.CONTEXT }
        if (changeIndices.isEmpty()) return emptyList()

        val include = BooleanArray(lines.size)
        for (idx in changeIndices) {
            val start = max(0, idx - contextLines)
            val end = min(lines.lastIndex, idx + contextLines)
            for (k in start..end) {
                include[k] = true
            }
        }

        val result = mutableListOf<DiffLine>()
        var idx = 0
        while (idx < lines.size) {
            if (!include[idx]) {
                idx++
                continue
            }
            val start = idx
            while (idx < lines.size && include[idx]) {
                idx++
            }
            val slice = lines.subList(start, idx)
            val firstOld = slice.firstNotNullOfOrNull { it.oldLineNumber } ?: 1
            val firstNew = slice.firstNotNullOfOrNull { it.newLineNumber } ?: 1
            val countOld = slice.count { it.type == DiffLineType.CONTEXT || it.type == DiffLineType.REMOVED }
            val countNew = slice.count { it.type == DiffLineType.CONTEXT || it.type == DiffLineType.ADDED }
            result.add(
                DiffLine(
                    type = DiffLineType.HUNK_HEADER,
                    oldLineNumber = null,
                    newLineNumber = null,
                    content = "@@ -$firstOld,$countOld +$firstNew,$countNew @@"
                )
            )
            result.addAll(slice)
        }
        return result
    }

    fun splitLines(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        return text.replace("\r\n", "\n").replace("\r", "\n").split("\n")
    }
}
