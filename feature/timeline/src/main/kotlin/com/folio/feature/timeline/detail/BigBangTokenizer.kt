package com.folio.feature.timeline.detail

/**
 * Smart tokenizer for "BigBang" (大爆炸分词选字) supporting:
 * - Atomic preservation of `@mentions`, `#topics#`, `https://...` URLs, English words, and numbers
 * - Clause/phrase segmentation for Chinese text
 * - Character-level splitting fallback for fine selection
 */
object BigBangTokenizer {
    private val atomicRegex = Regex(
        """https?://\S+|@[A-Za-z0-9_\-\u4E00-\u9FA5]+|#[^#\n]+#|[A-Za-z0-9_.\-]+|[\u4E00-\u9FA5]+""",
    )
    private val particleBreakSet = setOf('的', '了', '在', '是', '和', '与', '或', '被', '把', '将', '就', '都', '也', '而', '但', '却')

    fun tokenize(text: String): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()

        val result = mutableListOf<String>()
        atomicRegex.findAll(clean).forEach { match ->
            val token = match.value
            when {
                token.startsWith("http", ignoreCase = true) ||
                    token.startsWith("@") ||
                    token.startsWith("#") -> result += token
                token.all { it.code < 128 } -> result += token
                else -> result += segmentChineseRun(token)
            }
        }
        return result.filter { it.isNotBlank() }
    }

    fun splitToSingleChars(text: String): List<String> {
        return text
            .map { it.toString() }
            .filter { it.isNotBlank() }
    }

    private fun segmentChineseRun(run: String): List<String> {
        if (run.length <= 3) return listOf(run)
        val chunks = mutableListOf<String>()
        val buf = StringBuilder()
        for (ch in run) {
            if (ch in particleBreakSet && buf.isNotEmpty()) {
                chunks += buf.toString()
                buf.clear()
                chunks += ch.toString()
            } else {
                buf.append(ch)
                if (buf.length >= 3) {
                    chunks += buf.toString()
                    buf.clear()
                }
            }
        }
        if (buf.isNotEmpty()) {
            chunks += buf.toString()
        }
        return chunks
    }
}

enum class DiffOp {
    UNCHANGED,
    ADDED,
    REMOVED,
}

data class DiffSegment(
    val text: String,
    val op: DiffOp,
)

/**
 * Character-level LCS diff utility for comparing edited Weibo history versions.
 */
object EditHistoryDiff {
    fun computeSegments(oldText: String, newText: String): List<DiffSegment> {
        if (oldText == newText) {
            return if (newText.isEmpty()) emptyList() else listOf(DiffSegment(newText, DiffOp.UNCHANGED))
        }
        if (oldText.isEmpty()) return listOf(DiffSegment(newText, DiffOp.ADDED))
        if (newText.isEmpty()) return listOf(DiffSegment(oldText, DiffOp.REMOVED))

        val n = oldText.length
        val m = newText.length
        // Keep DP bounded for very long texts via common prefix/suffix trimming
        var prefix = 0
        while (prefix < n && prefix < m && oldText[prefix] == newText[prefix]) {
            prefix++
        }
        var suffix = 0
        while (suffix < (n - prefix) && suffix < (m - prefix) &&
            oldText[n - 1 - suffix] == newText[m - 1 - suffix]
        ) {
            suffix++
        }

        val midOld = oldText.substring(prefix, n - suffix)
        val midNew = newText.substring(prefix, m - suffix)

        val result = mutableListOf<DiffSegment>()
        if (prefix > 0) {
            result += DiffSegment(oldText.substring(0, prefix), DiffOp.UNCHANGED)
        }

        if (midOld.length * midNew.length <= 160_000) {
            result += computeLcsMid(midOld, midNew)
        } else {
            if (midOld.isNotEmpty()) result += DiffSegment(midOld, DiffOp.REMOVED)
            if (midNew.isNotEmpty()) result += DiffSegment(midNew, DiffOp.ADDED)
        }

        if (suffix > 0) {
            result += DiffSegment(oldText.substring(n - suffix), DiffOp.UNCHANGED)
        }
        return mergeAdjacent(result)
    }

    private fun computeLcsMid(a: String, b: String): List<DiffSegment> {
        val n = a.length
        val m = b.length
        if (n == 0) return if (m == 0) emptyList() else listOf(DiffSegment(b, DiffOp.ADDED))
        if (m == 0) return listOf(DiffSegment(a, DiffOp.REMOVED))

        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (a[i] == b[j]) {
                    1 + dp[i + 1][j + 1]
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val out = mutableListOf<DiffSegment>()
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> {
                    out += DiffSegment(a[i].toString(), DiffOp.UNCHANGED)
                    i++
                    j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    out += DiffSegment(a[i].toString(), DiffOp.REMOVED)
                    i++
                }
                else -> {
                    out += DiffSegment(b[j].toString(), DiffOp.ADDED)
                    j++
                }
            }
        }
        while (i < n) {
            out += DiffSegment(a[i++].toString(), DiffOp.REMOVED)
        }
        while (j < m) {
            out += DiffSegment(b[j++].toString(), DiffOp.ADDED)
        }
        return out
    }

    private fun mergeAdjacent(segments: List<DiffSegment>): List<DiffSegment> {
        if (segments.isEmpty()) return emptyList()
        val merged = mutableListOf<DiffSegment>()
        var current = segments.first()
        for (i in 1 until segments.size) {
            val next = segments[i]
            if (next.op == current.op) {
                current = current.copy(text = current.text + next.text)
            } else {
                merged += current
                current = next
            }
        }
        merged += current
        return merged
    }
}
