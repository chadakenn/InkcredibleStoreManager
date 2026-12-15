package com.inkcredible.manager

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class OrderDetailsTest {
    @Test fun showsTheOrderedVariantAndScent() {
        val details = itemDetails(JSONObject("""{"freshieScent":"Lemon","freshieNote":"Light","selectedOptions":{"Size":"Small"}}"""))
        assertTrue(details.contains("Scent: Lemon"))
        assertTrue(details.contains("Note: Light"))
        assertTrue(details.contains("Size: Small"))
    }

    @Test fun showsPackQuantityWithoutExposingUploadedFileLinks() {
        val details = itemDetails(JSONObject("""{"stickerQty":50,"stickerSize":"3 in","artworkUrl":"private","notes":"Blue"}"""))
        assertTrue(details.contains("Stickers: 50"))
        assertTrue(details.contains("Sticker size: 3 in"))
        assertTrue(details.contains("Notes: Blue"))
        assertFalse(details.any { it.contains("private") })
    }
}
