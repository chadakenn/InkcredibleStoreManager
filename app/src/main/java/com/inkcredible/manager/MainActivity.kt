package com.inkcredible.manager

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val api = StoreApi()
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MaterialTheme(colorScheme = darkColorScheme(primary=Color(0xFFF3A9E1),onPrimary=Color(0xFF32132F),background=Color(0xFF17121F),surface=Color(0xFF211A2B))) { StoreManager(api) } } }
}
private fun money(n: Double) = String.format(Locale.US,"$%.2f",n)
private fun imageAddress(path: String): String? = when { path.startsWith("/uploads/products/") -> StoreApi.BASE+path; path.startsWith("https://") -> path; else -> null }
private val categories = listOf("Pens","Stickers","Car Freshies","Canvas","Custom")

@Composable
fun StoreManager(api: StoreApi) {
    val scope=rememberCoroutineScope()
    val resolver=LocalContext.current.contentResolver
    var user by remember { mutableStateOf<String?>(null) }
    var screen by remember { mutableStateOf("Home") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var products by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var orders by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var announcement by remember { mutableStateOf<JSONObject?>(null) }
    fun clearSession() { api.logout(); user=null; products=emptyList(); orders=emptyList(); editing=null; announcement=null; screen="Home" }
    fun perform(action: suspend () -> Unit) {
        if(busy) return
        busy=true; message=""
        scope.launch { try { action() } catch(e: CancellationException) { throw e } catch(e: SessionExpired) { clearSession(); message=e.message.orEmpty() } catch(e: Exception) { message=e.message ?: "Could not reach the store." } finally { busy=false } }
    }
    fun open(name: String) { when(name) { "Products" -> perform { products=api.products(); screen=name }; "Orders" -> perform { orders=api.orders(); screen=name }; "Announcement" -> perform { announcement=api.announcement(); screen=name }; else -> { screen=name; message="" } } }
    Scaffold(topBar={ Surface { Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp), horizontalArrangement=Arrangement.SpaceBetween) { Text("Inkcredible",style=MaterialTheme.typography.headlineSmall); if(user!=null) TextButton(onClick={ clearSession(); message="" },enabled=!busy){Text("Sign out")} } } }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(horizontal=18.dp)) {
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(message.isNotBlank()) Text(message,Modifier.padding(vertical=8.dp),color=MaterialTheme.colorScheme.primary)
            if(user==null) {
                var username by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
                Text("Store Manager",style=MaterialTheme.typography.headlineMedium)
                Text("Built for Kellie. Because she’s the boss. 👑",style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(top=8.dp))
                Text("Chad: Technical Support",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Sign in with your existing store account.",Modifier.padding(vertical=12.dp))
                OutlinedTextField(username,{username=it},label={Text("Username")},singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!busy)
                OutlinedTextField(password,{password=it},label={Text("Password")},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth(),enabled=!busy)
                Button(onClick={ val entered=password; password=""; perform { user=api.login(username,entered); screen="Home" } },enabled=!busy&&username.isNotBlank()&&password.isNotBlank(),modifier=Modifier.fillMaxWidth().padding(top=16.dp).height(56.dp)){Text("Sign in")}
            } else {
                if(screen!="Home") TextButton(onClick={screen="Home";message=""},enabled=!busy){Text("‹ Home")}
                when(screen) {
                    "Home" -> Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        Text("Hey, ${user}!",style=MaterialTheme.typography.headlineMedium)
                        Text("What would you like to do today?")
                        Button(onClick={editing=null;open("Edit")},enabled=!busy,modifier=Modifier.fillMaxWidth().height(88.dp)){Text("+ Add a new product",style=MaterialTheme.typography.titleLarge)}
                        listOf("Products" to "My products • Edit, stock, hide", "Orders" to "Orders • View customer orders", "Announcement" to "Website announcement").forEach { (key,label) -> OutlinedButton(onClick={open(key)},enabled=!busy,modifier=Modifier.fillMaxWidth().height(68.dp)){Text(label)} }
                        Text("Development build • Live store connection • Review changes before saving",style=MaterialTheme.typography.labelSmall)
                    }
                    "Products" -> {
                        var search by remember { mutableStateOf("") }
                        OutlinedTextField(search,{search=it},label={Text("Find a product")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                        TextButton(onClick={open("Products")},enabled=!busy){Text("Refresh")}
                        LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.weight(1f)) {
                            items(products.filter { it.optString("name").contains(search,true) || it.optString("category").contains(search,true) },key={it.getString("id")}) { p ->
                                Card(onClick={editing=p;open("Edit")},enabled=!busy) { Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                    AsyncImage(model=imageAddress(p.optString("imageUrl")),contentDescription=null,modifier=Modifier.size(72.dp),contentScale=ContentScale.Crop)
                                    Column { Text(p.optString("name"),style=MaterialTheme.typography.titleMedium); Text("${p.optString("category")} • ${money(p.optDouble("price",0.0))}"); Text(if(p.optBoolean("hidden")) "Hidden" else if(p.isNull("inventoryQuantity")) "Made to order" else "Stock: ${p.optInt("inventoryQuantity")}") }
                                } }
                            }
                        }
                    }
                    "Edit" -> ProductEditor(editing,busy) { fields,photo -> perform {
                        if(photo!=null) fields.put("imageUrl",api.upload(resolver,photo))
                        api.saveProduct(editing?.getString("id"),fields)
                        screen="Home"; editing=null; message="Product saved to the website."
                    } }
                    "Orders" -> {
                        Text("Orders",style=MaterialTheme.typography.headlineMedium)
                        TextButton(onClick={open("Orders")},enabled=!busy){Text("Refresh")}
                        if(orders.isEmpty()) Text("No orders returned.")
                        LazyColumn(modifier=Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)) { items(orders,key={it.getString("id")}) { order ->
                            Card { Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                Text(order.optString("displayCode",order.getString("id")),style=MaterialTheme.typography.titleMedium)
                                Text("${order.optJSONObject("customer")?.optString("name").orEmpty()} • ${money(order.optDouble("total",0.0))}")
                                Text("${order.optString("status").replace('_',' ')} • ${if(order.optBoolean("paid")) "Paid" else "Payment not confirmed"}")
                                order.optJSONArray("items")?.objects()?.forEach { Text("${it.optInt("qty")} × ${it.optString("name")}") }
                            } }
                        } }
                    }
                    "Announcement" -> {
                        var enabled by remember { mutableStateOf(announcement?.optBoolean("enabled")?:true) }; var text by remember { mutableStateOf(announcement?.optString("message").orEmpty()) }; var confirm by remember { mutableStateOf(false) }
                        Text("Website announcement",style=MaterialTheme.typography.headlineMedium)
                        Row { Switch(enabled,{enabled=it},enabled=!busy); Text("Show banner",Modifier.padding(12.dp)) }
                        OutlinedTextField(text,{if(it.length<=120) text=it},label={Text("Message")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
                        Button(onClick={confirm=true},enabled=!busy&&(!enabled||text.trim().length>=2)){Text("Review change")}
                        if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Update live website?")},text={Text(if(enabled) text else "Hide the announcement banner.")},confirmButton={TextButton(onClick={confirm=false;perform {api.saveAnnouncement(enabled,text);screen="Home";message="Announcement saved."}}){Text("Publish")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductEditor(p: JSONObject?,busy: Boolean,onSave:(JSONObject,Uri?)->Unit) {
    val context=LocalContext.current
    var name by remember { mutableStateOf(p?.optString("name").orEmpty()) }
    var price by remember { mutableStateOf(p?.optDouble("price")?.toString().orEmpty()) }
    var category by remember { mutableStateOf(p?.optString("category")?:"Pens") }
    var quantity by remember { mutableStateOf(if(p==null||p.isNull("inventoryQuantity")) "" else p.optInt("inventoryQuantity").toString()) }
    var description by remember { mutableStateOf(p?.optString("description").orEmpty()) }
    var tagline by remember { mutableStateOf(p?.optString("tagline").orEmpty()) }
    var hidden by remember { mutableStateOf(p?.optBoolean("hidden")?:false) }
    var featured by remember { mutableStateOf(p?.optBoolean("featured")?:false) }
    var photo by remember { mutableStateOf<Uri?>(null) }; var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var confirm by remember { mutableStateOf(false) }; var menu by remember { mutableStateOf(false) }; var photoError by remember { mutableStateOf("") }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){ if(it!=null)photo=it }
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()){ if(it)photo=cameraUri }
    val valid=name.isNotBlank()&&name.length<=120&&price.toDoubleOrNull()?.let { it.isFinite()&&it>=0&&it<=100000 }==true&&(quantity.isBlank()||quantity.toIntOrNull()?.let{it in 0..1000000}==true)&&(p!=null||photo!=null)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(if(p==null)"Add a product" else "Edit product",style=MaterialTheme.typography.headlineMedium)
        AsyncImage(model=photo?:imageAddress(p?.optString("imageUrl").orEmpty()),contentDescription="Product photo preview",modifier=Modifier.fillMaxWidth().height(180.dp),contentScale=ContentScale.Fit)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={ try { photoError=""; val dir=File(context.cacheDir,"camera").apply{mkdirs()}; val file=File.createTempFile("product-",".jpg",dir); cameraUri=FileProvider.getUriForFile(context,"${context.packageName}.photos",file); camera.launch(cameraUri!!) } catch(e:Exception){photoError="Could not open camera. Choose a photo instead."} },enabled=!busy&&android.content.Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).resolveActivity(context.packageManager)!=null){Text("Take photo")}
            OutlinedButton(onClick={pick.launch("image/*")},enabled=!busy){Text("Choose photo")}
        }
        if(photoError.isNotBlank()) Text(photoError)
        OutlinedTextField(name,{name=it},label={Text("Product name")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
        OutlinedTextField(price,{price=it},label={Text("Price ($)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth(),enabled=!busy)
        Box { OutlinedButton(onClick={menu=true},enabled=!busy){Text("Category: $category ▾")}; DropdownMenu(menu,{menu=false}) {categories.forEach { c -> DropdownMenuItem(text={Text(c)},onClick={category=c;menu=false}) } } }
        OutlinedTextField(quantity,{quantity=it},label={Text("Stock quantity (blank = made to order)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.fillMaxWidth(),enabled=!busy)
        OutlinedTextField(tagline,{tagline=it},label={Text("Short tagline (optional)")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
        OutlinedTextField(description,{description=it},label={Text("Description")},modifier=Modifier.fillMaxWidth(),enabled=!busy,minLines=3)
        if(p!=null) {
            Row { Switch(hidden,{hidden=it},enabled=!busy); Text("Hide from website",Modifier.padding(12.dp)) }
            Row { Switch(featured,{featured=it},enabled=!busy); Text("Feature on homepage",Modifier.padding(12.dp)) }
        } else Text("New products are published visibly. You can hide or feature them afterward.",style=MaterialTheme.typography.bodySmall)
        Button(onClick={confirm=true},enabled=!busy&&valid,modifier=Modifier.fillMaxWidth().height(56.dp)){Text("Review & save")}
        if(!valid) Text("Add a name, valid price, quantity if needed, and a photo for new products.",style=MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(20.dp))
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Save to live store?")},text={Text("$name\n$category • ${money(price.toDoubleOrNull()?:0.0)}\n${if(hidden)"Hidden" else "Visible to customers"}\n${description.take(200)}")},confirmButton={TextButton(onClick={confirm=false;val fields=JSONObject().put("name",name.trim()).put("price",price.toDouble()).put("category",category).put("inventoryQuantity",quantity.toIntOrNull()?:JSONObject.NULL).put("tagline",tagline).put("description",description); if(p!=null) fields.put("hidden",hidden).put("featured",featured) else fields.put("art",when(category){"Pens"->"pen";"Stickers"->"sticker";"Car Freshies"->"freshie";else->"pack"});onSave(fields,photo)}){Text("Confirm save")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
}
