package com.viethanh.backend.account;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
/** Salted, versioned password hashes. Plain values are accepted only during legacy migration. */
public final class Passwords {
    private Passwords() {}
    public static String hash(String value) {
        try {
            byte[] salt = new byte[16]; new SecureRandom().nextBytes(salt);
            return "pbkdf2$210000$"+Base64.getEncoder().encodeToString(salt)+"$"+
                Base64.getEncoder().encodeToString(derive(value,salt,210000));
        } catch (Exception e) { throw new IllegalStateException("Không thể bảo vệ mật khẩu",e); }
    }
    private static byte[] derive(String value,byte[] salt,int rounds) throws Exception {
        PBEKeySpec spec=new PBEKeySpec(value.toCharArray(),salt,rounds,256);
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
        finally { spec.clearPassword(); }
    }
    public static boolean verify(String value,String encoded) {
        if(value==null||encoded==null) return false;
        try {
            if(!encoded.startsWith("pbkdf2$")) return MessageDigest.isEqual(value.getBytes(java.nio.charset.StandardCharsets.UTF_8),encoded.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String[] parts=encoded.split("\\$"); int rounds=Integer.parseInt(parts[1]);
            if(parts.length!=4||rounds<100000||rounds>1000000) return false;
            return MessageDigest.isEqual(derive(value,Base64.getDecoder().decode(parts[2]),rounds),Base64.getDecoder().decode(parts[3]));
        } catch(Exception e) { return false; }
    }
}
