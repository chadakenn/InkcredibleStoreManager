package com.inkcredible.manager

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val orderFilters=listOf("all" to "All active","new" to "New","making" to "Making","ready" to "Ready","shipped" to "Shipped","picked_up" to "Picked up","cancelled" to "Cancelled","archive" to "Done")
private fun matchesFilter(order:JSONObject,filter:String):Boolean = when(filter){
    "archive" -> isArchived(order)
    "all" -> !isArchived(order)
    else -> !isArchived(order)&&order.optString("status")==filter
}
private fun pickupOrder(order:JSONObject)=order.optString("fulfillment")=="pickup"||order.optJSONObject("customer")?.optString("fulfillment")=="pickup"
internal fun orderQuantity(order:JSONObject)=order.optJSONArray("items")?.objects()?.sumOf{it.optInt("qty",1).coerceAtLeast(0)}?:0
internal fun orderDate(order:JSONObject):String=runCatching{
    Instant.parse(order.optString("createdAt")).atZone(ZoneId.of("America/New_York")).format(DateTimeFormatter.ofPattern("MMM d, yyyy",Locale.US))
}.getOrDefault("Date unavailable")
private fun orderMatchesQuery(order:JSONObject,query:String):Boolean{
    val q=query.trim()
    if(q.isEmpty())return true
    val customer=order.optJSONObject("customer")
    val fields=listOf(orderText(order,"displayCode"),orderText(order,"id"),orderText(order,"trackingNumber"),customer?.optString("name").orEmpty(),customer?.optString("email").orEmpty())+
        (order.optJSONArray("items")?.objects()?.map{it.optString("name")}?:emptyList())
    return fields.any{it.contains(q,ignoreCase=true)}
}
@Composable
internal fun OrderStatusTag(order:JSONObject){
    val status=if(isArchived(order))"archive" else order.optString("status")
    val label=when(status){"archive"->"Archived";"new"->"New";"making"->"Making";"ready"->"Ready";"shipped"->"Shipped";"picked_up"->"Picked up";"cancelled"->"Cancelled";else->"Unknown"}
    val color=when(status){"new"->Color(0xFFF3A9E1);"making"->Color(0xFFC9B6FF);"ready"->Color(0xFFFFD18A);"shipped","picked_up"->Color(0xFF9CE1B0);"cancelled"->Color(0xFFFFB4AB);else->MaterialTheme.colorScheme.onSurfaceVariant}
    Surface(color=color.copy(alpha=.14f),shape=MaterialTheme.shapes.small){
        Text(label,Modifier.padding(horizontal=9.dp,vertical=4.dp),color=color,style=MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun OrderDetailSection(title:String,initiallyOpen:Boolean=false,content:@Composable ColumnScope.()->Unit){
    var expanded by remember { mutableStateOf(initiallyOpen) }
    OutlinedCard(Modifier.fillMaxWidth()){
        Column(Modifier.padding(5.dp)){
            TextButton(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    Text(title,style=MaterialTheme.typography.titleMedium)
                    Text(if(expanded)"Hide" else "Show")
                }
            }
            if(expanded)Column(Modifier.padding(horizontal=8.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
        }
    }
}

@Composable
internal fun OrdersQueue(orders:List<JSONObject>,busy:Boolean,filter:String,query:String,onFilter:(String)->Unit,onQuery:(String)->Unit,onRefresh:()->Unit,onOpen:(JSONObject)->Unit){
    val shown=orders.filter{matchesFilter(it,filter)&&orderMatchesQuery(it,query)}
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
            Text("Orders",style=MaterialTheme.typography.headlineMedium)
            TextButton(onClick=onRefresh,enabled=!busy){Text("Refresh")}
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            listOf("new" to "New","making" to "Making","ready" to "Ready").forEach{(id,label)->
                OutlinedCard(onClick={onFilter(if(filter==id)"all" else id)},modifier=Modifier.weight(1f),enabled=!busy,colors=CardDefaults.outlinedCardColors(containerColor=if(filter==id)MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface)){
                    Column(Modifier.padding(10.dp)){
                        Text(orders.count{matchesFilter(it,id)}.toString(),style=MaterialTheme.typography.titleLarge)
                        Text(label,style=MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        OutlinedTextField(query,onQuery,label={Text("Search orders")},placeholder={Text("Name, order #, tracking")},singleLine=true,modifier=Modifier.fillMaxWidth(),trailingIcon={if(query.isNotEmpty())TextButton(onClick={onQuery("")}){Text("Clear")}})
        LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
            items(orderFilters){(id,label)->
                FilterChip(selected=filter==id,onClick={onFilter(id)},label={Text(label+" ("+orders.count{matchesFilter(it,id)}+")")})
            }
        }
        Text(shown.size.toString()+" "+if(shown.size==1)"order" else "orders",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(shown.isEmpty())Text(if(query.isBlank())"No orders in this queue." else "No matching orders.",Modifier.padding(vertical=20.dp))
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(bottom=12.dp)){
            items(shown,key={it.getString("id")}){order->
                val customer=order.optJSONObject("customer")
                val status=order.optString("status")
                val pickup=pickupOrder(order)
                val action=when{
                    isArchived(order)->"View / restore"
                    status=="shipped"||status=="picked_up"||status=="cancelled"->"Manage / archive"
                    pickup->"Manage pickup"
                    else->"Manage / ship"
                }
                Card(onClick={onOpen(order)},enabled=!busy,modifier=Modifier.fillMaxWidth()){
                    Column(Modifier.padding(11.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Text(order.optString("displayCode","Order"),Modifier.weight(1f),style=MaterialTheme.typography.labelLarge,maxLines=1,overflow=TextOverflow.Ellipsis)
                            OrderStatusTag(order)
                        }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Text(customer?.optString("name").orEmpty(),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text(String.format(Locale.US,"$%.2f",order.optDouble("total",0.0)),style=MaterialTheme.typography.titleLarge)
                        }
                        Text(orderDate(order)+" • "+orderQuantity(order)+(if(orderQuantity(order)==1)" item" else " items"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Text((if(isPaid(order))"Paid" else "Payment not confirmed")+" • "+(if(pickup)"Pickup" else "Shipping"),style=MaterialTheme.typography.bodySmall)
                        if(orderText(order,"trackingNumber").isNotBlank())Text("Tracking saved"+(if(orderText(order,"deliveredAt").isNotBlank())" • Delivered" else ""),style=MaterialTheme.typography.labelSmall)
                        HorizontalDivider()
                        Text(action+" ›",color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelLarge,modifier=Modifier.padding(vertical=2.dp))
                    }
                }
            }
        }
    }
}
