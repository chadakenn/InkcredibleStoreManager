package com.inkcredible.manager

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import java.util.UUID

class OrderPush(context:Context) {
    private val app=context.applicationContext
    private val prefs=app.getSharedPreferences("order_alerts",Context.MODE_PRIVATE)
    fun configured()=FirebaseApp.getApps(app).isNotEmpty()
    fun enabled()=prefs.getBoolean("enabled",false)
    fun deviceId():String=prefs.getString("device",null)?:UUID.randomUUID().toString().also{prefs.edit().putString("device",it).commit()}
    fun permissionGranted()=(Build.VERSION.SDK_INT<33||ContextCompat.checkSelfPermission(app,Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)&&NotificationManagerCompat.from(app).areNotificationsEnabled()
    fun channel(){
        app.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("paid_orders","New paid orders",NotificationManager.IMPORTANCE_DEFAULT))
    }
    suspend fun register(api:StoreApi){
        check(configured()){"Firebase is not configured."}
        check(permissionGranted()){"Allow Android notifications first."}
        channel()
        val messaging=FirebaseMessaging.getInstance()
        val token=suspendCancellableCoroutine<String>{ c->messaging.token.addOnCompleteListener{t->if(c.isActive){if(t.isSuccessful)c.resume(t.result) else c.resumeWithException(t.exception?:IllegalStateException("Could not register this device."))}}}
        api.registerNotifications(deviceId(),token)
        prefs.edit().putBoolean("enabled",true).apply()
        messaging.isAutoInitEnabled=true
    }
    fun disableLocal(){
        prefs.edit().putBoolean("enabled",false).apply()
        if(configured())FirebaseMessaging.getInstance().isAutoInitEnabled=false
        NotificationManagerCompat.from(app).cancelAll()
    }
    fun acceptEvent(id:String):Boolean{
        if(!enabled()||!permissionGranted()||!id.matches(Regex("[a-f0-9]{24}")))return false
        val seen=prefs.getString("seen","").orEmpty().split(',').filter{it.isNotBlank()}
        if(id in seen)return false
        prefs.edit().putString("seen",(seen+id).takeLast(200).joinToString(",")).apply()
        return true
    }
}
class OrderMessagingService:FirebaseMessagingService(){
    override fun onMessageReceived(message:RemoteMessage){
        if(message.data["type"]!="new_paid_order")return
        val push=OrderPush(this)
        val event=message.data["eventId"]?:return
        if(!push.acceptEvent(event))return
        push.channel()
        val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification=NotificationCompat.Builder(this,"paid_orders").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Inkcredible: New paid order").setContentText("Open Store Manager to view the order.").setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(open).build()
        if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(this,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return
        NotificationManagerCompat.from(this).notify(event.hashCode(),notification)
    }
}
