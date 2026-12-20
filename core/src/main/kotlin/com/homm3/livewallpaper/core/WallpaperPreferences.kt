package com.homm3.livewallpaper.core

enum class MapUpdateInterval(val value: Int) {
    EVERY_SWITCH(0),
    MINUTES_10(1),
    MINUTES_30(2),
    HOURS_2(3),
    HOURS_24(4);

    companion object {
        fun fromInt(value: Int?): MapUpdateInterval {
            return entries
                .runCatching { first { it.value == value } }
                .getOrDefault(WallpaperPreferences.defaultMapUpdateInterval)
        }
    }
}

enum class Scale(val value: Int) {
    X1(1),
    X2(2),
    X3(3),
    X4(4),
    X5(5);

    companion object {
        fun fromInt(value: Int?): Scale {
            return entries
                .runCatching { first { it.value == value } }
                .getOrDefault(WallpaperPreferences.defaultScale)
        }
    }
}

data class WallpaperPreferences(
    val scale: Scale = defaultScale,
    val mapUpdateInterval: MapUpdateInterval = defaultMapUpdateInterval,
    val useScroll: Boolean = defaultUseScroll,
    val brightness: Float = defaultBrightness,
    val preloadedMapCount: Int = defaultPreloadedMapCount,
) {
    companion object Defaults {
        val defaultScale = Scale.X4
        val defaultMapUpdateInterval = MapUpdateInterval.EVERY_SWITCH
        const val defaultPreloadedMapCount = 1
        val preloadedMapCounts = 1..10
        const val defaultUseScroll = true
        const val defaultBrightness = 0.6f
    }
}
