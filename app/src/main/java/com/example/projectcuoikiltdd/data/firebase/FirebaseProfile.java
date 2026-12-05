package com.example.projectcuoikiltdd.data.firebase;

import java.util.Locale;

public final class FirebaseProfile {
    public final String uid;
    public final String email;
    public final String name;
    public final String phone;

    public FirebaseProfile(String uid, String email, String name, String phone) {
        this.uid = uid;
        this.email = email.trim().toLowerCase(Locale.ROOT);
        this.name = name;
        this.phone = phone;
    }

    public static boolean validName(String name) {
        return name != null && name.trim().length() >= 2 && name.length() <= 100;
    }

    public static boolean validPhone(String phone) {
        return phone != null && (phone.isEmpty() || phone.matches("[+0-9 ()-]{8,20}"));
    }
}
