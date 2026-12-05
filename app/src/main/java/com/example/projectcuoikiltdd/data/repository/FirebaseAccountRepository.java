package com.example.projectcuoikiltdd.data.repository;

import android.content.Context;

import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.NguoiDung;
import com.example.projectcuoikiltdd.data.firebase.FirebaseGateway;
import com.example.projectcuoikiltdd.data.firebase.FirebaseProfile;
import com.example.projectcuoikiltdd.utils.UiText;
import com.example.projectcuoikiltdd.utils.UserSession;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class FirebaseAccountRepository {
    private static final ExecutorService AUTH_EXECUTOR = Executors.newSingleThreadExecutor();
    private final Context context;
    private final AppDatabase database;
    private final FirebaseGateway firebase;

    public interface Callback {
        void onSuccess();
        void onError(String message);
    }

    public FirebaseAccountRepository(Context context) {
        this.context = UiText.localizedContext(context.getApplicationContext());
        database = AppDatabase.getDatabase(context);
        firebase = new FirebaseGateway(context);
    }

    public void signIn(String email, String password, NguoiDungRepository.AuthCallback callback) {
        AUTH_EXECUTOR.execute(() -> {
            try {
                NguoiDung user = saveLocalProfile(context, database, firebase.signIn(email, password));
                callback.onSuccess(user);
            } catch (Exception failure) {
                firebase.signOut();
                callback.onError(message(failure));
            }
        });
    }

    public void register(String email, String password, String name, String phone, Callback callback) {
        AUTH_EXECUTOR.execute(() -> {
            try {
                if (database.nguoiDungDao().getByEmail(email) != null) throw conflict(context);
                firebase.register(email, password, name, phone);
            } catch (Exception failure) {
                callback.onError(message(failure));
                return;
            } finally {
                firebase.signOut();
            }
            callback.onSuccess();
        });
    }

    public void resetPassword(String email, Callback callback) {
        AUTH_EXECUTOR.execute(() -> {
            try {
                firebase.resetPassword(email);
                callback.onSuccess();
            } catch (Exception failure) {
                callback.onError(message(failure));
            }
        });
    }

    public void confirmPasswordReset(String email, String link, String password, Callback callback) {
        AUTH_EXECUTOR.execute(() -> {
            try {
                firebase.confirmPasswordReset(email, link, password);
                callback.onSuccess();
            } catch (Exception failure) {
                callback.onError(message(failure));
            }
        });
    }

    public void saveProfile(int owner, String uid, String name, String phone, Callback callback) {
        AUTH_EXECUTOR.execute(() -> {
            try {
                NguoiDung user = database.nguoiDungDao().findNow(owner);
                UserSession session = UserSession.getInstance(context);
                if (session.getCurrentUserId(context) != owner
                        || user == null || !uid.equals(user.getFirebaseUid())) {
                    throw new IllegalStateException(context.getString(R.string.firebase_login_required));
                }
                firebase.saveProfile(uid, name, phone);
                if (database.nguoiDungDao().updateProfile(owner, name, phone) != 1) {
                    throw new IllegalStateException(context.getString(R.string.auth_database_error));
                }
                user.setHoTen(name);
                user.setSoDienThoai(phone);
                session.refreshUser(user);
                callback.onSuccess();
            } catch (Exception failure) {
                callback.onError(message(failure));
            }
        });
    }

    static NguoiDung saveLocalProfile(Context context, AppDatabase database, FirebaseProfile profile) {
        return database.runInTransaction(() -> {
            var accounts = database.nguoiDungDao();
            NguoiDung user = accounts.getByFirebaseUid(profile.uid);
            NguoiDung sameEmail = accounts.getByEmail(profile.email);
            if (sameEmail != null && (user == null || sameEmail.getIdNguoiDung() != user.getIdNguoiDung())) {
                throw conflict(context);
            }
            if (user == null) {
                user = new NguoiDung(profile.name, profile.email, null, profile.phone);
                user.setFirebaseUid(profile.uid);
                user.setIdNguoiDung((int) accounts.insert(user));
            } else {
                user.setHoTen(profile.name);
                user.setEmail(profile.email);
                user.setSoDienThoai(profile.phone);
                accounts.update(user);
            }
            return user;
        });
    }

    private static IllegalStateException conflict(Context context) {
        return new IllegalStateException(context.getString(R.string.firebase_existing_local_account));
    }

    private String message(Exception failure) {
        return failure instanceof IllegalStateException && failure.getMessage() != null
                ? failure.getMessage() : context.getString(R.string.firebase_request_error);
    }
}
