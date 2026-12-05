package com.example.projectcuoikiltdd.activity;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.PasswordTransformationMethod;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.entity.NguoiDung;
import com.example.projectcuoikiltdd.data.firebase.FirebaseGateway;
import com.example.projectcuoikiltdd.data.firebase.FirebaseProfile;
import com.example.projectcuoikiltdd.data.repository.FirebaseAccountRepository;
import com.example.projectcuoikiltdd.data.repository.NguoiDungRepository;

public class RegisterActivity extends LocalizedActivity {

    private static final int GREEN = Color.parseColor("#2E7D32");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_register);
        EditText password = findViewById(R.id.edtPassword);
        ImageButton passwordVisibility = findViewById(R.id.btnTogglePassword);
        passwordVisibility.setOnClickListener(v -> {
            boolean hidden = password.getTransformationMethod() instanceof PasswordTransformationMethod;
            password.setTransformationMethod(hidden ? null : PasswordTransformationMethod.getInstance());
            password.setSelection(password.length());
            passwordVisibility.setImageResource(hidden ? R.drawable.ic_visibility_off : R.drawable.ic_visibility);
            passwordVisibility.setContentDescription(getString(hidden ? R.string.auth_hide_password : R.string.auth_show_password));
        });
        findViewById(R.id.tvTerms).setOnClickListener(v->startActivity(FeatureActivity.open(this,"terms")));
        styleTerms();
        findViewById(R.id.btnRegister).setOnClickListener(view -> register());
    }

    private boolean submitting;
    private void register() {
        if (submitting) return;
        boolean firebase = new FirebaseGateway(this).isAvailable();
        TextView firebaseError = findViewById(R.id.firebaseRegisterError);
        firebaseError.setVisibility(View.GONE);
        android.widget.EditText name = findViewById(R.id.edtName), email = findViewById(R.id.edtEmail),
                password = findViewById(R.id.edtPassword), confirm = findViewById(R.id.edtConfirm);
        String value = password.getText().toString();
        if (name.getText().toString().trim().isEmpty()) { name.setError("Vui lòng nhập họ tên"); return; }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.getText().toString().trim()).matches()) { email.setError("Email chưa hợp lệ"); return; }
        if (value.length() < 8 || !value.matches("(?s).*\\p{L}.*") || !value.matches("(?s).*\\d.*")) { password.setError("Mật khẩu cần ít nhất 8 ký tự, gồm chữ và số"); return; }
        if (!value.equals(confirm.getText().toString())) { confirm.setError("Mật khẩu xác nhận chưa khớp"); return; }
        if (!((android.widget.CheckBox) findViewById(R.id.cbAgree)).isChecked()) {
            android.widget.Toast.makeText(this, "Vui lòng đồng ý điều khoản trước khi đăng ký", android.widget.Toast.LENGTH_SHORT).show(); return;
        }
        String fullName = name.getText().toString().trim();
        String address = email.getText().toString().trim().toLowerCase(java.util.Locale.ROOT);
        android.widget.EditText phoneField = findViewById(R.id.edtPhone);
        String phone = phoneField.getText().toString().trim();
        if (firebase && !FirebaseProfile.validName(fullName)) {
            name.setError(getString(R.string.firebase_invalid_name));
            return;
        }
        if (firebase && !FirebaseProfile.validPhone(phone)) {
            phoneField.setError(getString(R.string.firebase_invalid_phone));
            return;
        }
        setSubmitting(true);
        FirebaseAccountRepository.Callback done = new FirebaseAccountRepository.Callback() {
            @Override public void onSuccess() {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    android.widget.Toast.makeText(RegisterActivity.this, R.string.auth_register_success,
                            android.widget.Toast.LENGTH_LONG).show();
                    onLoginClick(null);
                });
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setSubmitting(false);
                    if (firebase) {
                        firebaseError.setText(message);
                        firebaseError.setVisibility(View.VISIBLE);
                        firebaseError.post(() -> firebaseError.requestRectangleOnScreen(
                                new android.graphics.Rect(0, 0, firebaseError.getWidth(), firebaseError.getHeight())));
                    } else {
                        email.setError(message);
                    }
                });
            }
        };
        if (firebase) {
            new FirebaseAccountRepository(getApplication()).register(address, value, fullName, phone, done);
        } else {
            new NguoiDungRepository(getApplication()).dangKy(new NguoiDung(fullName, address, value, phone),
                    new NguoiDungRepository.AuthCallback() {
                        @Override public void onSuccess(NguoiDung user) { done.onSuccess(); }
                        @Override public void onError(String message) { done.onError(message); }
                    });
        }
    }

    private void setSubmitting(boolean busy) {
        submitting = busy;
        findViewById(R.id.btnRegister).setEnabled(!busy);
    }

    private void styleTerms() {
        TextView tvTerms = findViewById(R.id.tvTerms);

        String terms = getString(R.string.ui_1b0f6be3ff37);
        SpannableString st = new SpannableString(terms);

        highlight(st, terms, "Điều khoản dịch vụ");
        highlight(st, terms, "Chính sách bảo mật");

        tvTerms.setText(st);
    }

    private void highlight(SpannableString s, String full, String part) {
        int start = full.indexOf(part);

        if (start < 0) return;

        int end = start + part.length();

        s.setSpan(
                new ForegroundColorSpan(GREEN),
                start, end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        );

        s.setSpan(
                new StyleSpan(Typeface.BOLD),
                start, end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        );
    }

    public void onBackClick(View view) {
        finish();
    }

    public void onLoginClick(View view) {
        startActivity(new android.content.Intent(this, LoginActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
}
