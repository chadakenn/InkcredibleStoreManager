package com.inkcredible.manager

import android.net.Uri
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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

class MainActivity : FragmentActivity() {
    private val api = StoreApi()
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MaterialTheme(colorScheme = darkColorScheme(primary=Color(0xFFF3A9E1),onPrimary=Color(0xFF32132F),background=Color(0xFF17121F),surface=Color(0xFF211A2B))) { StoreManager(api) } } }
}
private fun money(n: Double) = String.format(Locale.US,"$%.2f",n)
private fun imageAddress(path: String): String? = when { path.startsWith("/uploads/products/") -> StoreApi.BASE+path; path.startsWith("https://") -> path; else -> null }
private val categories = listOf("Pens","Stickers","Car Freshies","Canvas","Custom")

@Composable
fun StoreManager(api: StoreApi) {
    val scope=rememberCoroutineScope()
    val activity=LocalContext.current as FragmentActivity
    val vault=remember { SessionVault(activity) }
    val resolver=activity.contentResolver
    var user by remember { mutableStateOf<String?>(null) }
    var savedLogin by remember { mutableStateOf(vault.hasSession()) }
    var biometricMessage by remember { mutableStateOf("") }
    var settings by remember { mutableStateOf(false) }
    var updateScreen by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AppUpdate?>(null) }
    var offeredVersion by remember { mutableIntStateOf(0) }
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(activity) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_RESUME)resumeTick++ }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    val push=remember { OrderPush(activity) }
    var pushEnabled by remember { mutableStateOf(push.enabled()) }
    var pushMessage by remember { mutableStateOf("") }
    var screen by remember { mutableStateOf("Home") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var products by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var orders by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var duplicate by remember { mutableStateOf(false) }
    var selectedOrder by remember { mutableStateOf<JSONObject?>(null) }
    var orderFilter by remember { mutableStateOf("all") }
    var orderQuery by remember { mutableStateOf("") }
    var specialRules by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var announcement by remember { mutableStateOf<JSONObject?>(null) }
    fun clearSession() { settings=false; updateScreen=false; availableUpdate=null; vault.clear(); savedLogin=false; api.logout(); user=null; products=emptyList(); orders=emptyList(); editing=null; duplicate=false; selectedOrder=null; orderFilter="all"; orderQuery=""; announcement=null; specialRules=emptyList(); screen="Home" }
    fun expireSession() { clearSession(); message="Your session expired. Sign in again." }
    fun perform(action: suspend () -> Unit) {
        if(busy) return
        busy=true; message=""
        scope.launch { try { action() } catch(e: CancellationException) { throw e } catch(e: SessionExpired) { clearSession(); message=e.message.orEmpty() } catch(e: Exception) { message=e.message ?: "Could not reach the store." } finally { busy=false } }
    }
    fun enablePush() {
        perform {
            if(!push.configured()||!api.notificationAvailable())error("Push notifications are not configured yet.")
            push.register(api)
            pushEnabled=true;pushMessage="Order alerts enabled."
        }
    }
    val notificationPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ granted->
        if(granted&&user!=null)enablePush() else pushMessage="Allow notifications in Android settings to receive order alerts."
    }
    LaunchedEffect(user){
        if(user!=null&&push.enabled()&&push.configured()){
            perform { try{push.register(api);pushEnabled=true}
            catch(e:CancellationException){throw e}
            catch(e:SessionExpired){throw e}
            catch(e:Exception){pushMessage="Order alerts could not refresh. Open Settings to retry."} }
        }
    }
    // Check authenticated release metadata on sign-in and foreground return.
    // Never interrupt an order or product edit with an automatic installer dialog.
    LaunchedEffect(user,resumeTick) {
        if(user!=null){
            val session=api.sessionToken() ?: return@LaunchedEffect
            try {
                val newer=api.appUpdate()?.takeIf{it.versionCode>BuildConfig.VERSION_CODE}
                if(api.sessionToken()==session)availableUpdate=newer
            } catch(e:CancellationException){throw e}
            catch(e:SessionExpired){if(api.sessionToken()==null)expireSession()}
            catch(_:Exception){ /* Offline checks must not interrupt normal store work. */ }
        }
    }
    LaunchedEffect(availableUpdate,user,screen,busy,settings,updateScreen) {
        val newer=availableUpdate
        if(newer!=null&&user!=null&&screen=="Home"&&!busy&&!settings&&!updateScreen&&newer.versionCode>offeredVersion){
            offeredVersion=newer.versionCode
            updateScreen=true
        }
    }
    fun open(name: String) { when(name) { "Sales" -> perform { orders=api.orders(); screen=name }; "Products" -> perform { products=api.products(); screen=name }; "Orders" -> perform { orders=api.orders(); screen=name }; "Announcement" -> perform { announcement=api.announcement(); screen=name }; "Specials" -> perform { specialRules=api.specials(); screen=name }; else -> { screen=name; message="" } } }
    BackHandler(enabled=user!=null && screen!="Home" && !busy) { screen=if(screen=="OrderDetail")"Orders" else "Home"; message="" }
    Scaffold(bottomBar={
        if(user!=null) NavigationBar {
            listOf("Home" to Icons.Default.Home,"Products" to Icons.Default.List,"Orders" to Icons.Default.ShoppingCart,"Sales" to Icons.Default.Info).forEach { (tab,symbol) ->
                NavigationBarItem(selected=screen==tab||(tab=="Orders"&&screen=="OrderDetail"), onClick={open(tab)}, enabled=!busy, icon={Icon(symbol,contentDescription=null)}, label={Text(tab)})
            }
        }
    }, topBar={ Surface { Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=16.dp,vertical=4.dp), verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) { if(user!=null) Image(painterResource(R.drawable.inkcredible_cat_logo),contentDescription="Inkcredible",modifier=Modifier.width(100.dp).height(48.dp),contentScale=ContentScale.Fit) else Text("Inkcredible",style=MaterialTheme.typography.headlineSmall); if(user!=null) IconButton(onClick={settings=true},enabled=!busy){Icon(Icons.Default.Settings,contentDescription="Settings")} } } }) { pad ->
        val loginScroll = if (user == null) Modifier.imePadding().verticalScroll(rememberScrollState()) else Modifier
        Column(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).padding(horizontal=16.dp).then(loginScroll)) {
            if(settings && user!=null) AlertDialog(onDismissRequest={settings=false},title={Text("Settings")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) { Text("Version "+BuildConfig.VERSION_NAME); Text(if(savedLogin)"Fingerprint login enabled for this session." else "Enable fingerprint login to unlock this session without retyping your password."); Text("The store session expires after 12 hours. No password is saved."); HorizontalDivider(); TextButton(onClick={settings=false;availableUpdate?.let{offeredVersion=maxOf(offeredVersion,it.versionCode)};updateScreen=true}){Text("App updates")}; Text("New paid order alerts",style=MaterialTheme.typography.titleMedium); Text(if(pushEnabled)"Enabled on this phone" else "Off"); Text("Alerts contain no customer details. Enable only on your own device.",style=MaterialTheme.typography.bodySmall); if(pushMessage.isNotBlank())Text(pushMessage); if(push.configured()) { OutlinedButton(onClick={if(android.os.Build.VERSION.SDK_INT>=33&&!push.permissionGranted())notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) else enablePush()},enabled=!busy){Text(if(pushEnabled)"Refresh order alerts" else "Enable order alerts")}; if(pushEnabled)OutlinedButton(onClick={push.disableLocal();pushEnabled=false;perform{api.unregisterNotifications(push.deviceId());pushMessage="Order alerts disabled."}},enabled=!busy){Text("Disable order alerts")} } else Text("Push requires Firebase setup in the release build."); if(biometricMessage.isNotBlank())Text(biometricMessage); if(vault.available()&&!savedLogin) OutlinedButton(onClick={api.sessionToken()?.let { token -> vault.save(token,{savedLogin=true;biometricMessage="Fingerprint login enabled."},{biometricMessage=it}) }}){Text("Enable fingerprint login")}; if(savedLogin) OutlinedButton(onClick={vault.clear();savedLogin=false;biometricMessage="Saved session removed."}){Text("Disable fingerprint login")} }},confirmButton={TextButton(onClick={settings=false}){Text("Done")}},dismissButton={TextButton(enabled=!busy,onClick={settings=false;push.disableLocal();pushEnabled=false;perform{try{if(push.configured())api.unregisterNotifications(push.deviceId())}catch(e:CancellationException){throw e}catch(_:Exception){};clearSession();message=""}}){Text("Sign out")}})
            if(updateScreen&&user!=null) UpdateDialog(api,initialUpdate=availableUpdate,onSessionExpired={expireSession()},onClose={updateScreen=false})
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(message.isNotBlank()) Text(message,Modifier.padding(vertical=8.dp),color=MaterialTheme.colorScheme.primary)
            if(user==null) {
                var username by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
                var rememberLogin by remember { mutableStateOf(false) }
                Image(painterResource(R.drawable.inkcredible_cat_logo),contentDescription="Inkcredible",modifier=Modifier.fillMaxWidth().height(136.dp).padding(vertical=8.dp),contentScale=ContentScale.Fit)
                Text("Store Manager",style=MaterialTheme.typography.headlineMedium)
                Text("Built for Kellie. Because she’s the boss. 👑",style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary,modifier=Modifier.padding(top=8.dp))
                Text("Chad: Technical Support",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Sign in with your existing store account.",Modifier.padding(vertical=12.dp))
                OutlinedTextField(username,{username=it},label={Text("Username")},singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!busy)
                OutlinedTextField(password,{password=it},label={Text("Password")},singleLine=true,visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth(),enabled=!busy)
                if(vault.available()) Row(verticalAlignment=Alignment.CenterVertically){Checkbox(rememberLogin,{rememberLogin=it},enabled=!busy);Text("Enable fingerprint login")}
                Button(onClick={ val entered=password; password=""; perform { user=api.login(username,entered); screen="Home"; if(rememberLogin) api.sessionToken()?.let{ token->vault.save(token,{savedLogin=true;message="Fingerprint login enabled."},{message=it})} else {vault.clear();savedLogin=false} } },enabled=!busy&&username.isNotBlank()&&password.isNotBlank(),modifier=Modifier.fillMaxWidth().padding(top=8.dp).height(56.dp)){Text("Sign in")}
                if(savedLogin && vault.available()) OutlinedButton(onClick={vault.unlock({token->perform { user=api.resume(token);screen="Home" }},{message=it;savedLogin=vault.hasSession()})},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Unlock with fingerprint")}
            } else {
                if(screen !in listOf("Home","Products","Orders","Sales")) TextButton(onClick={screen=if(screen=="OrderDetail")"Orders" else "Home";message=""},enabled=!busy){Text("‹ Back")}
                when(screen) {
                    "Home" -> Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        Text("Hey, ${user}!",style=MaterialTheme.typography.headlineMedium)
                        availableUpdate?.let{release->
                            Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){
                                Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                    Text("Update available: "+release.versionName,style=MaterialTheme.typography.titleMedium)
                                    Text("New improvements are ready to install.")
                                    Button(onClick={offeredVersion=maxOf(offeredVersion,release.versionCode);updateScreen=true},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Update now")}
                                }
                            }
                        }
                        Text("What would you like to do today?")
                        Button(onClick={editing=null;duplicate=false;open("Edit")},enabled=!busy,modifier=Modifier.fillMaxWidth().height(88.dp)){Text("+ Add a new product",style=MaterialTheme.typography.titleLarge)}
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            DashboardTile("Products","Manage stock",Icons.Default.List,busy,Modifier.weight(1f)){open("Products")}
                            DashboardTile("Orders","Manage & ship",Icons.Default.ShoppingCart,busy,Modifier.weight(1f)){open("Orders")}
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            DashboardTile("Sales","View revenue",Icons.Default.Info,busy,Modifier.weight(1f)){open("Sales")}
                            DashboardTile("Specials","Discount setup",Icons.Default.Star,busy,Modifier.weight(1f)){open("Specials")}
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            DashboardTile("Announcement","Website banner",Icons.Default.Notifications,busy,Modifier.weight(1f)){open("Announcement")}
                            DashboardTile("Settings","Login & account",Icons.Default.Settings,busy,Modifier.weight(1f)){settings=true}
                        }
                        OutlinedButton(onClick={perform {
                            if(!api.shippoSandboxAvailable())error("Shippo sandbox is not enabled on the server.")
                            screen="ShippoSandbox"
                        }},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Shipping lab • Test only")}
                        Text("Version "+BuildConfig.VERSION_NAME+" • Live store connection • Review changes before saving",style=MaterialTheme.typography.labelSmall)
                    }
                    "ShippoSandbox" -> {
                        var quoteId by remember { mutableStateOf("") }
                        var quotes by remember { mutableStateOf<List<ShippingQuote>>(emptyList()) }
                        var label by remember { mutableStateOf<JSONObject?>(null) }
                        Column(Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            ShippoShippingScreen(busy,onQuote={parcel->
                                perform {
                                    quoteId="";quotes=emptyList();label=null
                                    val result=api.shippoSandboxQuote(parcel)
                                    val parsed=result.getJSONArray("rates").objects().map { rate ->
                                        check(rate.getString("carrier")=="USPS" && rate.getString("currency")=="USD")
                                        ShippingQuote(rate.getString("id"),rate.getString("carrier"),rate.getString("service"),rate.getString("amount").toBigDecimal())
                                    }
                                    quoteId=result.getString("quoteId")
                                    quotes=parsed
                                }
                            },quotes=quotes,onReviewTestLabel={rate->
                                perform {
                                    val id=quoteId
                                    check(id.isNotBlank() && rate in quotes){"Request fresh test rates."}
                                    quoteId="";quotes=emptyList();label=null
                                    label=api.shippoSandboxLabel(id,rate.id)
                                    message="Test label generated. No live order changed."
                                }
                            })
                            label?.let { result ->
                                Card(Modifier.fillMaxWidth()){
                                    Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                                        Text("Test label ready",style=MaterialTheme.typography.titleMedium)
                                        Text("Tracking (test): "+result.optString("trackingNumber"))
                                        Text("Not valid for mailing. Nothing saved to a customer order.")
                                        val url=android.net.Uri.parse(result.optString("labelUrl"))
                                        OutlinedButton(onClick={
                                            runCatching{activity.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,url))}
                                                .onFailure{message="No PDF viewer available."}
                                        },enabled=!busy && url.scheme=="https" && !url.host.isNullOrBlank(),modifier=Modifier.fillMaxWidth()){Text("Open test PDF")}
                                    }
                                }
                            }
                        }
                    }
                    "Products" -> {
                        var search by remember { mutableStateOf("") }
                        var filter by remember { mutableStateOf("All") }
                        LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) { items(listOf("All")+categories) { c -> FilterChip(selected=filter==c,onClick={filter=c},label={Text(c)}) } }
                        OutlinedTextField(search,{search=it},label={Text("Find a product")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                        TextButton(onClick={open("Products")},enabled=!busy){Text("Refresh")}
                        LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.weight(1f)) {
                            items(products.filter { (filter=="All" || it.optString("category")==filter) && (it.optString("name").contains(search,true) || it.optString("category").contains(search,true)) },key={it.getString("id")}) { p ->
                                Card(onClick={editing=p;duplicate=false;open("Edit")},enabled=!busy) { Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                    AsyncImage(model=imageAddress(p.optString("imageUrl")),contentDescription=null,modifier=Modifier.size(72.dp),contentScale=ContentScale.Crop)
                                    Column { Text(p.optString("name"),style=MaterialTheme.typography.titleMedium); Text("${p.optString("category")} • ${money(p.optDouble("price",0.0))}"); Text(if(p.optBoolean("hidden")) "Hidden" else if(p.isNull("inventoryQuantity")) "Made to order" else "Stock: ${p.optInt("inventoryQuantity")}") }
                                } }
                            }
                        }
                    }
                    "Edit" -> {
                        val p=editing
                        key(p?.optString("id"),duplicate) {
                            ProductEditor(p,busy,duplicate,onAiDraft={ uri, notes ->
                                try {
                                    if (!api.aiAvailable()) error("AI listing drafts are not enabled on the store server yet.")
                                    api.aiDraft(resolver, uri, notes)
                                } catch (e: SessionExpired) {
                                    expireSession()
                                    throw e
                                }
                            },onDuplicate={duplicate=true},onDelete={if(p!=null) perform {api.deleteProduct(p.getString("id"));products=api.products();editing=null;screen="Products";message="Product removed."}}) { fields,photo -> perform {
                                if(photo!=null) fields.put("imageUrl",api.upload(resolver,photo))
                                else if(duplicate && p!=null) p.optString("imageUrl").takeIf { it.isNotBlank() }?.let { fields.put("imageUrl",it) }
                                if(duplicate && p!=null) {
                                    p.optJSONArray("optionGroups")?.let{fields.put("optionGroups",it)}
                                    if(fields.optString("category")=="Stickers") {
                                        p.optJSONArray("stickerCategories")?.let{fields.put("stickerCategories",it)}
                                        if(p.has("stickerClean")) fields.put("stickerClean",p.optBoolean("stickerClean"))
                                    }
                                }
                                api.saveProduct(if(duplicate)null else p?.getString("id"),fields)
                                screen="Home"; editing=null; duplicate=false; message="Product saved to the website."
                            } }
                        }
                    }
                    "Sales" -> SalesScreen(orders,busy){open("Sales")}
                    "Specials" -> key(specialRules) {
                        SpecialsScreen(specialRules,busy,onSave={rules->perform{specialRules=api.saveSpecials(rules);message="Specials saved to the live store."}},onAnnouncement={open("Announcement")})
                    }
                    "OrderDetail" -> selectedOrder?.let { order ->
                        OrderEditor(order,busy,onRefreshEmail={perform {
                            val refreshed=api.orders();orders=refreshed
                            selectedOrder=refreshed.find{it.optString("id")==order.optString("id")}?:order
                        }}) { fields -> perform {
                            val saved=api.patchOrder(order.getString("id"),fields)
                            orders=orders.map { if(it.optString("id")==saved.optString("id"))saved else it }
                            if(fields.has("archivedAt")){selectedOrder=null;screen="Orders";message=if(isArchived(saved))"Order archived." else "Order restored."}
                            else {selectedOrder=saved;message=when {
                                fields.optString("status")=="shipped" -> "Shipment saved. Customer email is handled by the store."
                                fields.has("pickupReadyAt") -> "Pickup-ready status saved. Customer email is handled by the store."
                                else -> "Order updated."
                            }}
                        } }
                    }
                    "Orders" -> OrdersQueue(orders,busy,orderFilter,orderQuery,
                        onFilter={orderFilter=it},onQuery={orderQuery=it},
                        onRefresh={open("Orders")},onOpen={selectedOrder=it;open("OrderDetail")})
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
private fun DashboardTile(title:String, subtitle:String, icon:androidx.compose.ui.graphics.vector.ImageVector,busy:Boolean,modifier:Modifier,onClick:()->Unit) {
    Card(onClick=onClick,enabled=!busy,modifier=modifier.height(112.dp)) {
        Column(Modifier.fillMaxSize().padding(12.dp),verticalArrangement=Arrangement.Center) {
            Icon(icon,contentDescription=null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(28.dp))
            Text(title,style=MaterialTheme.typography.titleMedium)
            Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ProductEditor(p: JSONObject?,busy: Boolean,duplicate:Boolean,onAiDraft:suspend (Uri,String)->JSONObject,onDuplicate:()->Unit,onDelete:()->Unit,onSave:(JSONObject,Uri?)->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var aiBusy by remember { mutableStateOf(false) }
    var aiConfirm by remember { mutableStateOf(false) }
    var aiNotes by remember { mutableStateOf("") }
    var aiMessage by remember { mutableStateOf("") }
    var aiResult by remember { mutableStateOf<JSONObject?>(null) }
    var name by remember { mutableStateOf(p?.optString("name").orEmpty()+if(duplicate)" (copy)" else "") }
    var price by remember { mutableStateOf(p?.optDouble("price")?.toString().orEmpty()) }
    var category by remember { mutableStateOf(p?.optString("category")?:"Pens") }
    var quantity by remember { mutableStateOf(if(p==null||p.isNull("inventoryQuantity")) "" else p.optInt("inventoryQuantity").toString()) }
    var description by remember { mutableStateOf(p?.optString("description").orEmpty()) }
    var tagline by remember { mutableStateOf(p?.optString("tagline").orEmpty()) }
    var hidden by remember { mutableStateOf(!duplicate && (p?.optBoolean("hidden")?:false)) }
    var featured by remember { mutableStateOf(p?.optBoolean("featured")?:false) }
    var photo by remember { mutableStateOf<Uri?>(null) }; var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var confirm by remember { mutableStateOf(false) }; var menu by remember { mutableStateOf(false) }; var photoError by remember { mutableStateOf("") }
    val pick=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){ if(it!=null)photo=it }
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()){ if(it)photo=cameraUri }
    fun takePhoto(){
        try {
            photoError=""
            val dir=File(context.cacheDir,"camera").apply{mkdirs()}
            val file=File.createTempFile("product-",".jpg",dir)
            cameraUri=FileProvider.getUriForFile(context,"${context.packageName}.photos",file)
            camera.launch(cameraUri!!)
        } catch(e:Exception){photoError="Could not open camera. Choose a photo instead."}
    }
    val cameraPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(granted)takePhoto() else photoError="Camera permission denied. You can still choose a photo."
    }
    var deleteConfirm by remember { mutableStateOf(false) }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken=result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if(!spoken.isNullOrBlank()) description=spoken
    }
    val hasOptions = (p?.optJSONArray("optionGroups")?.length() ?: 0) > 0
    val valid=name.isNotBlank()&&name.length<=120&&validProductPrice(price,category,hasOptions)&&(quantity.isBlank()||quantity.toIntOrNull()?.let{it in 0..1000000}==true)&&(photo!=null || (p!=null && (!duplicate || p.optString("imageUrl").isNotBlank())))
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(if(duplicate)"Duplicate product" else if(p==null)"Add a product" else "Edit product",style=MaterialTheme.typography.headlineMedium)
        AsyncImage(model=photo?:imageAddress(p?.optString("imageUrl").orEmpty()),contentDescription="Product photo preview",modifier=Modifier.fillMaxWidth().height(180.dp),contentScale=ContentScale.Fit)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={
                if(androidx.core.content.ContextCompat.checkSelfPermission(context,android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED)takePhoto()
                else cameraPermission.launch(android.Manifest.permission.CAMERA)
            },enabled=!busy&&android.content.Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).resolveActivity(context.packageManager)!=null){Text("Take photo")}
            OutlinedButton(onClick={pick.launch("image/*")},enabled=!busy){Text("Choose photo")}
        }
        if(photoError.isNotBlank()) Text(photoError)
        if(photo!=null) {
            OutlinedButton(onClick={aiConfirm=true},enabled=!busy&&!aiBusy,modifier=Modifier.fillMaxWidth()){Text(if(aiBusy)"Creating draft…" else "✨ Suggest listing from photo")}
            if(aiBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(aiMessage.isNotBlank()) Text(aiMessage,style=MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(name,{name=it},label={Text("Product name")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
        OutlinedTextField(price,{price=it},label={Text("Price ($)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),modifier=Modifier.fillMaxWidth(),enabled=!busy)
        if (category == "Canvas" && !hasOptions) {
            Text("The store sets a $35 base price for default canvas sizes. Enter 35, then edit the listing to change it.")
        } else if (price.isNotBlank() && !validProductPrice(price,category,hasOptions)) {
            Text("Enter $0.01 to $100,000 with at most two decimal places.")
        }
        Box { OutlinedButton(onClick={menu=true},enabled=!busy){Text("Category: $category ▾")}; DropdownMenu(menu,{menu=false}) {categories.forEach { c -> DropdownMenuItem(text={Text(c)},onClick={category=c;menu=false}) } } }
        OutlinedTextField(quantity,{quantity=it},label={Text("Stock quantity (blank = made to order)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),modifier=Modifier.fillMaxWidth(),enabled=!busy)
        OutlinedTextField(tagline,{tagline=it},label={Text("Short tagline (optional)")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
        OutlinedTextField(description,{description=it},label={Text("Description")},modifier=Modifier.fillMaxWidth(),enabled=!busy,minLines=3)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick={
                try { voice.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,"Describe your product")) }
                catch(e:Exception){photoError="Voice typing is not available on this device."}
            },enabled=!busy){Text("Dictate description")}
            OutlinedButton(onClick={if(description.isBlank())description=name.trim(); if(tagline.isBlank())tagline=category},enabled=!busy&&name.isNotBlank()){Text("Fill draft")}
        }
        Text("Fill draft uses your text, not AI photo analysis.",style=MaterialTheme.typography.bodySmall)
        if(p!=null && !duplicate) {
            OutlinedButton(onClick=onDuplicate,enabled=!busy){Text("Duplicate listing")}
            TextButton(onClick={deleteConfirm=true},enabled=!busy){Text("Delete product",color=MaterialTheme.colorScheme.error)}
            Row { Switch(hidden,{hidden=it},enabled=!busy); Text("Hide from website",Modifier.padding(12.dp)) }
            Row { Switch(featured,{featured=it},enabled=!busy); Text("Feature on homepage",Modifier.padding(12.dp)) }
        } else Text("New products are published visibly. You can hide or feature them afterward.",style=MaterialTheme.typography.bodySmall)
        Button(onClick={confirm=true},enabled=!busy&&!aiBusy&&valid,modifier=Modifier.fillMaxWidth().height(56.dp)){Text("Review & save")}
        if(!valid) Text("Add a name, valid price, quantity if needed, and a photo for new products.",style=MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(20.dp))
    }
    if(aiConfirm) AlertDialog(onDismissRequest={aiConfirm=false},title={Text("Create an AI listing draft?")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text("A smaller copy of the product photo and notes will be sent to Google Gemini. Google may use free-tier submissions to improve its products. Use only nonconfidential product photos, never customer photos or personal information. Your original photo is unchanged.");OutlinedTextField(aiNotes,{if(it.length<=500)aiNotes=it},label={Text("Optional product details")})}},confirmButton={TextButton(onClick={
        aiConfirm=false
        val selected=photo
        if(selected!=null){aiBusy=true;aiMessage="";scope.launch{
            try { aiResult=onAiDraft(selected,aiNotes) }
            catch(e:CancellationException){throw e}
            catch(e:Exception){aiMessage=e.message?:"Could not generate a draft."}
            finally{aiBusy=false}
        }}
    }){Text("Generate draft")}},dismissButton={TextButton(onClick={aiConfirm=false}){Text("Cancel")}})
    aiResult?.let{draft->AlertDialog(onDismissRequest={aiResult=null},title={Text("Review suggested listing")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){Text(draft.optString("name"),style=MaterialTheme.typography.titleMedium);Text(draft.optString("category"));Text(draft.optString("tagline"));Text(draft.optString("description"));Text("Applying replaces these four draft fields only. Price and stock remain yours to set.")}},confirmButton={TextButton(onClick={
        name=draft.optString("name").take(120);category=draft.optString("category").takeIf{it in categories}?:category;tagline=draft.optString("tagline");description=draft.optString("description");aiResult=null
    }){Text("Apply draft")}},dismissButton={TextButton(onClick={aiResult=null}){Text("Discard")}})}
    if(deleteConfirm) AlertDialog(onDismissRequest={deleteConfirm=false},title={Text("Permanently delete product?")},text={Text("This removes the listing from the live store. Use Hide instead if you may want it back.")},confirmButton={TextButton(onClick={deleteConfirm=false;onDelete()}){Text("Delete",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={deleteConfirm=false}){Text("Cancel")}})
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Save to live store?")},text={Text("$name\n$category • ${money(price.toDoubleOrNull()?:0.0)}\n${if(hidden && !duplicate)"Hidden" else "Visible to customers"}\n${description.take(200)}")},confirmButton={TextButton(onClick={confirm=false;val fields=JSONObject().put("name",name.trim()).put("price",price.toDouble()).put("category",category).apply { setInventory(if (duplicate) null else p, quantity) }.put("tagline",tagline).put("description",description); if(p!=null && !duplicate) fields.put("hidden",hidden).put("featured",featured) else fields.put("art",when(category){"Pens"->"pen";"Stickers"->"sticker";"Car Freshies"->"freshie";else->"pack"});onSave(fields,photo)}){Text("Confirm save")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
}
