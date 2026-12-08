package com.inkcredible.manager

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores only an expiring server token. Every decrypt requires strong biometric authentication. */
class SessionVault(private val activity:FragmentActivity) {
    private val prefs=activity.getSharedPreferences("biometric_session",Context.MODE_PRIVATE)
    private val alias="inkcredible_session_key_v1"
    private fun store()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    fun available()=BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)==BiometricManager.BIOMETRIC_SUCCESS
    fun hasSession()=prefs.contains("token") && prefs.getLong("expires",0L)>System.currentTimeMillis()
    fun clear(){prefs.edit().clear().apply();runCatching{store().deleteEntry(alias)}}
    private fun newKey():SecretKey {
        val b=KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true)
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.R)b.setUserAuthenticationParameters(0,KeyProperties.AUTH_BIOMETRIC_STRONG)
        else { @Suppress("DEPRECATION") b.setUserAuthenticationValidityDurationSeconds(-1) }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{init(b.build())}.generateKey()
    }
    private fun prompt(cipher:Cipher,title:String,done:(Cipher)->Unit,fail:(String)->Unit){
        val p=BiometricPrompt(activity,ContextCompat.getMainExecutor(activity),object:BiometricPrompt.AuthenticationCallback(){
            override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){try{done(result.cryptoObject?.cipher?:error("Authentication unavailable"))}catch(e:Exception){clear();fail("Saved login is unavailable. Sign in again.")}}
            override fun onAuthenticationError(errorCode:Int,errString:CharSequence){fail(errString.toString())}
        })
        p.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).setNegativeButtonText("Cancel").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).build(),BiometricPrompt.CryptoObject(cipher))
    }
    fun save(token:String,done:()->Unit,fail:(String)->Unit){
        try {
            require(available());clear()
            val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,newKey())
            prompt(c,"Enable secure fingerprint login",{authenticated->
                val data=authenticated.doFinal(token.toByteArray(Charsets.UTF_8))
                prefs.edit().putString("token",Base64.encodeToString(data,Base64.NO_WRAP)).putString("iv",Base64.encodeToString(authenticated.iv,Base64.NO_WRAP)).putLong("expires",System.currentTimeMillis()+12*60*60*1000L).apply()
                done()
            },fail)
        }catch(e:Exception){clear();fail("Fingerprint setup unavailable. Use your password.")}
    }
    fun unlock(done:(String)->Unit,fail:(String)->Unit){
        try {
            require(hasSession()&&available())
            val key=store().getKey(alias,null) as SecretKey
            val c=Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,Base64.decode(prefs.getString("iv",null),Base64.NO_WRAP)))
            prompt(c,"Unlock Inkcredible",{authenticated->
                val plain=authenticated.doFinal(Base64.decode(prefs.getString("token",null),Base64.NO_WRAP))
                try{done(String(plain,Charsets.UTF_8))}finally{plain.fill(0)}
            },fail)
        }catch(e:Exception){clear();fail("Saved login expired or changed. Sign in again.")}
    }
}
