package com.inkcredible.manager

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream

/** A separate bounded analysis image; never overwrites the source or listing upload. */
internal fun prepareAnalysisPhoto(resolver:ContentResolver,uri:Uri):String {
    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,bounds)}
    require(bounds.outWidth>0&&bounds.outHeight>0){"Choose a readable product photo."}
    var sample=1
    while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1024)sample*=2
    val bitmap=resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("Could not read photo.")
    try{
        val out=ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.JPEG,85,out)){"Could not prepare analysis photo."}
        val bytes=out.toByteArray()
        require(bytes.size<=1024*1024){"Analysis photo is too large."}
        return Base64.encodeToString(bytes,Base64.NO_WRAP)
    }finally{bitmap.recycle()}
}
