package com.inkcredible.manager

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.ui.platform.LocalContext
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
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
import java.time.format.DateTimeFormatter
import java.util.Locale

// The server confirms payment explicitly. A Checkout session can still be unpaid.
internal fun isPaid(o: JSONObject) = o.opt("paid") == true
private fun usd(v:Double)=String.format(Locale.US,"$%.2f",v)
private fun readableEmailDate(value:String):String=runCatching{
    Instant.parse(value).atZone(ZoneId.of("America/New_York"))
        .format(DateTimeFormatter.ofPattern("MMM d, yyyy 'at' h:mm a z",Locale.US))
}.getOrDefault("Date unavailable")
private fun carrierTrackingUrl(carrier:String,number:String):String? {
    if(number.isBlank())return null
    val encoded=Uri.encode(number.trim().replace(" ",""))
    return when(carrier.trim().lowercase(Locale.US)){
        "usps"->"https://tools.usps.com/go/TrackConfirmAction?tLabels="+encoded
        "ups"->"https://www.ups.com/track?tracknum="+encoded
        "fedex"->"https://www.fedex.com/fedextrack/?trknbr="+encoded
        "dhl"->"https://www.dhl.com/us-en/home/tracking.html?submit=1&tracking-id="+encoded
        else->null
    }
}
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
fun OrderEditor(order:JSONObject,busy:Boolean,onRefreshEmail:()->Unit,onSave:(JSONObject)->Unit) {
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
    val context=LocalContext.current
    var scanNotice by remember { mutableStateOf("") }
    val scanner=rememberLauncherForActivityResult(ScanContract()){result->
        result.contents?.let{raw->
            val value=raw.trim()
            if(value.matches(Regex("[A-Za-z0-9 -]{8,80}"))){
                tracking=value
                scanNotice="Scanned barcode. Check it against the printed tracking number before saving."
            }else scanNotice="This barcode is not a simple tracking number. Enter the printed number manually."
        }
    }
    val carriers=listOf("USPS","UPS","FedEx","DHL","Other")
    val canShip=!pickup&&!archived&&current!="cancelled"&&isPaid(order)&&tracking.isNotBlank()&&carrier.isNotBlank()
    val trackingChanged=carrier.trim()!=originalCarrier||tracking.trim()!=originalTracking
    fun review(fields:JSONObject,description:String){pending=fields;prompt=description}
    fun shippingFields()=JSONObject().put("trackingCarrier",carrier.trim()).put("trackingNumber",tracking.trim())
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(bottom=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Card(Modifier.fillMaxWidth()){
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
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
            if(!pickup){
                val street=customer?.optString("address").orEmpty()
                val locality=listOf("city","state","zip").map{customer?.optString(it).orEmpty()}.filter{it.isNotBlank()}.joinToString(" ")
                val address=listOf(customer?.optString("name").orEmpty(),street,locality).filter{it.isNotBlank()}.joinToString("\n")
                Text(listOf(street,locality).filter{it.isNotBlank()}.joinToString("\n"))
                OutlinedButton(onClick={
                    val clip=ClipData.newPlainText("Shipping address",address)
                    clip.description.extras=PersistableBundle().apply{putBoolean("android.content.extra.IS_SENSITIVE",true)}
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
                    Toast.makeText(context,"Shipping address copied",Toast.LENGTH_SHORT).show()
                },enabled=street.isNotBlank()){Text("Copy shipping address")}
            }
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
            OutlinedTextField(tracking,{tracking=it;scanNotice=""},label={Text("Tracking number")},modifier=Modifier.fillMaxWidth(),enabled=!busy&&!archived,singleLine=true)
            OutlinedButton(onClick={
                runCatching{
                    scanner.launch(ScanOptions().setDesiredBarcodeFormats(listOf("CODE_128","CODE_39","ITF","CODABAR","CODE_93")).setPrompt("Scan the tracking barcode").setBeepEnabled(false).setCaptureActivity(TrackingCaptureActivity::class.java).setOrientationLocked(true))
                }.onFailure{scanNotice="Camera scanner unavailable. Enter the tracking number manually."}
            },enabled=!busy&&!archived,modifier=Modifier.fillMaxWidth()){Text("Scan shipping barcode")}
            if(scanNotice.isNotBlank())Text(scanNotice,style=MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick={review(shippingFields(),"Save the tracking number without changing the order status?")},enabled=!busy&&!archived&&current!="shipped"&&trackingChanged&&tracking.isNotBlank()&&carrier.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Save tracking only")}
            Button(onClick={review(shippingFields().put("status","shipped").apply{if(current!="shipped"||orderText(order,"shippedAt").isBlank())put("shippedAt",Instant.now().toString())},"Mark this paid order shipped with "+carrier.trim()+" tracking "+tracking.trim()+"? The store will queue its normal shipment email if it has not already been sent.")},enabled=!busy&&canShip&&(current!="shipped"||trackingChanged),modifier=Modifier.fillMaxWidth()){Text(if(current=="shipped")"Update shipment tracking" else "Mark shipped & email customer")}
            if(current=="shipped"){
                val email=order.optJSONObject("shipmentEmail")
                val status=when(email?.optString("status")){
                    "sent"->"Sent to email provider"
                    "retrying"->"Failed attempt; retry scheduled"
                    "skipped"->"Skipped by server"
                    "pending"->"Pending"
                    "disabled"->"Email sending disabled"
                    "not_eligible"->"Not eligible for automatic email"
                    else->"Status unavailable"
                }
                Text("Shipment email: "+status,style=MaterialTheme.typography.titleSmall)
                email?.optString("sentAt")?.takeIf{it.isNotBlank()}?.let{Text("Accepted: "+readableEmailDate(it),style=MaterialTheme.typography.bodySmall)}
                Text("Provider acceptance is not proof of inbox delivery. Editing tracking does not guarantee another email.",style=MaterialTheme.typography.bodySmall)
                TextButton(onClick=onRefreshEmail,enabled=!busy){Text("Refresh email status")}
            }
            if(originalTracking.isNotBlank()){
                Text("Saved tracking: "+originalTracking)
                val trackingStatus=orderText(order,"trackingStatus")
                if(trackingStatus.isNotBlank())Text("Tracking status: "+trackingStatus.replace('_',' '))
                if(orderText(order,"deliveredAt").isNotBlank())Text("Delivered")
                orderText(order,"trackingDetail").takeIf{it.isNotBlank()}?.let{Text(it)}
                val trackingUrl=carrierTrackingUrl(originalCarrier,originalTracking)
                if(trackingUrl!=null){
                    OutlinedButton(onClick={
                        runCatching{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(trackingUrl)))}
                            .onFailure{Toast.makeText(context,"No browser available. Copy the tracking number instead.",Toast.LENGTH_SHORT).show()}
                    },enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Track package on "+originalCarrier)}
                }
                OutlinedButton(onClick={
                    val clip=ClipData.newPlainText("Tracking number",originalTracking)
                    clip.description.extras=PersistableBundle().apply{putBoolean("android.content.extra.IS_SENSITIVE",true)}
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
                    Toast.makeText(context,"Tracking number copied",Toast.LENGTH_SHORT).show()
                },enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Copy tracking number")}
                Text(if(trackingUrl!=null)"Opens the carrier's website. No paid tracking service." else "Use the copied number on your carrier's website.",style=MaterialTheme.typography.bodySmall)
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
