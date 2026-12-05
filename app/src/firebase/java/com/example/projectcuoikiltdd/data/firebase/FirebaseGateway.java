package com.example.projectcuoikiltdd.data.firebase;

import android.content.Context;

import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.utils.UiText;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.ActionCodeResult;
import com.google.firebase.auth.ActionCodeUrl;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class FirebaseGateway {
    private final Context context;
    private final FirebaseApp appOverride;

    public FirebaseGateway(Context context) {
        this(context, null);
    }

    FirebaseGateway(Context context, FirebaseApp appOverride) {
        this.context = UiText.localizedContext(context.getApplicationContext());
        this.appOverride = appOverride;
    }

    public boolean isAvailable() {
        return firebaseApp() != null;
    }

    public void signOut() {
        FirebaseApp app = firebaseApp();
        if (app == null) return;
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        if (auth.getCurrentUser() != null) auth.signOut();
    }

    public FirebaseProfile signIn(String email, String password) throws Exception {
        FirebaseUser user = awaitAuth(auth().signInWithEmailAndPassword(email, password)).getUser();
        if (user == null || user.getEmail() == null) throw failure(R.string.firebase_login_required);
        return loadOrCreateProfile(user, context.getString(R.string.firebase_default_name), "");
    }

    public void register(String email, String password, String name, String phone) throws Exception {
        FirebaseUser user = awaitAuth(auth().createUserWithEmailAndPassword(email, password)).getUser();
        if (user == null || user.getEmail() == null) throw failure(R.string.firebase_login_required);
        try {
            loadOrCreateProfile(user, name, phone);
        } catch (IllegalStateException failure) {
            throw new IllegalStateException(context.getString(R.string.firebase_profile_setup_failed, failure.getMessage()), failure);
        }
    }

    public void resetPassword(String email) throws Exception {
        FirebaseAuth auth = auth();
        auth.setLanguageCode("en".equals(context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
                .getString("language", "vi")) ? "en" : "vi");
        try {
            Tasks.await(auth.sendPasswordResetEmail(email), 20, TimeUnit.SECONDS);
        } catch (TimeoutException error) {
            throw failure(R.string.firebase_network_error);
        } catch (ExecutionException error) {
            if (!(error.getCause() instanceof FirebaseAuthInvalidUserException)) throw translated(error.getCause());
        }
    }

    public void confirmPasswordReset(String email, String link, String password) throws InterruptedException {
        ActionCodeUrl action = ActionCodeUrl.parseLink(link);
        if (action == null || action.getOperation() != ActionCodeResult.PASSWORD_RESET) {
            throw failure(R.string.auth_recovery_invalid_link);
        }
        FirebaseAuth auth = auth();
        String code = action.getCode();
        try {
            String recipient = Tasks.await(auth.verifyPasswordResetCode(code), 20, TimeUnit.SECONDS);
            if (!email.equalsIgnoreCase(recipient)) throw failure(R.string.auth_recovery_email_mismatch);
            Tasks.await(auth.confirmPasswordReset(code, password), 20, TimeUnit.SECONDS);
        } catch (TimeoutException error) {
            throw failure(R.string.firebase_network_error);
        } catch (ExecutionException error) {
            Throwable cause = error.getCause();
            if (cause instanceof FirebaseAuthException) {
                String errorCode = ((FirebaseAuthException) cause).getErrorCode();
                if ("ERROR_INVALID_ACTION_CODE".equals(errorCode) || "ERROR_EXPIRED_ACTION_CODE".equals(errorCode)) {
                    throw failure(R.string.auth_recovery_invalid_link);
                }
            }
            throw translated(cause);
        }
    }

    public void saveProfile(String uid, String name, String phone) throws Exception {
        FirebaseUser current = auth().getCurrentUser();
        if (current == null || !uid.equals(current.getUid())) throw failure(R.string.firebase_login_required);
        FirebaseFirestore firestore = FirebaseFirestore.getInstance(firebaseApp());
        DocumentReference profile = firestore.collection("users").document(uid);
        awaitFirestore(firestore.runTransaction(transaction -> {
            if (transaction.get(profile).exists()) transaction.update(profile, fields(name, phone));
            else transaction.set(profile, fields(name, phone));
            return null;
        }));
    }

    private FirebaseProfile loadOrCreateProfile(FirebaseUser user, String name, String phone) throws Exception {
        FirebaseFirestore firestore = FirebaseFirestore.getInstance(firebaseApp());
        String uid = user.getUid(), email = user.getEmail();
        DocumentReference profile = firestore.collection("users").document(uid);
        return awaitFirestore(firestore.runTransaction(transaction -> {
            var document = transaction.get(profile);
            if (!document.exists()) {
                transaction.set(profile, fields(name, phone));
                return new FirebaseProfile(uid, email, name, phone);
            }
            String storedName = document.getString("fullName");
            String storedPhone = document.getString("phone");
            return new FirebaseProfile(uid, email, FirebaseProfile.validName(storedName) ? storedName : name,
                    FirebaseProfile.validPhone(storedPhone) ? storedPhone : phone);
        }));
    }

    private Map<String, Object> fields(String name, String phone) {
        Map<String, Object> profile = new HashMap<>();
        profile.put("fullName", name);
        profile.put("phone", phone);
        return profile;
    }

    private FirebaseAuth auth() {
        FirebaseApp app = firebaseApp();
        if (app == null) throw failure(R.string.firebase_unavailable);
        return FirebaseAuth.getInstance(app);
    }

    private FirebaseApp firebaseApp() {
        return appOverride == null ? FirebaseApp.initializeApp(context) : appOverride;
    }

    private <T> T awaitAuth(Task<T> task) throws InterruptedException {
        try {
            return Tasks.await(task);
        } catch (ExecutionException error) {
            throw translated(error.getCause());
        }
    }

    private <T> T awaitFirestore(Task<T> task) throws InterruptedException {
        try {
            return Tasks.await(task, 20, TimeUnit.SECONDS);
        } catch (TimeoutException error) {
            throw failure(R.string.firebase_network_error);
        } catch (ExecutionException error) {
            throw translated(error.getCause());
        }
    }

    private IllegalStateException translated(Throwable error) {
        if (error instanceof FirebaseAuthWeakPasswordException) return failure(R.string.firebase_weak_password);
        if (error instanceof FirebaseAuthUserCollisionException) return failure(R.string.firebase_email_registered);
        if (error instanceof FirebaseAuthInvalidCredentialsException || error instanceof FirebaseAuthInvalidUserException) {
            return failure(R.string.firebase_credentials_invalid);
        }
        if (error instanceof FirebaseNetworkException) return failure(R.string.firebase_network_error);
        if (error instanceof FirebaseTooManyRequestsException) return failure(R.string.firebase_too_many_requests);
        if (error instanceof FirebaseAuthException) {
            String code = ((FirebaseAuthException) error).getErrorCode();
            String message = error.getMessage();
            if ("ERROR_OPERATION_NOT_ALLOWED".equals(code) || "ERROR_CONFIGURATION_NOT_FOUND".equals(code)
                    || (message != null && message.contains("CONFIGURATION_NOT_FOUND"))) {
                return failure(R.string.firebase_provider_disabled);
            }
        }
        if (error instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code code = ((FirebaseFirestoreException) error).getCode();
            if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED) return failure(R.string.firebase_rules_error);
            if (code == FirebaseFirestoreException.Code.NOT_FOUND) return failure(R.string.firebase_database_missing);
            if (code == FirebaseFirestoreException.Code.UNAVAILABLE || code == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED) {
                return failure(R.string.firebase_network_error);
            }
        }
        return failure(R.string.firebase_request_error);
    }

    private IllegalStateException failure(int resourceId) {
        return new IllegalStateException(context.getString(resourceId));
    }
}
