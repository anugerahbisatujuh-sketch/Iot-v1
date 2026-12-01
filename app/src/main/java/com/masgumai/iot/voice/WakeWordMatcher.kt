package com.masgumai.iot.voice

data class WakeMatchResult(
    val matched: Boolean,
    val matchedAlias: String? = null,
    val matchedSegment: String? = null,
    val trailingCommand: String? = null,
    val distance: Int = Int.MAX_VALUE
)

/**
 * Pencocok kata pemicu ("Halo MasGum" & alias kustom) murni Kotlin.
 * Mendukung normalisasi huruf kecil, pemisahan perintah langsung setelah kata pemicu,
 * serta toleransi jarak edit kecil (Levenshtein) untuk varian pengenalan ucapan.
 */
object WakeWordMatcher {

    val DEFAULT_ALIASES: List<String> = listOf(
        "halo masgum",
        "hallo mas gum",
        "halo mas gam",
        "hello masgum",
        "halo mas gum"
    )

    fun normalize(input: String): String {
        return input
            .lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun matchAndExtract(
        transcript: String,
        aliases: List<String> = DEFAULT_ALIASES
    ): WakeMatchResult {
        val rawTrimmed = transcript.trim()
        if (rawTrimmed.isBlank()) return WakeMatchResult(matched = false)

        val effectiveAliases = aliases
            .map { normalize(it) }
            .filter { it.isNotBlank() }
            .ifEmpty { DEFAULT_ALIASES }

        // Tokenisasi tetap menyimpan indeks karakter akhir pada teks asli agar trailingCommand akurat
        val tokenMatches = Regex("""[A-Za-z0-9]+""").findAll(rawTrimmed).toList()
        if (tokenMatches.isEmpty()) return WakeMatchResult(matched = false)

        var bestMatch: WakeMatchResult? = null
        var bestStartIdx = Int.MAX_VALUE

        for (aliasNorm in effectiveAliases) {
            val aliasCompact = aliasNorm.replace(" ", "")
            if (aliasCompact.length < 4) continue
            val maxDist = maxAllowedDistance(aliasCompact.length)
            val aliasWordCount = aliasNorm.split(" ").size

            // Uji variasi panjang jendela kata (aliasWordCount - 1..aliasWordCount + 1)
            // agar "mas gum" (2 kata) dan "masgum" (1 kata) sama-sama cocok
            val windowSizes = listOf(aliasWordCount, aliasWordCount - 1, aliasWordCount + 1)
                .filter { it >= 1 && it <= tokenMatches.size }
                .distinct()

            for (startIdx in tokenMatches.indices) {
                if (startIdx > bestStartIdx) break
                for (wSize in windowSizes) {
                    val endIdx = startIdx + wSize - 1
                    if (endIdx >= tokenMatches.size) continue

                    val windowTokens = tokenMatches.subList(startIdx, endIdx + 1)
                    val windowCompact = windowTokens.joinToString("") { it.value.lowercase() }

                    // Hindari false-positive saat panjang jendela jauh berbeda dari panjang alias
                    val lenDiff = kotlin.math.abs(windowCompact.length - aliasCompact.length)
                    if (lenDiff > maxDist + 1) continue

                    val dist = levenshtein(windowCompact, aliasCompact)
                    if (dist <= maxDist) {
                        val endCharOffset = windowTokens.last().range.last + 1
                        val rawTrailing = if (endCharOffset < rawTrimmed.length) {
                            rawTrimmed.substring(endCharOffset)
                                .trimStart(',', '.', ';', ':', '!', '?', '-', ' ')
                                .trim()
                        } else {
                            ""
                        }

                        val candidate = WakeMatchResult(
                            matched = true,
                            matchedAlias = aliasNorm,
                            matchedSegment = windowTokens.joinToString(" ") { it.value },
                            trailingCommand = rawTrailing.takeIf { it.isNotBlank() },
                            distance = dist
                        )

                        val isBetter = bestMatch == null ||
                            startIdx < bestStartIdx ||
                            (startIdx == bestStartIdx && dist < bestMatch.distance)
                        if (isBetter) {
                            bestMatch = candidate
                            bestStartIdx = startIdx
                        }
                    }
                }
            }
        }

        return bestMatch ?: WakeMatchResult(matched = false)
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)

        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    private fun maxAllowedDistance(compactLength: Int): Int = when {
        compactLength <= 6 -> 1
        compactLength <= 13 -> 2
        else -> 3
    }
}
