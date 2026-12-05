package com.example.projectcuoikiltdd.utils;
import android.content.Context;
import android.content.SharedPreferences;
import com.example.projectcuoikiltdd.data.entity.NguoiDung;
import com.example.projectcuoikiltdd.data.firebase.FirebaseGateway;
public class UserSession {
    private static UserSession instance;
    private final SharedPreferences prefs;
    private final FirebaseGateway firebase;
    private int userId;
    private String name, email;
    private UserSession(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences("user_session", Context.MODE_PRIVATE);
        firebase = new FirebaseGateway(context);
        userId = prefs.getInt("user_id", 0); name = prefs.getString("user_name", "Khách"); email = prefs.getString("user_email", "");
        if (!prefs.getBoolean("firebase_session", false)) firebase.signOut();
    }
    public static synchronized UserSession getInstance(Context context) { if (instance == null) instance = new UserSession(context); return instance; }
    public synchronized int getCurrentUserId(Context context) { return userId; }
    public synchronized String getUserName() { return name; }
    public synchronized String getUserEmail() { return email; }
    public synchronized boolean isLoggedIn() { return userId > 0; }
    public void saveUser(Context context, NguoiDung user) { saveUser(context, user, true); }
    public synchronized void saveUser(Context context, NguoiDung user, boolean remember) {
        if (user == null || user.getIdNguoiDung() <= 0) return;
        boolean firebaseSession = user.getFirebaseUid() != null;
        if (!firebaseSession) firebase.signOut();
        userId = user.getIdNguoiDung(); name = user.getHoTen(); email = user.getEmail();
        SharedPreferences.Editor edit = prefs.edit().clear();
        if (remember) edit.putInt("user_id", userId).putString("user_name", name).putString("user_email", email)
                .putBoolean("firebase_session", firebaseSession);
        edit.apply();
    }

    public synchronized void refreshUser(NguoiDung user) {
        if(user==null||user.getIdNguoiDung()!=userId)return;
        name=user.getHoTen();email=user.getEmail();
        if(prefs.contains("user_id"))prefs.edit().putString("user_name",name).putString("user_email",email).apply();
    }
    public synchronized void logout() {
        firebase.signOut();
        userId = 0;
        name = "Khách";
        email = "";
        prefs.edit().clear().apply();
    }
}
