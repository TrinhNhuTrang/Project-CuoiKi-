package com.example.projectcuoikiltdd.data.firebase;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Source;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

@RunWith(AndroidJUnit4.class)
public class FirebaseEmulatorTest {
    @Test public void defaultAppInitializesFromAndroidResources() {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(new FirebaseGateway(context).isAvailable());
        assertNotNull(FirebaseApp.getInstance().getOptions().getProjectId());
    }

    @Test public void passwordResetLinkCanOnlyResetItsAccountOnce() throws Exception {
        assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("firebaseEmulator")));
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        var options = new FirebaseOptions.Builder().setProjectId("demo-viethanh-local")
                .setApplicationId("1:123456789012:android:1a2b3c4d5e6f7701")
                .setApiKey("AIza00000000000000000000000000000000000").build();
        FirebaseApp app = FirebaseApp.initializeApp(context, options, "viethanh-password-reset-test");
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        FirebaseGateway gateway = new FirebaseGateway(context, app);
        String email = UUID.randomUUID() + "@example.test";
        String oldPassword = "OldFirebase123";
        String newPassword = "NewFirebase456";
        try {
            auth.useEmulator("127.0.0.1", 19099);
            var account = Tasks.await(auth.createUserWithEmailAndPassword(email, oldPassword), 10, TimeUnit.SECONDS);
            String uid = account.getUser().getUid();
            auth.signOut();

            gateway.resetPassword(email);
            String link = passwordResetLink(email);
            assertThrows(IllegalStateException.class,
                    () -> gateway.confirmPasswordReset("different@example.test", link, newPassword));
            gateway.confirmPasswordReset(email, link, newPassword);
            assertThrows(IllegalStateException.class, () -> gateway.confirmPasswordReset(email, link, oldPassword));
            assertThrows(ExecutionException.class,
                    () -> Tasks.await(auth.signInWithEmailAndPassword(email, oldPassword), 10, TimeUnit.SECONDS));
            var updated = Tasks.await(auth.signInWithEmailAndPassword(email, newPassword), 10, TimeUnit.SECONDS);
            assertEquals(uid, updated.getUser().getUid());
            Tasks.await(updated.getUser().delete(), 10, TimeUnit.SECONDS);
        } finally {
            auth.signOut();
            app.delete();
        }
    }

    private String passwordResetLink(String email) throws Exception {
        var connection = (HttpURLConnection) new URL(
                "http://127.0.0.1:19099/emulator/v1/projects/demo-viethanh-local/oobCodes").openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        try (var input = new Scanner(connection.getInputStream(), StandardCharsets.UTF_8.name())) {
            var codes = new JSONObject(input.useDelimiter("\\A").next()).getJSONArray("oobCodes");
            for (int index = 0; index < codes.length(); index++) {
                JSONObject code = codes.getJSONObject(index);
                if (email.equals(code.getString("email")) && "PASSWORD_RESET".equals(code.getString("requestType"))) {
                    return code.getString("oobLink");
                }
            }
        } finally {
            connection.disconnect();
        }
        throw new AssertionError("The emulator did not issue a password reset link.");
    }

    @Test public void accountCanChangeItsOwnProfileAndCannotReadAnotherProfile() throws Exception {
        var arguments = InstrumentationRegistry.getArguments();
        assumeTrue("true".equals(arguments.getString("firebaseEmulator")));
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        var options = new FirebaseOptions.Builder().setProjectId("demo-viethanh-local")
                .setApplicationId("1:123456789012:android:1a2b3c4d5e6f7788")
                .setApiKey("AIza00000000000000000000000000000000000").build();
        FirebaseApp app = FirebaseApp.initializeApp(context, options, "viethanh-emulator-test");
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        FirebaseFirestore firestore = FirebaseFirestore.getInstance(app);
        FirebaseGateway gateway = new FirebaseGateway(context, app);
        String email = UUID.randomUUID() + "@example.test";
        String password = "TestFirebase123";

        try {
            auth.useEmulator("127.0.0.1", 19099);
            firestore.useEmulator("127.0.0.1", 18085);
            gateway.register(email, password, "Tên ban đầu", "");
            gateway.signOut();
            FirebaseProfile owner = gateway.signIn(email, password);
            assertEquals("Tên ban đầu", owner.name);
            gateway.saveProfile(owner.uid, "Tên đã đổi", "0901234567");
            gateway.signOut();
            FirebaseProfile updated = gateway.signIn(email, password);
            assertEquals(owner.uid, updated.uid);
            assertEquals("Tên đã đổi", updated.name);
            assertEquals("0901234567", updated.phone);

            gateway.signOut();
            gateway.register(UUID.randomUUID() + "@example.test", password, "Tài khoản khác", "");
            var ownerProfile = firestore.collection("users").document(owner.uid);
            ExecutionException denied = assertThrows(ExecutionException.class,
                    () -> Tasks.await(ownerProfile.get(Source.SERVER), 10, TimeUnit.SECONDS));
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED,
                    ((FirebaseFirestoreException) denied.getCause()).getCode());
        } finally {
            gateway.signOut();
            app.delete();
        }
    }

    @Test public void failedProfileCreationReportsVietnameseAndKeepsCreatedAccount() throws Exception {
        assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("firebaseEmulator")));
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        var preferences = context.getSharedPreferences("preferences", android.content.Context.MODE_PRIVATE);
        String originalLanguage = preferences.getString("language", null);
        var options = new FirebaseOptions.Builder().setProjectId("demo-viethanh-local")
                .setApplicationId("1:123456789012:android:1a2b3c4d5e6f7799")
                .setApiKey("AIza00000000000000000000000000000000001").build();
        FirebaseApp app = FirebaseApp.initializeApp(context, options, "viethanh-profile-failure-test");
        FirebaseAuth auth = FirebaseAuth.getInstance(app);
        FirebaseFirestore firestore = FirebaseFirestore.getInstance(app);
        String email = UUID.randomUUID() + "@example.test";
        String password = "TestFirebase123";
        try {
            preferences.edit().putString("language", "vi").commit();
            auth.useEmulator("127.0.0.1", 19099);
            firestore.useEmulator("127.0.0.1", 18085);
            FirebaseGateway gateway = new FirebaseGateway(context, app);
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                    () -> gateway.register(email, password, "X", ""));
            assertTrue(failure.getMessage().contains("Đã tạo tài khoản Firebase, nhưng chưa lưu được hồ sơ."));
            assertTrue(failure.getMessage().contains("Firestore chưa cho phép truy cập hồ sơ."));
            assertTrue(failure.getMessage().contains("đăng nhập bằng email và mật khẩu vừa đăng ký"));
            assertNotNull(auth.getCurrentUser());
            String uid = auth.getCurrentUser().getUid();
            gateway.signOut();
            assertEquals(uid, gateway.signIn(email, password).uid);
        } finally {
            auth.signOut();
            app.delete();
            preferences.edit().putString("language", originalLanguage).commit();
        }
    }
}
