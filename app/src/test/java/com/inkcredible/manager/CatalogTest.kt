package com.inkcredible.manager

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CatalogTest {
    private val original = JSONObject().put("inventoryQuantity", 3)

    @Test fun editingTheNameDoesNotPutSoldStockBack() {
        val patch = JSONObject().put("name", "Updated")
        patch.setInventory(original, "3")
        assertFalse(patch.has("inventoryQuantity"))
    }

    @Test fun explicitStockChangesIncludeZeroAndClearing() {
        val patch = JSONObject()
        patch.setInventory(original, "0")
        assertEquals(0, patch.getInt("inventoryQuantity"))
        patch.setInventory(original, "")
        assertTrue(patch.has("inventoryQuantity") && patch.isNull("inventoryQuantity"))
    }

    @Test fun newListingsAndDuplicatesKeepSelectedStock() {
        val create = JSONObject()
        create.setInventory(null, "3")
        assertEquals(3, create.getInt("inventoryQuantity"))
    }

    @Test fun rejectUnchargeableOrRoundedPrices() {
        for (price in listOf("0", "0.001", "2.345", "NaN", "Infinity")) {
            assertFalse(price, validProductPrice(price, "Pens", false))
        }
        assertTrue(validProductPrice("0.01", "Pens", false))
        assertTrue(validProductPrice("100000.00", "Pens", false))
    }

    @Test fun canvasWithoutOptionsMustMatchServerDefault() {
        assertFalse(validProductPrice("49", "Canvas", false))
        assertTrue(validProductPrice("35.00", "Canvas", false))
        assertTrue(validProductPrice("49", "Canvas", true))
    }
}
