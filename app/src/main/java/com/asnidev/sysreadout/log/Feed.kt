package com.asnidev.sysreadout.log

data class FeedItem(val key: String, val text: String, val time: Long? = null)
data class StreamLine(val time: Long, val text: String, val seq: Long)

class FeedEngine {
    private val items = mutableListOf<FeedItem>()
    private val seen = mutableMapOf<String, String>()
    private var newestAtTop: Boolean? = null
    private var lastEvent = 0L

    fun rows(): List<FeedItem> = items.toList()

    fun clear(eventsUpTo: Long) {
        items.clear()
        seen.clear()
        newestAtTop = null
        lastEvent = eventsUpTo
    }

    fun update(
        live: Map<String, String>,
        events: List<StreamLine>,
        newestAtTop: Boolean,
        capacity: Int,
        showEvents: Boolean = true,
    ): List<FeedItem> {
        if (this.newestAtTop != newestAtTop) {
            clear(lastEvent)
            this.newestAtTop = newestAtTop
        }
        items.removeAll { it.time == null && !live.containsKey(it.key) }
        seen.keys.removeAll { !live.containsKey(it) }

        for ((k, v) in live) {
            val prev = seen[k]
            if (prev == null || prev != v) {
                seen[k] = v
                items.removeAll { it.key == k }
                if (newestAtTop) items.add(0, FeedItem(k, v))
                else items.add(FeedItem(k, v))
            }
        }

        if (showEvents) {
            val fresh = events.filter { it.seq > lastEvent }.sortedBy { it.seq }
            for (ev in fresh) {
                lastEvent = ev.seq
                val item = FeedItem("ev:${ev.seq}", ev.text, ev.time)
                if (newestAtTop) items.add(0, item) else items.add(item)
            }
        } else {
            events.maxOfOrNull { it.seq }?.let { if (it > lastEvent) lastEvent = it }
        }

        val cap = capacity.coerceAtLeast(1)
        while (items.size > cap) {
            if (newestAtTop) items.removeAt(items.lastIndex) else items.removeAt(0)
        }
        return items.toList()
    }
}
