package com.inkcredible.manager

import org.json.JSONObject

internal fun JSONObject.setInventory(original: JSONObject?, quantity: String) {
    val stock = quantity.toIntOrNull()
    // A sale can reduce stock while the editor is open. PATCH only intentional changes.
    if (original != null) {
        val previous = if (original.isNull("inventoryQuantity")) null else original.getInt("inventoryQuantity")
        if (previous == stock) return
    }
    put("inventoryQuantity", stock ?: JSONObject.NULL)
}

private val dollarAmount = Regex("(?:[0-9]{1,6}(?:[.][0-9]{0,2})?|[.][0-9]{1,2})")

internal fun validProductPrice(price: String, category: String, hasOptions: Boolean): Boolean {
    if (!dollarAmount.matches(price)) return false
    val dollars = price.toDouble()
    // server/catalog.mjs applies its $35 base price when supplying default canvas sizes.
    if (category == "Canvas" && !hasOptions) return dollars == 35.0
    return dollars in 0.01..100000.0
}
