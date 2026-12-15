package com.asnidev.sysreadout.monitor

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.asnidev.sysreadout.log.safeTextLine
import java.io.FileInputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

data class DnsEvent(val timeMs: Long, val host: String)

class DnsVpnService : VpnService() {
    private var tun: ParcelFileDescriptor? = null
    private var worker: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTunnel()
            stopSelf()
            return START_NOT_STICKY
        }
        startTunnel()
        return START_STICKY
    }

    private fun startTunnel() {
        if (tun != null) return
        val builder = Builder()
            .setSession("SysReadout DNS Monitor")
            .addAddress("10.215.173.1", 32)
            .addDnsServer("10.215.173.2")
            .addRoute("10.215.173.2", 32)
        tun = runCatching { builder.establish() }.getOrNull() ?: return
        running.set(true)
        worker = Thread {
            val fd = tun?.fileDescriptor ?: return@Thread
            val input = FileInputStream(fd)
            val buf = ByteArray(2048)
            while (running.get()) {
                val len = runCatching { input.read(buf) }.getOrDefault(-1)
                if (len <= 0) break
                extractDnsQname(buf, len)?.let { host ->
                    val clean = safeTextLine(host, 96)
                    if (clean.isNotEmpty()) {
                        events.add(DnsEvent(System.currentTimeMillis(), clean))
                        while (events.size > 60) events.removeAt(0)
                    }
                }
            }
        }.apply { isDaemon = true; start() }
    }

    private fun stopTunnel() {
        running.set(false)
        runCatching { tun?.close() }
        tun = null
        worker?.interrupt()
        worker = null
    }

    override fun onDestroy() {
        stopTunnel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.asnidev.sysreadout.STOP_DNS_VPN"
        val running = AtomicBoolean(false)
        private val events = CopyOnWriteArrayList<DnsEvent>()
        private var lastRead = 0L

        fun drainEvents(): List<DnsEvent> {
            val fresh = events.filter { it.timeMs > lastRead }
            fresh.maxOfOrNull { it.timeMs }?.let { lastRead = it }
            return fresh
        }

        fun extractDnsQname(pkt: ByteArray, len: Int): String? {
            if (len < 28) return null
            val version = (pkt[0].toInt() ushr 4) and 0xF
            if (version != 4) return null
            val ihl = (pkt[0].toInt() and 0xF) * 4
            val proto = pkt[9].toInt() and 0xFF
            if (proto != 17 || len < ihl + 8 + 12) return null
            val dstPort = ((pkt[ihl + 2].toInt() and 0xFF) shl 8) or (pkt[ihl + 3].toInt() and 0xFF)
            if (dstPort != 53) return null
            var idx = ihl + 8 + 12
            val parts = mutableListOf<String>()
            while (idx < len) {
                val labelLen = pkt[idx++].toInt() and 0xFF
                if (labelLen == 0) break
                if (labelLen > 63 || idx + labelLen > len) return null
                parts.add(String(pkt, idx, labelLen, Charsets.US_ASCII))
                idx += labelLen
            }
            return if (parts.isEmpty()) null else parts.joinToString(".")
        }
    }
}
