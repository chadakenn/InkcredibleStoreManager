package com.inkcredible.manager

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.net.Uri
import java.io.ByteArrayOutputStream

internal fun preparePhoto(resolver:ContentResolver,uri:Uri):ByteArray {
    val limit=StoreApi.MAX_PHOTO
    val original=resolver.openInputStream(uri)?.use{input->
        val out=ByteArrayOutputStream();val buffer=ByteArray(8192)
        while(true){val n=input.read(buffer);if(n<0)break;if(out.size()+n>limit)return@use null;out.write(buffer,0,n)}
        out.toByteArray()
    }
    if(original!=null && original.isNotEmpty()) {
        val jpeg=original.size>=3 && original[0]==0xff.toByte() && original[1]==0xd8.toByte() && original[2]==0xff.toByte()
        val png=original.size>=8 && original.copyOfRange(0,8).contentEquals(byteArrayOf(0x89.toByte(),80,78,71,13,10,26,10))
        val webp=original.size>=12 && String(original,0,4,Charsets.US_ASCII)=="RIFF" && String(original,8,4,Charsets.US_ASCII)=="WEBP"
        val gif=original.size>=6 && String(original,0,6,Charsets.US_ASCII) in listOf("GIF87a","GIF89a")
        if(jpeg||png||webp||gif)return original
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) throw IllegalArgumentException("Choose a supported image under 8 MB on this Android version.")
    val source=ImageDecoder.createSource(resolver,uri)
    val bitmap=ImageDecoder.decodeBitmap(source){decoder,info,_ ->
        require(!info.isAnimated){"Choose an animated image smaller than 8 MB."}
        val size=info.size;val scale=minOf(1.0,1600.0/maxOf(size.width,size.height))
        decoder.setTargetSize(maxOf(1,(size.width*scale).toInt()),maxOf(1,(size.height*scale).toInt()))
        decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
    }
    try {
        val out=ByteArrayOutputStream()
        check(bitmap.compress(Bitmap.CompressFormat.PNG,100,out)){"Could not prepare photo."}
        if(out.size()<=limit)return out.toByteArray()
        if(bitmap.hasAlpha())error("Transparent image is still too large. Choose a smaller one to preserve transparency.")
        out.reset();check(bitmap.compress(Bitmap.CompressFormat.JPEG,90,out)){"Could not prepare photo."}
        require(out.size()<=limit){"Photo is still too large."}
        return out.toByteArray()
    }finally{bitmap.recycle()}
}
