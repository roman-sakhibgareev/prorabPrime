package ru.prorabprime.data.settings

import kotlinx.serialization.json.Json
import ru.prorabprime.domain.model.CoverCrop

private const val CROP_COMPONENT_COUNT = 3

internal fun readCoverCrops(stored: String?): Map<String, CoverCrop> {
    val values = stored?.let { runCatching { Json.decodeFromString<Map<String, List<Float>>>(it) }.getOrNull() }
    return values.orEmpty().mapNotNull { (path, parts) ->
        if (parts.size != CROP_COMPONENT_COUNT) return@mapNotNull null
        val (zoom, horizontal, vertical) = parts
        runCatching { path to CoverCrop(zoom, horizontal, vertical) }.getOrNull()
    }.toMap()
}

internal fun writeCoverCrops(crops: Map<String, CoverCrop>): String =
    Json.encodeToString(crops.mapValues { (_, crop) -> listOf(crop.zoom, crop.horizontalBias, crop.verticalBias) })
