package com.homm3.livewallpaper.core.assets

/**
 * [com.homm3.livewallpaper.core.AssetPaths.MAP_CATALOG_FILE]: a header line, then one tab-separated line per map:
 * name, disabled, length, lastModified, validity, defsScannedWithHota; [NONE] for an unknown value.
 */
internal object MapCatalogFormat {
    private const val HEADER = "#maps v1"
    private const val COMMENT_PREFIX = "#"
    private const val FIELD_SEPARATOR = "\t"
    private const val LINE_SEPARATOR = "\n"
    private const val NONE = "-"
    private const val FIELD_COUNT = 6

    fun serialize(records: Collection<MapRecord>): String {
        val lines = records.sortedBy { it.fileName }.map(::serializeRecord)
        return (listOf(HEADER) + lines).joinToString(LINE_SEPARATOR, postfix = LINE_SEPARATOR)
    }

    /** Lines that aren't records are skipped. */
    fun parse(text: String): Map<String, MapRecord> = text.lines()
        .filter { it.isNotBlank() && !it.startsWith(COMMENT_PREFIX) }
        .mapNotNull(::parseRecord)
        .associateBy { it.fileName }

    private fun serializeRecord(record: MapRecord): String = listOf(
        record.fileName,
        record.isDisabled,
        record.stamp?.length ?: NONE,
        record.stamp?.lastModified ?: NONE,
        record.validity ?: NONE,
        record.defsScannedWithHota ?: NONE,
    ).joinToString(FIELD_SEPARATOR)

    private fun parseRecord(line: String): MapRecord? {
        val fields = line.split(FIELD_SEPARATOR)
        if (fields.size != FIELD_COUNT) return null
        val (fileName, isDisabled, length, lastModified, validity) = fields
        val defsScannedWithHota = fields[FIELD_COUNT - 1]
        return MapRecord(
            fileName = fileName,
            isDisabled = isDisabled.toBooleanStrictOrNull() ?: return null,
            stamp = parseStamp(length, lastModified),
            validity = MapValidity.entries.find { it.name == validity },
            defsScannedWithHota = defsScannedWithHota.toBooleanStrictOrNull(),
        )
    }

    private fun parseStamp(length: String, lastModified: String): MapStamp? {
        val parsedLength = length.toLongOrNull() ?: return null
        val parsedLastModified = lastModified.toLongOrNull() ?: return null
        return MapStamp(parsedLength, parsedLastModified)
    }
}
