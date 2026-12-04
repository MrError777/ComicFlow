package com.example.comicflow.archive

import java.util.Locale

data class ParsedChapterInfo(
    val displayTitle: String,
    val volumeNumber: Double?,
    val chapterNumber: Double?,
    val isSpecial: Boolean,
    val specialOrder: Int // -1 prologue, 0 regular, +1 epilogue/extra
)

object NaturalSort {

    private val volumeRegex = Regex("""(?i)\b(?:vol(?:ume)?|v)\.?\s*(\d+(?:\.\d+)?)\b""")
    private val chapterRegex = Regex("""(?i)\b(?:ch(?:apter)?|c|ep(?:isode)?)\.?\s*(\d+(?:\.\d+)?)\b""")
    private val anyNumberRegex = Regex("""(\d+(?:\.\d+)?)""")

    val comparator: Comparator<String> = Comparator { a, b ->
        compareNatural(a, b)
    }

    fun compareNatural(a: String, b: String): Int {
        var ia = 0
        var ib = 0
        while (ia < a.length && ib < b.length) {
            val ca = a[ia]
            val cb = b[ib]
            if (ca.isDigit() && cb.isDigit()) {
                val startA = ia
                while (ia < a.length && a[ia].isDigit()) ia++
                val startB = ib
                while (ib < b.length && b[ib].isDigit()) ib++

                val numA = a.substring(startA, ia).trimStart('0').ifEmpty { "0" }
                val numB = b.substring(startB, ib).trimStart('0').ifEmpty { "0" }
                if (numA.length != numB.length) {
                    return numA.length.compareTo(numB.length)
                }
                val cmp = numA.compareTo(numB)
                if (cmp != 0) return cmp
                // Tie-break on leading zero count so "01" vs "001" is deterministic
                val lenCmp = (ia - startA).compareTo(ib - startB)
                if (lenCmp != 0) return lenCmp
            } else {
                val la = ca.lowercaseChar()
                val lb = cb.lowercaseChar()
                if (la != lb) return la.compareTo(lb)
                ia++
                ib++
            }
        }
        return (a.length - ia).compareTo(b.length - ib)
    }

    fun parseChapterName(rawName: String): ParsedChapterInfo {
        val tail = rawName.substringAfterLast('/')
        val dotIdx = tail.lastIndexOf('.')
        val withoutExt = if (dotIdx > 0) {
            val ext = tail.substring(dotIdx + 1).lowercase(Locale.ROOT)
            if (ext.all { it.isDigit() }) tail else tail.substring(0, dotIdx)
        } else tail
        val clean = withoutExt
            .replace('_', ' ')
            .trim()
        val lower = clean.lowercase(Locale.ROOT)

        val volMatch = volumeRegex.find(clean)
        val chMatch = chapterRegex.find(clean)
        val volumeNum = volMatch?.groupValues?.get(1)?.toDoubleOrNull()
        var chapterNum = chMatch?.groupValues?.get(1)?.toDoubleOrNull()

        val isPrologue = lower.contains("prologue") || lower.contains("oneshot") || lower.contains("one-shot")
        val isEpilogue = lower.contains("epilogue") || lower.contains("afterword")
        val isSpecial = isPrologue || isEpilogue ||
            lower.contains("special") || lower.contains("omake") ||
            lower.contains("extra") || lower.contains("side story")

        if (chapterNum == null && !isPrologue && !isEpilogue) {
            // Find numeric token not inside volume match
            val remaining = if (volMatch != null) {
                clean.removeRange(volMatch.range)
            } else clean
            chapterNum = anyNumberRegex.findAll(remaining)
                .lastOrNull()
                ?.groupValues?.get(1)?.toDoubleOrNull()
        }

        val specialOrder = when {
            isPrologue -> -1
            isEpilogue -> 2
            isSpecial && chapterNum == null -> 1
            else -> 0
        }

        return ParsedChapterInfo(
            displayTitle = clean.ifBlank { rawName },
            volumeNumber = volumeNum,
            chapterNumber = chapterNum,
            isSpecial = isSpecial,
            specialOrder = specialOrder
        )
    }

    fun compareChapters(a: ParsedChapterInfo, b: ParsedChapterInfo): Int {
        // Order by volume first if both have volumes
        val va = a.volumeNumber ?: 0.0
        val vb = b.volumeNumber ?: 0.0
        if (a.volumeNumber != null && b.volumeNumber != null && va != vb) {
            return va.compareTo(vb)
        }
        // Prologue before numbered chapters, epilogue after
        if (a.specialOrder != b.specialOrder && (a.chapterNumber == null || b.chapterNumber == null)) {
            return a.specialOrder.compareTo(b.specialOrder)
        }
        val ca = a.chapterNumber
        val cb = b.chapterNumber
        if (ca != null && cb != null && ca != cb) {
            return ca.compareTo(cb)
        }
        return compareNatural(a.displayTitle, b.displayTitle)
    }
}
