package com.inkcredible.manager

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.util.Locale

private data class Offer(val category:String,val enabled:Boolean,val quantity:String,val price:String)
private fun cents(text:String):Int? = runCatching{BigDecimal(text).movePointRight(2).intValueExact()}.getOrNull()?.takeIf{it in 1..1000000}
@Composable
fun SpecialsScreen(rules:List<JSONObject>,busy:Boolean,onSave:(JSONArray)->Unit,onAnnouncement:()->Unit) {
    var offers by remember(rules) { mutableStateOf(listOf("Pens" to 3,"Stickers" to 6).map{(category,qty)->
        val rule=rules.find{it.optString("category")==category}
        Offer(category,rule?.optBoolean("enabled")?:false,(rule?.optInt("quantity",qty)?:qty).toString(),String.format(Locale.US,"%.2f",(rule?.optInt("priceCents",1500)?:1500)/100.0))
    }) }
    var confirm by remember { mutableStateOf(false) }
    val valid=offers.all{it.quantity.toIntOrNull()?.let{q->q in 2..30}==true&&cents(it.price)!=null}
    fun update(i:Int,value:Offer){offers=offers.mapIndexed{j,o->if(i==j)value else o}}
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(bottom=20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("Sales & specials",style=MaterialTheme.typography.headlineMedium)
        Text("Mix and match within each category. Complete bundles only. Extra items remain regular price.")
        offers.forEachIndexed{i,o->
            Card{Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){Text(o.category,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge);Switch(o.enabled,{update(i,o.copy(enabled=it))},enabled=!busy)}
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    OutlinedTextField(o.quantity,{update(i,o.copy(quantity=it.take(2)))},label={Text("Quantity")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),enabled=!busy,modifier=Modifier.weight(1f))
                    OutlinedTextField(o.price,{update(i,o.copy(price=it.take(9)))},label={Text("Bundle price ($)")},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),enabled=!busy,modifier=Modifier.weight(1f))
                }
                Text(if(o.enabled)"Sale banner will show: ${o.quantity} ${o.category.lowercase()} for $${o.price}" else "Disabled",color=MaterialTheme.colorScheme.primary)
            }}
        }
        Text("Custom print orders are excluded. A bundle never raises the normal price.",style=MaterialTheme.typography.bodySmall)
        Button(onClick={confirm=true},enabled=valid&&!busy,modifier=Modifier.fillMaxWidth().height(54.dp)){Text("Review & save specials")}
        OutlinedButton(onClick=onAnnouncement,enabled=!busy){Text("Manage announcement banner")}
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Update live store specials?")},text={Text(offers.joinToString("\n"){if(it.enabled)"${it.quantity} ${it.category} for $${it.price}" else "${it.category}: disabled"})},confirmButton={TextButton(onClick={confirm=false;val rulesOut=JSONArray();offers.forEach{rulesOut.put(JSONObject().put("category",it.category).put("enabled",it.enabled).put("quantity",it.quantity.toInt()).put("priceCents",cents(it.price)!!))};onSave(rulesOut)}){Text("Save specials")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
}
