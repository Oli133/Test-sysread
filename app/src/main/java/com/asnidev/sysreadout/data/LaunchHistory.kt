package com.asnidev.sysreadout.data

import org.json.JSONObject
import kotlin.math.max
import kotlin.math.pow

data class UsageRecord(val score: Double, val lastMs: Long) {
    fun weightAt(nowMs: Long): Double {
        val elapsed = max(0L, nowMs - lastMs).toDouble()
        return score * 0.5.pow(elapsed / HALF_LIFE_MS)
    }

    companion object {
        private const val HALF_LIFE_MS = 7.0 * 24.0 * 60.0 * 60.0 * 1000.0
    }
}

object LaunchHistory {
    private const val MAX_ENTRIES = 300

    fun bump(
        map: Map<String, UsageRecord>,
        key: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Map<String, UsageRecord> {
        val prev = map[key]
        val score = (prev?.weightAt(nowMs) ?: 0.0) + 1.0
        val next = map.toMutableMap()
        next[key] = UsageRecord(score, nowMs)
        if (next.size > MAX_ENTRIES) {
            val sorted = next.entries.sortedBy { it.value.weightAt(nowMs) }
            val drop = next.size - MAX_ENTRIES
            for (i in 0 until drop) {
                next.remove(sorted[i].key)
            }
        }
        return next
    }

    fun toJson(map: Map<String, UsageRecord>): String = JSONObject().apply {
        map.forEach { (k, v) ->
            put(k, JSONObject().apply {
                put("score", v.score)
                put("last", v.lastMs)
            })
        }
    }.toString()

    fun fromJson(raw: String?): Map<String, UsageRecord> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val rec = obj.optJSONObject(k) ?: continue
                    val score = rec.optDouble("score", 0.0)
                    val last = rec.optLong("last", rec.optLong("lastMs", 0L))
                    if (score > 0.0 && last > 0L) put(k, UsageRecord(score, last))
                }
            }
        }.getOrDefault(emptyMap())
    }
}
