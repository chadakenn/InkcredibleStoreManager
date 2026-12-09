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
internal fun orderText(order:JSONObject,key:String):String =
    if(order.isNull(key)) "" else order.optString(key).trim()

internal fun isArchived(order:JSONObject)=orderText(order,"archivedAt").isNotBlank()

@Composable
fun OrderEditor(order:JSONObject,busy:Boolean,onRefreshTracking:()->Unit,onSave:(JSONObject)->Unit) {
    val customer=order.optJSONObject("customer")
    val pickup=order.optString("fulfillment")=="pickup" || customer?.optString("fulfillment")=="pickup"
    val current=order.optString("status","new")
    val archived=isArchived(order)
    val originalCarrier=orderText(order,"trackingCarrier")
    val originalTracking=orderText(order,"trackingNumber")
    var carrier by remember(order) { mutableStateOf(originalCarrier.ifBlank{"USPS"}) }
    var tracking by remember(order) { mutableStateOf(originalTracking) }
    var notes by remember(order) { mutableStateOf(orderText(order,"productionNotes")) }
    var instructions by remember(order) { mutableStateOf(orderText(order,"pickupInstructions")) }
    var menu by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<JSONObject?>(null) }
    var prompt by remember { mutableStateOf("") }
    val carriers=listOf("USPS","UPS","FedEx","DHL","Other")
    val canShip=!pickup&&!archived&&current!="cancelled"&&isPaid(order)&&tracking.isNotBlank()&&carrier.isNotBlank()
    val trackingChanged=carrier.trim()!=originalCarrier||tracking.trim()!=originalTracking
    fun review(fields:JSONObject,description:String){pending=fields;prompt=description}
    fun shippingFields()=JSONObject().put("trackingCarrier",carrier.trim()).put("trackingNumber",tracking.trim())
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Card(Modifier.fillMaxWidth()){
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text(order.optString("displayCode",order.optString("id")),style=MaterialTheme.typography.titleLarge)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    OrderStatusTag(order)
                    Text(usd(order.optDouble("total",0.0)),style=MaterialTheme.typography.titleLarge)
                }
                Text(customer?.optString("name").orEmpty(),style=MaterialTheme.typography.titleMedium)
                Text(orderDate(order)+" • "+(if(isPaid(order))"Paid" else "Payment not confirmed"))
                Text(if(pickup)"Local pickup" else "Shipping")
            }
        }
        OrderDetailSection("Customer & address",initiallyOpen=false){
            Text(customer?.optString("name").orEmpty())
            customer?.optString("email")?.takeIf{it.isNotBlank()}?.let{Text(it)}
            customer?.optString("phone")?.takeIf{it.isNotBlank()}?.let{Text(it)}
            if(!pickup)Text(listOf("address","city","state","zip").map{customer?.optString(it).orEmpty()}.filter{it.isNotBlank()}.joinToString(", "))
        }
        OrderDetailSection("Items • "+orderQuantity(order),initiallyOpen=false){
            order.optJSONArray("items")?.objects()?.forEach{item->
                Text(item.optInt("qty").toString()+" × "+item.optString("name"),style=MaterialTheme.typography.titleSmall)
                item.optJSONObject("custom")?.let{custom->
                    val safeKeys=listOf("scent","size","color","text","notes","optionSummary")
                    safeKeys.forEach{k->orderText(custom,k).takeIf{it.isNotBlank()}?.let{Text(k.replaceFirstChar{c->c.uppercase()}+": "+it,style=MaterialTheme.typography.bodySmall)}}
                }
                HorizontalDivider()
            }
        }
        HorizontalDivider()
        if(!pickup){
            Text("Shipping & tracking",style=MaterialTheme.typography.titleLarge)
            Box {
                OutlinedButton(onClick={menu=true},enabled=!busy&&!archived){Text("Carrier: "+carrier+" ▾")}
                DropdownMenu(menu,{menu=false}){carriers.forEach{c->DropdownMenuItem(text={Text(c)},onClick={carrier=c;menu=false})}}
            }
            if(carrier=="Other"||carrier !in carriers)OutlinedTextField(if(carrier=="Other")"" else carrier,{carrier=it.ifBlank{"Other"}},label={Text("Carrier name")},modifier=Modifier.fillMaxWidth(),enabled=!busy&&!archived,singleLine=true)
            OutlinedTextField(tracking,{tracking=it},label={Text("Tracking number")},modifier=Modifier.fillMaxWidth(),enabled=!busy&&!archived,singleLine=true)
            OutlinedButton(onClick={review(shippingFields(),"Save the tracking number without changing the order status?")},enabled=!busy&&!archived&&current!="shipped"&&trackingChanged&&tracking.isNotBlank()&&carrier.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Save tracking only")}
            Button(onClick={review(shippingFields().put("status","shipped").apply{if(current!="shipped"||orderText(order,"shippedAt").isBlank())put("shippedAt",Instant.now().toString())},"Mark this paid order shipped with "+carrier.trim()+" tracking "+tracking.trim()+"? The store will queue its normal shipment email if it has not already been sent.")},enabled=!busy&&canShip&&(current!="shipped"||trackingChanged),modifier=Modifier.fillMaxWidth()){Text(if(current=="shipped")"Update shipment tracking" else "Mark shipped & email customer")}
            if(current=="shipped")Text("Already shipped. Editing tracking does not guarantee another email.",style=MaterialTheme.typography.bodySmall)
            if(originalTracking.isNotBlank()){
                Text("Saved tracking: "+originalTracking)
                val trackingStatus=orderText(order,"trackingStatus")
                if(trackingStatus.isNotBlank())Text("Tracking status: "+trackingStatus.replace('_',' '))
                if(orderText(order,"deliveredAt").isNotBlank())Text("Delivered")
                orderText(order,"trackingDetail").takeIf{it.isNotBlank()}?.let{Text(it)}
                OutlinedButton(onClick=onRefreshTracking,enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Refresh carrier tracking")}
            }
        } else {
            Text("Pickup instructions",style=MaterialTheme.typography.titleLarge)
            OutlinedTextField(instructions,{if(it.length<=1000)instructions=it},label={Text("Pickup address / times")},modifier=Modifier.fillMaxWidth(),enabled=!busy&&!archived,minLines=3)
            Button(onClick={review(JSONObject().put("status","ready").put("pickupInstructions",instructions.trim()).put("pickupReadyAt",Instant.now().toString()),"Send the customer a pickup-ready email with these instructions?")},enabled=!busy&&!archived&&isPaid(order)&&current !in listOf("picked_up","cancelled","shipped"),modifier=Modifier.fillMaxWidth()){Text(if(current=="ready")"Resend pickup-ready email" else "Ready for pickup & email customer")}
            OutlinedButton(onClick={review(JSONObject().put("status","picked_up").put("pickupPickedUpAt",Instant.now().toString()),"Confirm that the customer collected this order?")},enabled=!busy&&!archived&&isPaid(order)&&current !in listOf("picked_up","cancelled","shipped"),modifier=Modifier.fillMaxWidth()){Text("Mark picked up")}
        }
        HorizontalDivider()
        Text("Order progress",style=MaterialTheme.typography.titleMedium)
        val states=if(pickup)listOf("new","making","cancelled") else listOf("new","making","ready","cancelled")
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            items(states.size){i->
                val next=states[i]
                FilterChip(selected=current==next,onClick={if(current!=next)review(JSONObject().put("status",next),"Change order status to "+next+"? This does not issue a refund.")},enabled=!busy&&!archived,label={Text(next.replaceFirstChar{it.uppercase()})})
            }
        }
        Text("Internal notes",style=MaterialTheme.typography.titleMedium)
        OutlinedTextField(notes,{if(it.length<=4000)notes=it},label={Text("Production notes")},modifier=Modifier.fillMaxWidth(),enabled=!busy&&!archived,minLines=3)
        OutlinedButton(onClick={review(JSONObject().put("productionNotes",notes),"Save these internal production notes?")},enabled=!busy&&!archived&&notes!=orderText(order,"productionNotes"),modifier=Modifier.fillMaxWidth()){Text("Save production notes")}
        if(archived||current in listOf("shipped","picked_up","cancelled")){
            OutlinedButton(onClick={review(JSONObject().put("archivedAt",if(archived)JSONObject.NULL else Instant.now().toString()),if(archived)"Restore this order to the active list?" else "Move this finished order to the archive? Sales and order history will be preserved.")},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(archived)"Restore to active orders" else "Done • Archive order")}
        }
        Text("Customer email is handled by the existing store server. Saving does not prove email delivery. No payment or refund is made here.",style=MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(12.dp))
    }
    pending?.let{fields->AlertDialog(onDismissRequest={pending=null},title={Text("Update live order?")},text={Text(prompt)},confirmButton={TextButton(onClick={pending=null;onSave(fields)},enabled=!busy){Text("Confirm")}},dismissButton={TextButton(onClick={pending=null}){Text("Cancel")}})}
}
