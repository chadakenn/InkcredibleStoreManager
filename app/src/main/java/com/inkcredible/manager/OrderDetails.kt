package com.inkcredible.manager

import org.json.JSONObject

// Display fulfillment fields, never the raw custom object (it can contain private file links).
private val detailLabels = mapOf(
    "scent" to "Scent", "size" to "Size", "color" to "Color", "text" to "Text",
    "notes" to "Notes", "optionSummary" to "Option summary",
    "freshieScent" to "Scent", "freshieNote" to "Note", "photoFreshieSize" to "Size",
    "style" to "Style", "cut" to "Cut", "stickerQty" to "Stickers", "stickerSize" to "Sticker size",
    "bannerSizeLabel" to "Banner size", "bannerSides" to "Sides", "bannerNotes" to "Banner notes",
    "canvasSizeLabel" to "Canvas size", "canvasFinish" to "Finish", "canvasNotes" to "Canvas notes",
    "cardPackQty" to "Cards per pack", "cardNotes" to "Card notes",
    "printWidthIn" to "Width (in)", "printHeightIn" to "Height (in)", "printNotes" to "Print notes"
)

internal fun itemDetails(custom: JSONObject): List<String> = buildList {
    detailLabels.forEach { (key, label) ->
        val value = orderText(custom, key)
        if (value.isNotBlank()) add("$label: $value")
    }
    custom.optJSONObject("selectedOptions")?.let { options ->
        for (name in options.keys()) {
            val value = options.opt(name) as? String ?: continue
            if (value.isNotBlank()) add("$name: $value")
        }
    }
    if (custom.optBoolean("logoComingByEmail")) add("Artwork: Customer will email artwork")
}
