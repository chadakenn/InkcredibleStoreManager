package com.inkcredible.manager

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class AppUpdate(val versionCode:Int,val versionName:String,val sha256:String,val sizeBytes:Long,val notes:String) {
    fun validate(){
        require(versionCode>0&&versionName.matches(Regex("[0-9]+[.][0-9]+[.][0-9]+(-[a-z0-9.]+)?"))&&sha256.matches(Regex("[a-f0-9]{64}"))&&sizeBytes in 1L..104857600L){"Invalid release information."}
    }
}
@Suppress("DEPRECATION")
private fun verifyApk(context:Context,file:File,version:Int){
    val pm=context.packageManager
    val flags=if(Build.VERSION.SDK_INT>=28)PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    val installed=pm.getPackageInfo(context.packageName,flags)
    val archive=pm.getPackageArchiveInfo(file.absolutePath,flags)?:error("Unreadable APK.")
    check(archive.packageName==context.packageName){"Wrong application package."}
    val code=if(Build.VERSION.SDK_INT>=28)archive.longVersionCode else archive.versionCode.toLong()
    check(code==version.toLong()&&code>BuildConfig.VERSION_CODE){"Wrong release version."}
    val before=if(Build.VERSION.SDK_INT>=28)installed.signingInfo?.apkContentsSigners else installed.signatures
    val after=if(Build.VERSION.SDK_INT>=28)archive.signingInfo?.apkContentsSigners else archive.signatures
    check(!before.isNullOrEmpty()&&!after.isNullOrEmpty()&&before.toSet()==after.toSet()){"Signing certificate mismatch. Do not install this update."}
}
@Composable
fun UpdateDialog(api:StoreApi,initialUpdate:AppUpdate?=null,onSessionExpired:()->Unit,onClose:()->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var update by remember{mutableStateOf(initialUpdate)}
    var busy by remember{mutableStateOf(false)}
    var status by remember{mutableStateOf(initialUpdate?.let{"Version "+it.versionName+" is ready to install."}?:"Checking for updates…")}
    var verifiedFile by remember{mutableStateOf<File?>(null)}
    fun checkUpdate(){
        if(busy)return
        busy=true;verifiedFile=null;update=null
        scope.launch{try{
            val m=api.appUpdate()
            update=m?.takeIf{it.versionCode>BuildConfig.VERSION_CODE}
            status=if(m==null)"No published release available." else if(update==null)"You have the latest version." else "Version ${m.versionName} is available."
        }catch(e:CancellationException){throw e}catch(e:SessionExpired){onSessionExpired()}catch(e:Exception){status=e.message?:"Could not check for updates."}finally{busy=false}}
    }
    LaunchedEffect(Unit){if(initialUpdate==null)checkUpdate()}
    fun install(file:File){
        try{
            if(!context.packageManager.canRequestPackageInstalls()){
                status="Allow installation from Inkcredible Manager, then return and tap Install."
                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+context.packageName)))
                return
            }
            val uri=FileProvider.getUriForFile(context,context.packageName+".photos",file)
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }catch(e:Exception){status=e.message?:"Could not open Android installer."}
    }
    AlertDialog(onDismissRequest={if(!busy)onClose()},title={Text(if(update!=null)"New update available" else "App updates")},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Installed: "+BuildConfig.VERSION_NAME)
        Text(status)
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        update?.let{m->
            if(m.notes.isNotBlank())Text(m.notes)
            Text("Download: %.1f MB".format(m.sizeBytes/1048576.0))
            Text("Updates are checked against the installed app's signing certificate before Android installation.",style=MaterialTheme.typography.bodySmall)
            Button(enabled=!busy,onClick={
                val existing=verifiedFile
                if(existing!=null){install(existing)}else{
                    busy=true;status="Downloading and verifying…"
                    scope.launch{try{
                        val file=api.downloadUpdate(m,File(context.cacheDir,"updates"))
                        withContext(Dispatchers.IO){try{verifyApk(context,file,m.versionCode)}catch(e:Exception){file.delete();throw e}}
                        verifiedFile=file;status="Verified. Confirm installation in Android."
                        install(file)
                    }catch(e:CancellationException){throw e}catch(e:SessionExpired){onSessionExpired()}catch(e:Exception){status=e.message?:"Update failed."}finally{busy=false}}
                }
            },modifier=Modifier.fillMaxWidth()){Text(if(verifiedFile!=null)"Install verified update" else "Update now")}
        }
    }},confirmButton={TextButton(onClick=onClose,enabled=!busy){Text(if(update!=null)"Later" else "Close")}},dismissButton={TextButton(onClick={checkUpdate()},enabled=!busy){Text("Check again")}})
}
