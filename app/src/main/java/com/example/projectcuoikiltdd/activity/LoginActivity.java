package com.example.projectcuoikiltdd.activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.utils.UserSession;
import com.example.projectcuoikiltdd.viewmodel.LoginViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
public class LoginActivity extends LocalizedActivity {
    private EditText email, password;
    private TextView button, error;
    private LoginViewModel model;
    private boolean restoring = true;
    private AlertDialog dialog;
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_login);
        UserSession session = UserSession.getInstance(this);
        model = new ViewModelProvider(this).get(LoginViewModel.class);
        email = findViewById(R.id.edtLoginEmail); password = findViewById(R.id.edtLoginPassword);
        button = findViewById(R.id.btnLogin); error = findViewById(R.id.loginErrorMessage);
        findViewById(R.id.tvForgot).setOnClickListener(v -> startActivity(
                FeatureActivity.open(this, "recover")
                        .putExtra(FeatureActivity.EXTRA_RECOVERY_EMAIL, email.getText().toString().trim())));
        ImageButton passwordVisibility = findViewById(R.id.loginPasswordVisibility);
        passwordVisibility.setOnClickListener(v -> {
            boolean hidden = password.getTransformationMethod() instanceof PasswordTransformationMethod;
            password.setTransformationMethod(hidden ? null : PasswordTransformationMethod.getInstance());
            password.setSelection(password.length());
            passwordVisibility.setImageResource(hidden ? R.drawable.ic_visibility_off : R.drawable.ic_visibility);
            passwordVisibility.setContentDescription(getString(hidden ? R.string.auth_hide_password : R.string.auth_show_password));
        });
        findViewById(R.id.tabRegister).setOnClickListener(v -> startActivity(new Intent(this, RegisterActivity.class)));
        button.setOnClickListener(v -> model.login(email.getText().toString(), password.getText().toString(), ((CheckBox) findViewById(R.id.cbRemember)).isChecked()));
        View serverLogin = findViewById(R.id.btnServerLogin);
        serverLogin.setOnClickListener(v -> withBackendAccess(() -> model.loginToServer(
                email.getText().toString(), password.getText().toString(),
                ((CheckBox) findViewById(R.id.cbRemember)).isChecked())));
        TextWatcher watcher = new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int a,int b,int c) {}
            public void afterTextChanged(Editable e) {}
            public void onTextChanged(CharSequence s,int a,int b,int c) { if (!restoring) model.clearError(); }
        };
        email.addTextChangedListener(watcher); password.addTextChangedListener(watcher);
        model.state().observe(this, state -> {
            button.setEnabled(!state.busy); button.setText(state.busy ? R.string.auth_logging_in : R.string.auth_login);
            serverLogin.setEnabled(!state.busy);
            email.setEnabled(!state.busy); password.setEnabled(!state.busy); findViewById(R.id.cbRemember).setEnabled(!state.busy);
            String displayError=com.example.projectcuoikiltdd.utils.UiText.get(this,state.error);
            error.setText(displayError); error.setVisibility(state.error == null ? View.GONE : View.VISIBLE);
            email.setError(state.field == LoginViewModel.Field.EMAIL ? displayError : null);
            password.setError(state.field == LoginViewModel.Field.PASSWORD ? state.error : null);
            if (state.error != null) {
                EditText field = state.field == LoginViewModel.Field.EMAIL ? email : password; field.requestFocus();
                if (state.takeNotice()) dialog = new MaterialAlertDialogBuilder(this).setTitle(R.string.auth_login_failed)
                        .setMessage(displayError).setPositiveButton(R.string.auth_try_again, (d,w) -> field.requestFocus()).show();
            }
            if (state.user != null && state.takeSuccess()) {
                session.saveUser(this, state.user, state.remember);
                Toast.makeText(this, getString(R.string.auth_welcome, state.user.getHoTen()), Toast.LENGTH_SHORT).show();
                startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)); finish();
            }
        });
    }
    @Override protected void onPostCreate(Bundle saved) { super.onPostCreate(saved); restoring = false; }
    @Override protected void onDestroy() { if (dialog != null) dialog.dismiss(); super.onDestroy(); }
}
