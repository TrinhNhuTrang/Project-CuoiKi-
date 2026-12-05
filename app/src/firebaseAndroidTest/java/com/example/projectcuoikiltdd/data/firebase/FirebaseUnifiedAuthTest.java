package com.example.projectcuoikiltdd.data.firebase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.os.SystemClock;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.projectcuoikiltdd.activity.LoginActivity;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.activity.RegisterActivity;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.utils.UserSession;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class FirebaseUnifiedAuthTest {
    @Test public void mainButtonsRegisterAndSignInThroughFirebase() {
        assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("firebaseEmulator")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        UserSession session = UserSession.getInstance(context);
        FirebaseApp app = FirebaseApp.getInstance();
        assumeTrue(!session.isLoggedIn() && FirebaseAuth.getInstance(app).getCurrentUser() == null);
        FirebaseOptions previousOptions = app.getOptions();
        FirebaseOptions testOptions = new FirebaseOptions.Builder().setProjectId("demo-viethanh-local")
                .setApplicationId("1:123456789012:android:1a2b3c4d5e6f7710")
                .setApiKey("AIza00000000000000000000000000000000010").build();
        app.delete();
        FirebaseApp testApp = FirebaseApp.initializeApp(context, testOptions);
        FirebaseAuth.getInstance(testApp).useEmulator("127.0.0.1", 19099);
        FirebaseFirestore.getInstance(testApp).useEmulator("127.0.0.1", 18085);
        String email = "unified-" + UUID.randomUUID() + "@example.test";
        String password = "TestFirebase123";
        var accounts = AppDatabase.getDatabase(context).nguoiDungDao();
        try {
            try (ActivityScenario<RegisterActivity> register = ActivityScenario.launch(RegisterActivity.class)) {
                register.onActivity(screen -> {
                    screen.<EditText>findViewById(R.id.edtName).setText("Tài khoản kiểm thử");
                    screen.<EditText>findViewById(R.id.edtEmail).setText(email);
                    screen.<EditText>findViewById(R.id.edtPassword).setText(password);
                    screen.<EditText>findViewById(R.id.edtConfirm).setText(password);
                    screen.<CheckBox>findViewById(R.id.cbAgree).setChecked(true);
                    TextView submit = screen.findViewById(R.id.btnRegister);
                    assertEquals(screen.getString(R.string.auth_register), submit.getText().toString());
                    submit.performClick();
                });
                await(() -> register.getState() == Lifecycle.State.DESTROYED);
            }
            try (ActivityScenario<LoginActivity> login = ActivityScenario.launch(LoginActivity.class)) {
                login.onActivity(screen -> {
                    screen.<EditText>findViewById(R.id.edtLoginEmail).setText(email);
                    screen.<EditText>findViewById(R.id.edtLoginPassword).setText(password);
                    screen.<CheckBox>findViewById(R.id.cbRemember).setChecked(false);
                    TextView submit = screen.findViewById(R.id.btnLogin);
                    assertEquals(screen.getString(R.string.auth_login), submit.getText().toString());
                    submit.performClick();
                });
                await(() -> email.equals(session.getUserEmail()));
                var saved = accounts.getByEmail(email);
                assertNotNull(saved);
                assertNotNull(saved.getFirebaseUid());
                assertEquals("Tài khoản kiểm thử", saved.getHoTen());
            }
        } finally {
            session.logout();
            var saved = accounts.getByEmail(email);
            if (saved != null) accounts.delete(saved);
            testApp.delete();
            FirebaseApp.initializeApp(context, previousOptions);
        }
    }

    private void await(BooleanSupplier condition) {
        long end = SystemClock.elapsedRealtime() + 15000;
        while (!condition.getAsBoolean() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(50);
        assertTrue(condition.getAsBoolean());
    }
}
