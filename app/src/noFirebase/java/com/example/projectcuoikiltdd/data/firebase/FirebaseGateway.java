package com.example.projectcuoikiltdd.data.firebase;

import android.content.Context;

import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.utils.UiText;

public final class FirebaseGateway {
    private final Context context;

    public FirebaseGateway(Context context) {
        this.context = UiText.localizedContext(context.getApplicationContext());
    }

    public boolean isAvailable() { return false; }
    public void signOut() {}
    public FirebaseProfile signIn(String email, String password) { throw unavailable(); }
    public void register(String email, String password, String name, String phone) { throw unavailable(); }
    public void resetPassword(String email) { throw unavailable(); }
    public void confirmPasswordReset(String email, String link, String password) { throw unavailable(); }
    public void saveProfile(String uid, String name, String phone) { throw unavailable(); }

    private IllegalStateException unavailable() {
        return new IllegalStateException(context.getString(R.string.firebase_unavailable));
    }
}
