package com.inkcredible.manager

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.util.Locale

// Standalone sandbox. Never changes a real order.
internal data class ShippingParcel(
    val length: BigDecimal,
    val width: BigDecimal,
    val height: BigDecimal,
    val weight: BigDecimal
)

internal data class ShippingQuote(
    val id: String,
    val carrier: String,
    val service: String,
    val amount: BigDecimal
)

private fun validDimension(text: String, max: Int): BigDecimal? =
    text.trim().toBigDecimalOrNull()?.takeIf {
        it.signum() > 0 && it <= BigDecimal(max) && it.scale() in 0..3
    }

@Composable
internal fun ShippoShippingScreen(
    busy: Boolean,
    onQuote: (ShippingParcel) -> Unit,
    quotes: List<ShippingQuote>,
    onReviewTestLabel: (ShippingQuote) -> Unit,
    modifier: Modifier = Modifier
) {
    var length by remember { mutableStateOf("") }
    var width by remember { mutableStateOf("") }
    var height by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    var requestedParcel by remember { mutableStateOf<ShippingParcel?>(null) }
    var review by remember { mutableStateOf<ShippingQuote?>(null) }
    val l = validDimension(length, 108)
    val w = validDimension(width, 108)
    val h = validDimension(height, 108)
    val oz = validDimension(weight, 1120)
    val parcel = if(l != null && w != null && h != null && oz != null) ShippingParcel(l,w,h,oz) else null
    val showQuotes = requestedParcel != null && requestedParcel == parcel && !busy
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Shippo shipping", style = MaterialTheme.typography.titleLarge)
        Text("Test mode only", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
        Text("Sample shipments only. Test labels cannot be mailed. No real postage or order changes.", style = MaterialTheme.typography.bodySmall)
        Text("Package details", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = {
            length = "8"; width = "6"; height = "2"; weight = "8"
            requestedParcel = null; review = null
        }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Use sample 8 × 6 × 2 in / 8 oz") }
        Text("For other packages, enter their actual measured size and weight.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ParcelField("Length (in)", length, { length = it; requestedParcel = null; review = null }, !busy, Modifier.weight(1f))
            ParcelField("Width (in)", width, { width = it; requestedParcel = null; review = null }, !busy, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ParcelField("Height (in)", height, { height = it; requestedParcel = null; review = null }, !busy, Modifier.weight(1f))
            ParcelField("Weight (oz)", weight, { weight = it; requestedParcel = null; review = null }, !busy, Modifier.weight(1f))
        }
        Button(onClick = {
            parcel?.let { requestedParcel = it; review = null; onQuote(it) }
        }, enabled = !busy && parcel != null, modifier = Modifier.fillMaxWidth()) {
            Text(if(busy) "Working..." else "Compare test rates")
        }
        if(showQuotes) {
            Text("Test rates", style = MaterialTheme.typography.titleMedium)
            if(quotes.isEmpty()) Text("No rates available.")
            quotes.sortedBy { it.amount }.forEach { rate ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(rate.carrier, style = MaterialTheme.typography.titleMedium)
                            Text(rate.service, style = MaterialTheme.typography.bodySmall)
                            Text(String.format(Locale.US, "$%.2f", rate.amount))
                        }
                        TextButton(onClick = { review = rate }) { Text("Review") }
                    }
                }
            }
        }
    }
    review?.takeIf { showQuotes && it in quotes }?.let { rate ->
        AlertDialog(
            onDismissRequest = { review = null },
            title = { Text("Generate test label?") },
            text = { Text(rate.carrier + " " + rate.service + " • " + String.format(Locale.US, "$%.2f", rate.amount) + "\nNo real postage will be purchased.") },
            confirmButton = {
                TextButton(onClick = { review = null; requestedParcel = null; onReviewTestLabel(rate) }, enabled = !busy) { Text("Generate test label") }
            },
            dismissButton = { TextButton(onClick = { review = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ParcelField(label: String, value: String, onChange: (String) -> Unit, enabled: Boolean, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { if(it.length <= 12 && it.matches(Regex("[0-9]*[.]?[0-9]*"))) onChange(it) },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        enabled = enabled,
        modifier = modifier
    )
}
