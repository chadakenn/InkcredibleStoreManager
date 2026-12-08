package com.inkcredible.manager

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate
import java.util.Locale

internal fun isPaid(o: JSONObject)=o.optBoolean("paid") || (!o.isNull("stripeSessionId") && o.optString("stripeSessionId").isNotBlank())
private fun usd(v:Double)=String.format(Locale.US,"$%.2f",v)
@Composable
fun SalesScreen(orders:List<JSONObject>,busy:Boolean,onRefresh:()->Unit) {
    val zone=ZoneId.of("America/New_York")
    val today=LocalDate.now(zone)
    val paid=orders.filter(::isPaid)
    fun date(o:JSONObject)=runCatching{Instant.parse(o.optString("createdAt")).atZone(zone).toLocalDate()}.getOrNull()
    fun total(rows:List<JSONObject>)=rows.sumOf{it.optDouble("total",0.0).takeIf{n->n.isFinite() && n>=0}?:0.0}
    var selected by remember { mutableStateOf("This month") }
    val periods=listOf("Today","7 days","This month","All time")
    val selectedRows=paid.filter{ o ->
        val d=date(o)
        when(selected){
            "Today"->d==today
            "7 days"->d!=null&&!d.isBefore(today.minusDays(6))&&!d.isAfter(today)
            "This month"->d!=null&&d.year==today.year&&d.month==today.month
            else->true
        }
    }
    val amount=total(selectedRows)
    val days=if(selected=="Today")1 else if(selected=="This month")today.dayOfMonth else 7
    val chartDays=(0 until days).map{today.minusDays((days-1-it).toLong())}
    val bars=chartDays.map{d->total(paid.filter{date(it)==d})}
    val peak=bars.maxOrNull()?.coerceAtLeast(1.0)?:1.0
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Sales overview",style=MaterialTheme.typography.headlineMedium)
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            items(periods.size){i->FilterChip(selected==periods[i],{selected=periods[i]},label={Text(periods[i])})}
        }
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){
            Column(Modifier.fillMaxWidth().padding(18.dp)){
                Text(selected);Text(usd(amount),style=MaterialTheme.typography.displaySmall)
                Text("${selectedRows.size} paid ${if(selectedRows.size==1)"order" else "orders"}")
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Card(Modifier.weight(1f)){Column(Modifier.padding(12.dp)){Text("Average order");Text(usd(if(selectedRows.isEmpty())0.0 else amount/selectedRows.size),style=MaterialTheme.typography.titleLarge)}}
            Card(Modifier.weight(1f)){Column(Modifier.padding(12.dp)){Text("New orders");Text(orders.count{it.optString("status")=="new"&&(it.isNull("archivedAt")||it.optString("archivedAt").isBlank())}.toString(),style=MaterialTheme.typography.titleLarge)}}
        }
        Card{Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text(if(selected=="All time")"Last 7 days" else "Daily paid sales",style=MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().height(110.dp),verticalAlignment=androidx.compose.ui.Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(3.dp)){
                bars.forEach{value->Box(Modifier.weight(1f).fillMaxHeight((value/peak).toFloat().coerceIn(0.025f,1f)).then(Modifier.background(MaterialTheme.colorScheme.primary,androidx.compose.foundation.shape.RoundedCornerShape(3.dp))))}
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(chartDays.first().toString().substring(5));Text(chartDays.last().toString().substring(5))}
            if(bars.all{it==0.0})Text("No paid sales in this chart period.")
        }}
        Text("Eastern time • Includes archived paid orders. Totals are not profit or refund-adjusted.",style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick=onRefresh,enabled=!busy){Text("Refresh")}
    }
}
@Composable
fun OrderEditor(order:JSONObject,busy:Boolean,onSave:(JSONObject)->Unit) {
    val customer=order.optJSONObject("customer")
    val pickup=order.optString("fulfillment")=="pickup" || customer?.optString("fulfillment")=="pickup"
    var status by remember { mutableStateOf(order.optString("status","new")) }
    var carrier by remember { mutableStateOf(if(order.isNull("trackingCarrier"))"" else order.optString("trackingCarrier")) }
    var tracking by remember { mutableStateOf(if(order.isNull("trackingNumber"))"" else order.optString("trackingNumber")) }
    var notes by remember { mutableStateOf(order.optString("productionNotes","")) }
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val valid=pickup || status!="shipped" || tracking.isNotBlank()
    val changed=status!=order.optString("status") || carrier.trim()!=order.optString("trackingCarrier","") || tracking.trim()!=order.optString("trackingNumber","") || notes!=order.optString("productionNotes","")
    val states=(listOf("new","making","ready")+(if(pickup)listOf("picked_up") else listOf("shipped"))+status).distinct()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text(order.optString("displayCode",order.optString("id")),style=MaterialTheme.typography.headlineMedium)
        Text("${customer?.optString("name").orEmpty()} • ${usd(order.optDouble("total",0.0))} • ${if(isPaid(order))"Paid" else "Payment not confirmed"}")
        Text(if(pickup)"Local pickup" else "Shipping")
        if(!pickup)Text(listOf("address","city","state","zip").map{customer?.optString(it).orEmpty()}.filter{it.isNotBlank()}.joinToString(", "))
        order.optJSONArray("items")?.objects()?.forEach{Text("${it.optInt("qty")} × ${it.optString("name")}") }
        Box { OutlinedButton(onClick={menu=true},enabled=!busy){Text("Status: ${status.replace('_',' ')} ▾")}; DropdownMenu(menu,{menu=false}){states.forEach{s->DropdownMenuItem(text={Text(s.replace('_',' '))},onClick={status=s;menu=false})}} }
        if(!pickup){
            OutlinedTextField(carrier,{carrier=it},label={Text("Shipping carrier")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
            OutlinedTextField(tracking,{tracking=it},label={Text("Tracking number")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
        }
        OutlinedTextField(notes,{if(it.length<=4000)notes=it},label={Text("Production notes")},modifier=Modifier.fillMaxWidth(),enabled=!busy,minLines=3)
        if(!valid)Text("Enter a tracking number before marking shipped.")
        Button(onClick={confirm=true},enabled=!busy&&valid&&changed,modifier=Modifier.fillMaxWidth().height(56.dp)){Text("Review order update")}
        Text("Changes may trigger the store's existing customer notifications. This screen does not charge or refund payments.",style=MaterialTheme.typography.bodySmall)
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Update this live order?")},text={Text("Status: ${status.replace('_',' ')}"+if(tracking.isNotBlank())"\nTracking: $tracking" else "")},confirmButton={TextButton(onClick={
        confirm=false
        val fields=JSONObject()
        if(status!=order.optString("status"))fields.put("status",status)
        if(notes!=order.optString("productionNotes",""))fields.put("productionNotes",notes)
        if(!pickup){
            if(carrier.trim()!=order.optString("trackingCarrier",""))fields.put("trackingCarrier",carrier.trim())
            if(tracking.trim()!=order.optString("trackingNumber",""))fields.put("trackingNumber",tracking.trim())
        }
        onSave(fields)
    }){Text("Save")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
}
