package com.subbu.pocketwave.data

import java.util.Locale

/** Broadcast bands. Frequencies are stored everywhere as whole kHz (98.3 MHz = 98300). */
enum class Band(val label: String, val unit: String) {
    FM("FM", "MHz"),
    MW("MW", "kHz"),
    SW("SW", "MHz"),
    LW("LW", "kHz"),
    WEB("Web", "");

    val chipLabel: String get() = if (this == MW) "MW (AM)" else label
}

/** ITU region 2 (the Americas) uses different FM and MW channel steps. */
enum class RegionPlan { ITU_1_3, AMERICAS }

data class BandPlan(val band: Band, val minKhz: Int, val maxKhz: Int, val stepKhz: Int) {
    val steps: Int get() = ((maxKhz - minKhz) / stepKhz).coerceAtLeast(0)
    fun khzAt(step: Int): Int = minKhz + step.coerceIn(0, steps) * stepKhz
    fun stepOf(khz: Int): Float = (khz - minKhz).toFloat() / stepKhz
    fun clamp(khz: Int): Int = khz.coerceIn(minKhz, maxKhz)
}

data class MeterBand(val label: String, val fromKhz: Int, val toKhz: Int)

object BandPlans {
    fun plan(band: Band, region: RegionPlan, webCount: Int = 1): BandPlan = when (band) {
        Band.FM -> if (region == RegionPlan.AMERICAS) BandPlan(band, 87700, 107900, 200) else BandPlan(band, 87500, 108000, 100)
        Band.MW -> if (region == RegionPlan.AMERICAS) BandPlan(band, 530, 1700, 10) else BandPlan(band, 531, 1602, 9)
        Band.SW -> BandPlan(band, 2300, 26100, 5)
        Band.LW -> BandPlan(band, 153, 279, 9)
        Band.WEB -> BandPlan(band, 0, (webCount - 1).coerceAtLeast(0), 1)
    }

    /** Default frequency when a band is opened for the first time. */
    fun defaultKhz(band: Band): Int = when (band) {
        Band.FM -> 98300
        Band.MW -> 738
        Band.SW -> 9410
        Band.LW -> 198
        Band.WEB -> 0
    }

    val swMeterBands = listOf(
        MeterBand("120 m", 2300, 2495), MeterBand("90 m", 3200, 3400), MeterBand("75 m", 3900, 4000),
        MeterBand("60 m", 4750, 5060), MeterBand("49 m", 5900, 6200), MeterBand("41 m", 7200, 7450),
        MeterBand("31 m", 9400, 9900), MeterBand("25 m", 11600, 12100), MeterBand("22 m", 13570, 13870),
        MeterBand("19 m", 15100, 15800), MeterBand("16 m", 17480, 17900), MeterBand("15 m", 18900, 19020),
        MeterBand("13 m", 21450, 21850), MeterBand("11 m", 25670, 26100),
    )

    /** Countries in ITU region 2. */
    private val americas = setOf(
        "US", "CA", "MX", "BR", "AR", "CL", "CO", "PE", "VE", "EC", "BO", "PY", "UY", "GY", "SR",
        "CU", "DO", "HT", "JM", "PR", "TT", "BS", "BB", "BZ", "CR", "SV", "GT", "HN", "NI", "PA",
        "AG", "DM", "GD", "KN", "LC", "VC", "AW", "CW", "GF", "GP", "MQ", "VI", "KY", "BM", "GL",
    )

    fun regionFor(countryCode: String): RegionPlan =
        if (countryCode.uppercase(Locale.US) in americas) RegionPlan.AMERICAS else RegionPlan.ITU_1_3
}

object FreqFormat {
    fun number(band: Band, khz: Int): String = when (band) {
        Band.FM -> if (khz % 100 == 0) String.format(Locale.US, "%.1f", khz / 1000.0)
        else String.format(Locale.US, "%.2f", khz / 1000.0)
        Band.SW -> String.format(Locale.US, "%.3f", khz / 1000.0)
        Band.MW, Band.LW -> khz.toString()
        Band.WEB -> "#" + (khz + 1).toString().padStart(2, '0')
    }

    fun full(band: Band, khz: Int): String =
        if (band == Band.WEB) "Web" else "${number(band, khz)} ${band.unit}"

    /** Short label used on preset tiles and in notifications, e.g. "98.3 FM", "738 MW", "9.410 SW". */
    fun short(band: Band, khz: Int): String = when (band) {
        Band.WEB -> "Web"
        else -> "${number(band, khz)} ${band.label}"
    }

    /** Label printed under a major tick on the dial. */
    fun tick(band: Band, khz: Int): String = when (band) {
        Band.FM -> (khz / 1000).toString()
        Band.SW -> String.format(Locale.US, "%.1f", khz / 1000.0)
        Band.WEB -> (khz + 1).toString()
        else -> khz.toString()
    }
}
