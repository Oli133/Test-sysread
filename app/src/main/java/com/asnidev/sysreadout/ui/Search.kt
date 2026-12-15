package com.asnidev.sysreadout.ui

import java.text.Normalizer
import kotlin.math.min

enum class SearchTier {
    EXACT, PREFIX, WORD_PREFIX, INITIALS, WORDS, NUMBER, SUBSTRING, SUBSEQUENCE, TYPO
}

fun SearchTier.isFuzzy(): Boolean = this >= SearchTier.SUBSEQUENCE

private val COMBINING_MARKS = Regex("\\p{Mn}+")
private val WORD_SPLIT = Regex("[^\\p{L}\\p{N}]+")
private val CAMEL_SPLIT = Regex("(?<=\\p{Ll})(?=\\p{Lu})|(?<=\\p{L})(?=\\p{N})|(?<=\\p{N})(?=\\p{L})")

fun normalizeSearch(s: String): String {
    val decomposed = Normalizer.normalize(s, Normalizer.Form.NFD)
    return COMBINING_MARKS.replace(decomposed, "").lowercase()
}

fun extractWords(label: String): List<String> =
    WORD_SPLIT.split(label)
        .flatMap { part -> CAMEL_SPLIT.split(part) }
        .map(::normalizeSearch)
        .filter { it.isNotEmpty() }

class Searchable(
    val name: String,
    phone: String? = null,
    aliases: List<String> = emptyList(),
) {
    val norm: String = normalizeSearch(name)
    val words: List<String> = extractWords(name)
    val initials: String = words.joinToString("") { it.first().toString() }
    val digits: String = phone?.filter(Char::isDigit).orEmpty()
    val normAliases: List<Pair<String, String>> = aliases.map { it to normalizeSearch(it) }
}

data class SearchResults<T>(val items: List<T>, val fuzzy: Boolean)

fun matchTier(target: Searchable, q: String): SearchTier? {
    if (q.isEmpty()) return SearchTier.EXACT
    if (target.norm == q) return SearchTier.EXACT
    if (target.norm.startsWith(q)) return SearchTier.PREFIX
    if (target.words.any { it.startsWith(q) }) return SearchTier.WORD_PREFIX
    if (q.length >= 2 && target.initials.startsWith(q)) return SearchTier.INITIALS

    if (q.contains(' ')) {
        val tokens = q.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isNotEmpty() && tokens.all { t -> target.words.any { w -> w.contains(t) } }) {
            return SearchTier.WORDS
        }
    }

    val qDigits = q.filter(Char::isDigit)
    if (qDigits.length >= 3 && qDigits.length == q.length && target.digits.contains(qDigits)) {
        return SearchTier.NUMBER
    }

    if (target.norm.contains(q) || target.normAliases.any { it.second.contains(q) }) {
        return SearchTier.SUBSTRING
    }

    if (isSubsequence(q, target.norm)) return SearchTier.SUBSEQUENCE

    if (q.length >= 3) {
        val maxDist = if (q.length <= 4) 1 else 2
        if (target.words.any { w -> kotlin.math.abs(w.length - q.length) <= maxDist && editDistance(w, q) <= maxDist } ||
            (kotlin.math.abs(target.norm.length - q.length) <= maxDist && editDistance(target.norm, q) <= maxDist)
        ) {
            return SearchTier.TYPO
        }
    }
    return null
}

fun matchedAlias(target: Searchable, q: String): String? {
    if (q.isEmpty() || target.norm.contains(q)) return null
    return target.normAliases.firstOrNull { it.second.contains(q) }?.first
}

fun searchCompletion(label: String, query: String): String? {
    val trimmed = query.trimStart()
    if (trimmed.isEmpty()) return null
    return if (normalizeSearch(label).startsWith(normalizeSearch(trimmed)) && label.length > trimmed.length) {
        label.substring(trimmed.length)
    } else null
}

fun <T> searchFind(
    items: List<T>,
    q: String,
    of: (T) -> Searchable,
    weightOf: ((T) -> Double)? = null,
): SearchResults<T> {
    if (q.isEmpty()) return SearchResults(items, false)
    data class Hit<T>(val item: T, val tier: SearchTier, val name: String, val w: Double)
    val hits = items.mapNotNull { item ->
        val s = of(item)
        val tier = matchTier(s, q) ?: return@mapNotNull null
        Hit(item, tier, s.norm, weightOf?.invoke(item) ?: 0.0)
    }
    val hasStrong = hits.any { !it.tier.isFuzzy() }
    val filtered = if (hasStrong) hits.filter { !it.tier.isFuzzy() } else hits
    val sorted = filtered.sortedWith { a, b ->
        if (a.tier != b.tier) a.tier.compareTo(b.tier)
        else if (a.w != b.w) b.w.compareTo(a.w)
        else a.name.compareTo(b.name)
    }
    return SearchResults(sorted.map { it.item }, !hasStrong && sorted.isNotEmpty())
}

private fun isSubsequence(q: String, target: String): Boolean {
    if (q.length > target.length) return false
    var qi = 0
    for (ch in target) {
        if (ch == q[qi]) {
            qi++
            if (qi == q.length) return true
        }
    }
    return false
}

private fun editDistance(a: String, b: String): Int {
    val m = a.length
    val n = b.length
    var prev = IntArray(n + 1) { it }
    var curr = IntArray(n + 1)
    for (i in 1..m) {
        curr[0] = i
        for (j in 1..n) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
        }
        val tmp = prev; prev = curr; curr = tmp
    }
    return prev[n]
}
