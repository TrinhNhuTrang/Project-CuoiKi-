package com.example.projectcuoikiltdd;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.util.Patterns;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class LoginActivity extends AppCompatActivity {

    private EditText edtEmail, edtPassword;
    private TextView btnLogin;
    private ImageView btnTogglePassword;
    private boolean passwordVisible = false;

    private final Account account = new Account();
    private CheckBox cbRemember;
    private SharedPreferences preferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        // Khởi tạo SharedPreferences để tránh lỗi NullPointerException
        preferences = getSharedPreferences("LoginPrefs", MODE_PRIVATE);
        boolean remember = preferences.getBoolean("remember", false);

        if (account.isLoggedIn()) {
            if (remember) {
                startActivity(new Intent(this, MainActivity.class));
                finish();
                return;
            } else {
                account.logout();
            }
        }

        // Ánh xạ giao diện
        edtEmail = findViewById(R.id.edtLoginEmail);
        edtPassword = findViewById(R.id.edtLoginPassword);
        btnLogin = findViewById(R.id.btnLogin);
        btnTogglePassword = findViewById(R.id.loginPasswordVisibility);

        // Bật / tắt xem mật khẩu
        btnTogglePassword.setOnClickListener(v -> {
            if (passwordVisible) {
                edtPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                btnTogglePassword.setImageResource(R.drawable.ic_visibility_off);
                passwordVisible = false;
            } else {
                edtPassword.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
                btnTogglePassword.setImageResource(R.drawable.ic_visibility);
                passwordVisible = true;
            }
            edtPassword.setSelection(edtPassword.getText().length());
        });

        // Chuyển sang trang Quên mật khẩu
        findViewById(R.id.tvForgot).setOnClickListener(v -> {
            startActivity(new Intent(LoginActivity.this, ForgotPasswordActivity.class));
        });

        // Chuyển sang trang Đăng ký
        findViewById(R.id.tabRegister).setOnClickListener(v -> openRegistration());
        findViewById(R.id.tvRegisterNow).setOnClickListener(v -> openRegistration());

        // Xử lý đăng nhập
        btnLogin.setOnClickListener(v -> handleLogin());
    }

    private void handleLogin() {
        String email = edtEmail.getText().toString().trim();
        String password = edtPassword.getText().toString();

        if (email.isEmpty()) {
            edtEmail.setError("Vui lòng nhập Email!");
            edtEmail.requestFocus();
            return;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            edtEmail.setError("Email không hợp lệ!");
            edtEmail.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            edtPassword.setError("Vui lòng nhập mật khẩu!");
            edtPassword.requestFocus();
            return;
        }

        account.login(email, password, new Account.Callback() {
            @Override
            public void onSuccess() {
                runOnUiThread(() -> {
                    // Lưu trạng thái nhớ đăng nhập nếu cần
                    preferences.edit().putBoolean("remember", true).apply();

                    Toast.makeText(LoginActivity.this, "Đăng nhập thành công!", Toast.LENGTH_SHORT).show();

                    // Chuyển về trang chủ MainActivity
                    Intent intent = new Intent(LoginActivity.this, MainActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                    finish();
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() ->
                        Toast.makeText(LoginActivity.this, message, Toast.LENGTH_SHORT).show()
                );
            }
        });
    }

    private void openRegistration() {
        startActivity(new Intent(this, RegisterActivity.class));
    }
}