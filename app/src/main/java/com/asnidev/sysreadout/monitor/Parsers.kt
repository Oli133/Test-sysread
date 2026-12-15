package com.asnidev.sysreadout.monitor

import com.asnidev.sysreadout.data.ProcSort

data class ProcEntry(
    val pid: Int,
    val name: String,
    val cpuPct: Float,
    val rssKb: Long,
    val isApp: Boolean,
)

data class ConnEntry(
    val proto: String,
    val state: String,
    val remoteIp: String,
    val remotePort: Int,
    val uid: Int,
)

data class WakelockEntry(val tag: String, val pkg: String, val duration: String)

object Parsers {
    fun parsePs(output: String, appsOnly: Boolean, sort: ProcSort, limit: Int): List<ProcEntry> {
        val list = output.lineSequence()
            .drop(1)
            .mapNotNull { line ->
                val cols = line.trim().split(Regex("\\s+"), limit = 5)
                if (cols.size < 5) return@mapNotNull null
                val pid = cols[0].toIntOrNull() ?: return@mapNotNull null
                val user = cols[1]
                val cpu = cols[2].toFloatOrNull() ?: 0f
                val rss = cols[3].toLongOrNull() ?: 0L
                val name = cols[4]
                val isApp = user.startsWith("u") && name.contains('.')
                if (appsOnly && !isApp) return@mapNotNull null
                ProcEntry(pid, name, cpu, rss, isApp)
            }
            .toList()

        val sorted = when (sort) {
            ProcSort.CPU -> list.sortedByDescending { it.cpuPct }
            ProcSort.MEM -> list.sortedByDescending { it.rssKb }
        }
        return sorted.take(limit)
    }

    fun parseProcNet(raw: String, proto: String): List<ConnEntry> {
        val out = mutableListOf<ConnEntry>()
        raw.lineSequence().drop(1).forEach { line ->
            val cols = line.trim().split(Regex("\\s+"))
            if (cols.size < 8) return@forEach
            val rem = cols[2]
            val stateHex = cols[3].toIntOrNull(16) ?: 0
            val uid = cols[7].toIntOrNull() ?: 0
            val parts = rem.split(':')
            if (parts.size != 2) return@forEach
            val port = parts[1].toIntOrNull(16) ?: 0
            val ip = decodeHexIpv4(parts[0]) ?: return@forEach
            if (ip == "0.0.0.0" || ip == "127.0.0.1") return@forEach
            val state = when (stateHex) {
                1 -> "ESTAB"
                2 -> "SYN_SENT"
                6 -> "TIME_WAIT"
                8 -> "CLOSE_WAIT"
                10 -> "LISTEN"
                else -> "OPEN"
            }
            out.add(ConnEntry(proto, state, ip, port, uid))
        }
        return out
    }

    fun decodeHexIpv4(hex: String): String? {
        if (hex.length != 8) return null
        val bytes = (0..3).map { i ->
            hex.substring(i * 2, i * 2 + 2).toIntOrNull(16) ?: return null
        }
        return "${bytes[3]}.${bytes[2]}.${bytes[1]}.${bytes[0]}"
    }

    fun parseWakelocks(raw: String, limit: Int): List<WakelockEntry> {
        val out = mutableListOf<WakelockEntry>()
        val re = Regex("PARTIAL_WAKE_LOCK\\s+'([^']+)'\\s+\\w+\\s+.*?uid=(\\d+)|Wake lock\\s+([^:\\s]+)\\s*:\\s*([^\\n]+)")
        raw.lineSequence().forEach { line ->
            if (out.size >= limit) return@forEach
            if (line.contains("WAKE_LOCK") || line.contains("PARTIAL_WAKE_LOCK")) {
                val m = re.find(line)
                if (m != null) {
                    val tag = m.groupValues[1].ifBlank { m.groupValues[3] }.ifBlank { "wakelock" }
                    val pkg = m.groupValues[2].ifBlank { m.groupValues[4] }.take(24)
                    out.add(WakelockEntry(tag.take(24), pkg, "active"))
                }
            }
        }
        return out
    }
}
