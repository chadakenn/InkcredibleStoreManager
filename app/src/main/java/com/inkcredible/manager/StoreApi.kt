package com.inkcredible.manager

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

class StoreApi {
    companion object { const val BASE = "https://inkcredible.kennedyshome.com"; const val MAX_PHOTO = 8 * 1024 * 1024 }
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).callTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).build()
    @Volatile private var token: String? = null
    fun logout() { token = null }
    fun sessionToken():String? = token
    suspend fun resume(saved:String):String { token=saved; try { return request("GET","/api/admin/session").getJSONObject("user").getString("displayName") } catch(e:Exception){logout();throw e} }
    suspend fun login(username: String, password: String): String {
        val response = request("POST", "/api/admin/login", JSONObject().put("username", username.trim()).put("password", password), auth = false)
        token = response.getString("token").also { require(it.isNotBlank()) }
        return response.getJSONObject("user").optString("displayName", username)
    }
    suspend fun aiAvailable():Boolean = request("GET","/api/admin/listing-draft").optBoolean("enabled")
    suspend fun aiDraft(resolver:ContentResolver,uri:Uri,notes:String):JSONObject {
        val image=withContext(Dispatchers.IO){prepareAnalysisPhoto(resolver,uri)}
        return request("POST","/api/admin/listing-draft",JSONObject().put("imageBase64",image).put("notes",notes.take(500))).getJSONObject("draft")
    }
    suspend fun products() = request("GET", "/api/catalog?includeHidden=1").getJSONArray("products").objects()
    suspend fun orders() = request("GET", "/api/orders").getJSONArray("orders").objects()
    suspend fun saveProduct(id: String?, fields: JSONObject): JSONObject = request(if (id == null) "POST" else "PATCH", if (id == null) "/api/catalog/products" else "/api/catalog/products/${Uri.encode(id)}", fields).getJSONObject("product")
    suspend fun patchOrder(id: String, fields: JSONObject) = request("PATCH", "/api/orders/${Uri.encode(id)}", fields).getJSONObject("order")
    suspend fun deleteProduct(id: String) { request("DELETE", "/api/catalog/products/${Uri.encode(id)}") }
    suspend fun notificationAvailable():Boolean = request("GET","/api/admin/mobile-notifications").optBoolean("enabled")
    suspend fun registerNotifications(deviceId:String,pushToken:String) { request("POST","/api/admin/mobile-notifications",JSONObject().put("deviceId",deviceId).put("token",pushToken)) }
    suspend fun unregisterNotifications(deviceId:String) { request("DELETE","/api/admin/mobile-notifications/"+Uri.encode(deviceId)) }
    suspend fun specials(): List<JSONObject> {
        val settings=request("GET","/api/store-settings").getJSONObject("settings")
        return settings.optJSONArray("bundles")?.objects()?:error("Specials are not available on the store server yet.")
    }
    suspend fun saveSpecials(rules:JSONArray):List<JSONObject> = request("PATCH","/api/admin/store-settings",JSONObject().put("bundles",rules)).getJSONObject("settings").getJSONArray("bundles").objects()
    suspend fun announcement(): JSONObject = request("GET", "/api/store-settings").getJSONObject("settings").getJSONObject("announcement")
    suspend fun saveAnnouncement(enabled: Boolean, message: String) = request("PATCH", "/api/admin/store-settings", JSONObject().put("announcement", JSONObject().put("enabled", enabled).put("message", message)))
    suspend fun upload(resolver: ContentResolver, uri: Uri): String = withContext(Dispatchers.IO) {
        val bytes = preparePhoto(resolver, uri)
        val mime = when {
            bytes.size >= 3 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte() -> "image/jpeg"
            bytes.size >= 8 && bytes.copyOfRange(0,8).contentEquals(byteArrayOf(0x89.toByte(),80,78,71,13,10,26,10)) -> "image/png"
            bytes.size >= 12 && String(bytes,0,4,Charsets.US_ASCII)=="RIFF" && String(bytes,8,4,Charsets.US_ASCII)=="WEBP" -> "image/webp"
            bytes.size >= 6 && String(bytes,0,6,Charsets.US_ASCII) in listOf("GIF87a","GIF89a") -> "image/gif"
            else -> error("Choose a JPEG, PNG, WebP or GIF photo.")
        }
        val ext = mime.substringAfter('/').replace("jpeg","jpg")
        val body = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("file", "product.$ext", bytes.toRequestBody(mime.toMediaType())).build()
        execute("POST", "/api/uploads/products", body, true).getString("url")
    }
    private suspend fun request(method: String, path: String, data: JSONObject? = null, auth: Boolean = true) = withContext(Dispatchers.IO) {
        execute(method, path, data?.toString()?.toRequestBody("application/json".toMediaType()), auth)
    }
    private fun execute(method: String, path: String, body: RequestBody?, auth: Boolean): JSONObject {
        val url = BASE.toHttpUrl().resolve(path) ?: error("Invalid address")
        require(url.scheme == "https" && url.host == BASE.toHttpUrl().host)
        val builder = Request.Builder().url(url).header("Accept","application/json").method(method,body)
        if (auth) builder.header("Authorization", "Bearer ${token ?: error("Sign in again.")}")
        client.newCall(builder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrNull()
            if (response.code == 401 && auth) { logout(); throw SessionExpired() }
            if (!response.isSuccessful) throw IllegalStateException(json?.optString("error")?.takeIf { it.isNotBlank() }?.replace('_',' ') ?: "Store request failed (${response.code})")
            return json ?: if (response.code == 204) JSONObject() else error("The store did not return valid data.")
        }
    }
}
class SessionExpired : Exception("Your session expired. Sign in again.")
fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
