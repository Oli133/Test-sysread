package com.asnidev.sysreadout.log

enum class ProbeGroup(val title: String) {
    SYSTEM("system"),
    COMPUTE("cpu & memory"),
    POWER("power"),
    NETWORK("network"),
    STORAGE("storage"),
    DEVICE("device"),
    POSITION("position"),
    ACTIVITY("activity"),
}

enum class AccessKind(val tag: String) {
    NONE(""),
    USAGE("usage access"),
    SHIZUKU("shizuku"),
    NOTIFICATIONS("notification access"),
    LOCATION("location"),
    PHONE("phone"),
    BLUETOOTH("bluetooth"),
    ACTIVITY("activity"),
}

data class ProbeInfo(
    val id: String,
    val group: ProbeGroup,
    val summary: String,
    val defaultOn: Boolean = false,
    val needs: AccessKind = AccessKind.NONE,
)

object ProbeCatalog {
    val ALL: List<ProbeInfo> = listOf(
        ProbeInfo("time", ProbeGroup.SYSTEM, "time with seconds, UTC offset, unix epoch"),
        ProbeInfo("up", ProbeGroup.SYSTEM, "uptime and how much of it was awake", defaultOn = true),
        ProbeInfo("boot", ProbeGroup.SYSTEM, "boot count and when this boot started"),
        ProbeInfo("os", ProbeGroup.SYSTEM, "Android version, API level, security patch", defaultOn = true),
        ProbeInfo("kern", ProbeGroup.SYSTEM, "kernel release", defaultOn = true),
        ProbeInfo("props", ProbeGroup.SYSTEM, "A/B slot, verified boot, bootloader lock, treble, build type"),
        ProbeInfo("dev", ProbeGroup.SYSTEM, "manufacturer, model, codename"),
        ProbeInfo("self", ProbeGroup.SYSTEM, "SysReadout's own process: memory, threads, frame rate"),
        ProbeInfo("cpu", ProbeGroup.COMPUTE, "online cores, current clock range, governor", defaultOn = true),
        ProbeInfo("cores", ProbeGroup.COMPUTE, "clock of every CPU core; with shizuku, its load in percent"),
        ProbeInfo("load", ProbeGroup.COMPUTE, "load average and process count", needs = AccessKind.SHIZUKU),
        ProbeInfo("soc", ProbeGroup.COMPUTE, "chipset and CPU architecture", defaultOn = true),
        ProbeInfo("gpu", ProbeGroup.COMPUTE, "GPU, OpenGL / Vulkan renderer"),
        ProbeInfo("mem", ProbeGroup.COMPUTE, "available / total RAM, low-memory flag", defaultOn = true),
        ProbeInfo("vm", ProbeGroup.COMPUTE, "memory detail: cached, active, dirty, slab"),
        ProbeInfo("swap", ProbeGroup.COMPUTE, "swap (usually zram) in use", defaultOn = true),
        ProbeInfo("therm", ProbeGroup.COMPUTE, "thermal status and throttling headroom", defaultOn = true),
        ProbeInfo("temps", ProbeGroup.COMPUTE, "every hardware temperature sensor: cpu, gpu, skin…", needs = AccessKind.SHIZUKU),
        ProbeInfo("bat", ProbeGroup.POWER, "level, charge state, temperature, health", defaultOn = true),
        ProbeInfo("pwr", ProbeGroup.POWER, "voltage, current, watts, power source", defaultOn = true),
        ProbeInfo("chg", ProbeGroup.POWER, "charge counter, estimated capacity, cycles, time to full"),
        ProbeInfo("mode", ProbeGroup.POWER, "battery saver, doze, do-not-disturb, ringer"),
        ProbeInfo("net", ProbeGroup.NETWORK, "connection type and live throughput", defaultOn = true),
        ProbeInfo("wifi", ProbeGroup.NETWORK, "Wi-Fi signal, link speed, band", defaultOn = true),
        ProbeInfo("cell", ProbeGroup.NETWORK, "mobile operator, network type, signal"),
        ProbeInfo("ip", ProbeGroup.NETWORK, "IP address and gateway, plus the VPN address while one is on", defaultOn = true),
        ProbeInfo("radio", ProbeGroup.NETWORK, "airplane mode, bluetooth, NFC, location on/off"),
        ProbeInfo("rf", ProbeGroup.NETWORK, "mobile signal quality: RSRP, RSRQ, SINR (LTE/5G) or RSSI"),
        ProbeInfo("link", ProbeGroup.NETWORK, "network type incl. 5G NSA/SA and LTE-CA, carrier bandwidths", needs = AccessKind.PHONE),
        ProbeInfo("tower", ProbeGroup.NETWORK, "serving cell: technology, band, channel, PCI, area code", needs = AccessKind.LOCATION),
        ProbeInfo("ssid", ProbeGroup.NETWORK, "Wi-Fi name, BSSID, channel, Wi-Fi standard", needs = AccessKind.LOCATION),
        ProbeInfo("aps", ProbeGroup.NETWORK, "Wi-Fi networks nearby and the strongest", needs = AccessKind.LOCATION),
        ProbeInfo("data", ProbeGroup.NETWORK, "traffic since boot, total and mobile"),
        ProbeInfo("fs", ProbeGroup.STORAGE, "internal storage free / total", defaultOn = true),
        ProbeInfo("sd", ProbeGroup.STORAGE, "removable storage free / total"),
        ProbeInfo("disp", ProbeGroup.DEVICE, "resolution, refresh rate, density, brightness"),
        ProbeInfo("audio", ProbeGroup.DEVICE, "media and ring volume, audio output"),
        ProbeInfo("media", ProbeGroup.DEVICE, "what's playing and in which app", needs = AccessKind.NOTIFICATIONS),
        ProbeInfo("alarm", ProbeGroup.DEVICE, "next alarm"),
        ProbeInfo("env", ProbeGroup.DEVICE, "light, pressure, altitude, temperature, humidity sensors"),
        ProbeInfo("compass", ProbeGroup.DEVICE, "heading, pitch and roll"),
        ProbeInfo("moon", ProbeGroup.DEVICE, "moon phase and days to the next full moon"),
        ProbeInfo("bt", ProbeGroup.DEVICE, "connected Bluetooth devices and their battery", needs = AccessKind.BLUETOOTH),
        ProbeInfo("debug", ProbeGroup.DEVICE, "adb, wireless debugging, developer options, USB"),
        ProbeInfo("apps", ProbeGroup.DEVICE, "launchable, hidden and work-profile app counts"),
        ProbeInfo("gps", ProbeGroup.POSITION, "GPS fix: coordinates, altitude, accuracy, speed", needs = AccessKind.LOCATION),
        ProbeInfo("gnss", ProbeGroup.POSITION, "satellites used / in view per system: GPS, GLONASS, Galileo, BeiDou…", needs = AccessKind.LOCATION),
        ProbeInfo("sun", ProbeGroup.POSITION, "sunrise, sunset and day length where you are", needs = AccessKind.LOCATION),
        ProbeInfo("today", ProbeGroup.ACTIVITY, "screen-on time and unlocks today", needs = AccessKind.USAGE),
        ProbeInfo("month", ProbeGroup.ACTIVITY, "data used this month, Wi-Fi and mobile", needs = AccessKind.USAGE),
        ProbeInfo("steps", ProbeGroup.ACTIVITY, "steps today and since boot", needs = AccessKind.ACTIVITY),
        ProbeInfo("ntf", ProbeGroup.ACTIVITY, "notifications showing now and received today", needs = AccessKind.NOTIFICATIONS),
    )

    val BY_ID: Map<String, ProbeInfo> = ALL.associateBy { it.id }
    val DEFAULT_IDS: List<String> = ALL.filter { it.defaultOn }.map { it.id }
}
