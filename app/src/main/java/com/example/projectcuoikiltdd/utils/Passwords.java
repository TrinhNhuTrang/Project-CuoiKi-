package com.example.projectcuoikiltdd.utils;
import java.security.MessageDigest;
import java.security.SecureRandom;
import android.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
/** Salted, versioned password hashes. Plain values are accepted only during legacy migration. */
public final class Passwords {
    private Passwords() {}
    public static String hash(String value) {
        try {
            byte[] salt = new byte[16]; new SecureRandom().nextBytes(salt);
            return "pbkdf2$210000$"+Base64.encodeToString(salt,Base64.NO_WRAP)+"$"+
                Base64.encodeToString(derive(value,salt,210000),Base64.NO_WRAP);
        } catch (Exception e) { throw new IllegalStateException("Không thể bảo vệ mật khẩu",e); }
    }
    private static byte[] derive(String value,byte[] salt,int rounds) throws Exception {
        PBEKeySpec spec=new PBEKeySpec(value.toCharArray(),salt,rounds,256);

        try {
            try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
            catch(java.security.NoSuchAlgorithmException olderAndroid) {
                javax.crypto.Mac mac=javax.crypto.Mac.getInstance("HmacSHA256");
                mac.init(new javax.crypto.spec.SecretKeySpec(value.getBytes(java.nio.charset.StandardCharsets.UTF_8),"HmacSHA256"));
                byte[] input=java.util.Arrays.copyOf(salt,salt.length+4);input[input.length-1]=1;
                byte[] u=mac.doFinal(input),result=u.clone();
                for(int i=1;i<rounds;i++){u=mac.doFinal(u);for(int j=0;j<result.length;j++)result[j]^=u[j];}
                return result;
            }
        }
        finally { spec.clearPassword(); }
    }
    public static boolean verify(String value,String encoded) {
        if(value==null||encoded==null) return false;
        try {
            if(!encoded.startsWith("pbkdf2$")) return MessageDigest.isEqual(value.getBytes(java.nio.charset.StandardCharsets.UTF_8),encoded.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String[] parts=encoded.split("\\$"); int rounds=Integer.parseInt(parts[1]);
            if(parts.length!=4||rounds<100000||rounds>1000000) return false;
            return MessageDigest.isEqual(derive(value,Base64.decode(parts[2],Base64.NO_WRAP),rounds),Base64.decode(parts[3],Base64.NO_WRAP));
        } catch(Exception e) { return false; }
    }
}
