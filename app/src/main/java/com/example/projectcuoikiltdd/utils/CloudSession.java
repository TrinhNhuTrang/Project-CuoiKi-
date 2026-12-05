package com.example.projectcuoikiltdd.utils;
import android.content.Context;
import android.security.keystore.*;
import com.example.projectcuoikiltdd.BuildConfig;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
public final class CloudSession {
    private static javax.crypto.SecretKey key()throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(!store.containsAlias("viethanh_cloud")){
            KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder("viethanh_cloud",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());g.generateKey();
        }return (javax.crypto.SecretKey)store.getKey("viethanh_cloud",null);
    }
    public static void save(Context c,int owner,String token,String remote)throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        String value=android.util.Base64.encodeToString(cipher.getIV(),2)+":"+android.util.Base64.encodeToString(cipher.doFinal(token.getBytes(java.nio.charset.StandardCharsets.UTF_8)),2);
        c.getSharedPreferences("cloud_"+owner,0).edit().putString("token",value).putString("id",remote)
                .putString("endpoint", BuildConfig.API_BASE_URL).apply();
    }
    public static String token(Context c,int owner){
        var prefs = c.getSharedPreferences("cloud_" + owner, 0);
        String endpoint = prefs.getString("endpoint", "http://10.0.2.2:8080");
        if (!BuildConfig.API_BASE_URL.equals(endpoint)) return "";
        String raw=prefs.getString("token","");if(raw.isEmpty())return "";
        try{String[] p=raw.split(":");Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,android.util.Base64.decode(p[0],2)));return new String(cipher.doFinal(android.util.Base64.decode(p[1],2)),java.nio.charset.StandardCharsets.UTF_8);}
        catch(Exception e){clear(c,owner);return "";}
    }
    public static void clear(Context c,int owner){c.getSharedPreferences("cloud_"+owner,0).edit().clear().apply();}
}
