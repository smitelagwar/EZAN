package com.example.data

import java.text.Collator
import java.util.Locale
import kotlin.math.min

/**
 * Keyboard-agnostic Turkish search normalizer & fuzzy matcher.
 * Handles English QWERTY input (c/g/i/o/s/u), dotted/dotless I/İ/ı/i, circumflexes (â/î/û),
 * multi-word unordered queries ("yeniyapan akdagmadeni", "yozgat yeniyapan"),
 * collapsed spacing ("yeni yapan" <-> "yeniyapan", "akdag madeni" <-> "akdagmadeni"),
 * and small spelling typos.
 */
object TurkishSearchMatcher {

    val turkishCollator: Collator = Collator.getInstance(Locale("tr", "TR")).apply {
        strength = Collator.PRIMARY
    }

    fun normalize(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        var lastWasSpace = true
        for (ch in input) {
            val mapped = when (ch) {
                'İ', 'I', 'ı', 'î', 'Î', 'í', 'Í', 'ì', 'Ì' -> 'i'
                'Ğ', 'ğ' -> 'g'
                'Ü', 'ü', 'û', 'Û', 'ú', 'Ú' -> 'u'
                'Ş', 'ş' -> 's'
                'Ö', 'ö', 'ô', 'Ô', 'ó', 'Ó' -> 'o'
                'Ç', 'ç' -> 'c'
                'Â', 'â', 'á', 'Á', 'à', 'À' -> 'a'
                'é', 'É', 'ê', 'Ê' -> 'e'
                else -> ch.lowercaseChar()
            }
            if (mapped.isLetterOrDigit()) {
                sb.append(mapped)
                lastWasSpace = false
            } else if (!lastWasSpace) {
                sb.append(' ')
                lastWasSpace = true
            }
        }
        return sb.toString().trim()
    }

    fun compact(input: String): String = normalize(input).replace(" ", "")

    fun tokens(input: String): List<String> =
        normalize(input).split(' ').filter { it.isNotBlank() }

    /**
     * Returns a relevance score (higher = better match, 0 = no match).
     * Supports English-keyboard typing, multi-word queries, space-collapsed names, and typo tolerance.
     */
    fun matchScore(
        query: String,
        primaryName: String,
        secondaryContext: String = ""
    ): Int {
        val normQuery = normalize(query)
        if (normQuery.isEmpty()) return 0

        val normPrimary = normalize(primaryName)
        val normContext = normalize(secondaryContext)
        val combined = if (normContext.isBlank()) normPrimary else "$normPrimary $normContext"

        val compactQuery = normQuery.replace(" ", "")
        val compactPrimary = normPrimary.replace(" ", "")
        val compactCombined = combined.replace(" ", "")

        // 1) Exact match on primary name (e.g. "akdagmadeni" == "Akdağmadeni", "yeniyapan" == "Yeniyapan")
        if (normPrimary == normQuery || compactPrimary == compactQuery) return 1000

        // 2) Prefix match on primary name (e.g. "akdag" -> "Akdağmadeni", "yeniyap" -> "Yeniyapan")
        if (normPrimary.startsWith(normQuery) || compactPrimary.startsWith(compactQuery)) return 820

        // 3) Word-boundary prefix inside primary name (e.g. "madeni" or "yapan")
        if (normPrimary.contains(" $normQuery") || normPrimary.contains(normQuery) || compactPrimary.contains(compactQuery)) {
            return 660
        }

        // 4) Multi-token match across primary + context (e.g. "yeniyapan akdagmadeni" or "yozgat yeniyapan")
        val queryTokens = normQuery.split(' ').filter { it.isNotBlank() }
        val combinedTokens = combined.split(' ').filter { it.isNotBlank() }
        if (queryTokens.size > 1) {
            var matchedTokens = 0
            var primaryHits = 0
            for (qt in queryTokens) {
                val hitPrimary = normPrimary.contains(qt) || compactPrimary.contains(qt) ||
                    isFuzzyTokenMatch(qt, normPrimary.split(' '))
                val hitCombined = hitPrimary || combined.contains(qt) || compactCombined.contains(qt) ||
                    isFuzzyTokenMatch(qt, combinedTokens)
                if (hitCombined) matchedTokens++
                if (hitPrimary) primaryHits++
            }
            if (matchedTokens == queryTokens.size) {
                return if (primaryHits > 0) 760 else 580
            }
        }

        // 5) Compact substring across combined (e.g. "yeniyapanakdagmadeni")
        if (compactCombined.contains(compactQuery)) return 520

        // 6) Typo-tolerant fuzzy match on single-token queries >= 4 chars (e.g. "akdamadeni", "istabul", "yeniyapn")
        if (compactQuery.length >= 4) {
            val maxDist = if (compactQuery.length >= 7) 2 else 1
            val distPrimary = levenshtein(compactQuery, compactPrimary)
            if (distPrimary <= maxDist) {
                return 480 - (distPrimary * 80)
            }
            // Check prefix fuzzy match for longer primary names (e.g. "akdamad" vs "akdagmadeni")
            if (compactPrimary.length > compactQuery.length) {
                val prefixSlice = compactPrimary.substring(0, compactQuery.length)
                val prefixDist = levenshtein(compactQuery, prefixSlice)
                if (prefixDist <= 1) {
                    return 420
                }
            }
            for (word in normPrimary.split(' ')) {
                if (word.length >= 4 && levenshtein(compactQuery, word) <= maxDist) {
                    return 400
                }
            }
        }

        return 0
    }

    private fun isFuzzyTokenMatch(queryToken: String, candidateTokens: List<String>): Boolean {
        if (queryToken.length < 4) return false
        val maxDist = if (queryToken.length >= 7) 2 else 1
        return candidateTokens.any { cand ->
            cand.startsWith(queryToken) ||
                (cand.length >= 4 && levenshtein(queryToken, cand) <= maxDist)
        }
    }

    /**
     * Rewrites ASCII/English-keyboard Turkish province & district tokens back into proper Turkish
     * spelling (e.g. "yeniyapan akdagmadeni" -> "yeniyapan Akdağmadeni", "sile" -> "Şile")
     * so remote APIs with strict Turkish indexing return full results.
     */
    fun enrichQueryWithTurkishDiacritics(rawQuery: String): String {
        val rawTokens = rawQuery.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (rawTokens.isEmpty()) return rawQuery.trim()

        val replaced = rawTokens.map { token ->
            val norm = normalize(token)
            if (norm.length < 3) {
                token
            } else {
                knownTurkishNamesByNormalized[norm] ?: token
            }
        }
        return replaced.joinToString(" ")
    }

    private val knownTurkishNamesByNormalized: Map<String, String> by lazy {
        val map = HashMap<String, String>(1200)
        for (prov in TurkeyCitiesData.provinces81) {
            map[normalize(prov.province)] = prov.province
            map[compact(prov.province)] = prov.province
        }
        for ((_, districts) in TurkeyDistrictsCatalog.districtsByPlate) {
            for (dist in districts) {
                if (!dist.equals("Merkez", ignoreCase = true)) {
                    map.putIfAbsent(normalize(dist), dist)
                    map.putIfAbsent(compact(dist), dist)
                }
            }
        }
        map
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..n) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}
