package com.example.projectcuoikiltdd.viewmodel;

import android.app.Application;
import android.util.Patterns;

import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.projectcuoikiltdd.CloudClient;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.NguoiDung;
import com.example.projectcuoikiltdd.data.firebase.FirebaseGateway;
import com.example.projectcuoikiltdd.data.repository.FirebaseAccountRepository;
import com.example.projectcuoikiltdd.utils.CloudSession;
import com.example.projectcuoikiltdd.utils.Passwords;
import com.example.projectcuoikiltdd.utils.UiText;

import org.json.JSONException;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

public final class PasswordRecoveryViewModel extends AndroidViewModel {
    public enum Action {
        SEND_SERVER(false, true),
        SEND_FIREBASE(false, false),
        RESET_LOCAL(true, false),
        RESET_SERVER(true, true),
        RESET_FIREBASE(true, false);

        public final boolean resetsPassword;
        public final boolean needsBackend;

        Action(boolean resetsPassword, boolean needsBackend) {
            this.resetsPassword = resetsPassword;
            this.needsBackend = needsBackend;
        }
    }

    public enum Field { NONE, EMAIL, CODE, PASSWORD, CONFIRMATION }

    public static final class State {
        public final Action action;
        public final boolean busy;
        public final boolean complete;
        public final boolean error;
        public final Field field;
        public final String message;

        private State(Action action, boolean busy, boolean complete, boolean error, Field field, String message) {
            this.action = action;
            this.busy = busy;
            this.complete = complete;
            this.error = error;
            this.field = field;
            this.message = message;
        }
    }

    private final MutableLiveData<State> state = new MutableLiveData<>(
            new State(null, false, false, false, Field.NONE, null));
    private final AppDatabase database;
    private final FirebaseAccountRepository firebase;
    private final boolean firebaseAvailable;

    public PasswordRecoveryViewModel(Application application) {
        super(application);
        database = AppDatabase.getDatabase(application);
        firebaseAvailable = new FirebaseGateway(application).isAvailable();
        firebase = new FirebaseAccountRepository(application);
    }

    public LiveData<State> state() { return state; }

    public boolean firebaseAvailable() { return firebaseAvailable; }

    public void submit(Action action, String enteredEmail, String enteredCode, String password, String confirmation) {
        State current = state.getValue();
        if (current != null && (current.busy || current.complete)) return;
        String email = enteredEmail.trim();
        String code = enteredCode.trim();
        if (email.isEmpty()) {
            invalid(action, Field.EMAIL, R.string.auth_email_required);
            return;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            invalid(action, Field.EMAIL, R.string.auth_email_invalid);
            return;
        }
        if (action.resetsPassword && !validReset(action, code, password, confirmation)) return;

        state.setValue(new State(action, true, false, false, Field.NONE, text(R.string.auth_recovery_working)));
        switch (action) {
            case SEND_FIREBASE:
                firebase.resetPassword(email, firebaseResult(action, R.string.auth_recovery_firebase_sent));
                break;
            case RESET_FIREBASE:
                firebase.confirmPasswordReset(email, code, password, firebaseResult(action, R.string.auth_recovery_complete));
                break;
            default:
                AppDatabase.databaseWriteExecutor.execute(() -> runRecovery(action, email, code, password));
        }
    }

    private boolean validReset(Action action, String code, String password, String confirmation) {
        if (code.isEmpty()) {
            invalid(action, Field.CODE, R.string.auth_recovery_code_required);
            return false;
        }
        String letter = action == Action.RESET_FIREBASE ? "(?s).*\\p{L}.*" : "(?s).*[A-Za-z].*";
        if (password.length() < 8 || !password.matches(letter) || !password.matches("(?s).*\\d.*")) {
            invalid(action, Field.PASSWORD, R.string.auth_recovery_password_rule);
            return false;
        }
        if (!password.equals(confirmation)) {
            invalid(action, Field.CONFIRMATION, R.string.auth_recovery_password_mismatch);
            return false;
        }
        return true;
    }

    private void runRecovery(Action action, String email, String code, String password) {
        try {
            switch (action) {
                case SEND_SERVER:
                    CloudClient.requestReset(email);
                    break;
                case RESET_LOCAL:
                    resetLocal(email, code, password);
                    break;
                case RESET_SERVER:
                    resetServer(email, code, password);
                    break;
                default:
                    throw new IllegalArgumentException();
            }
            success(action, action.resetsPassword ? R.string.auth_recovery_complete : R.string.auth_recovery_email_sent);
        } catch (ConnectException | UnknownHostException | SocketTimeoutException failure) {
            failure(action, text(R.string.auth_recovery_server_unreachable));
        } catch (IOException | IllegalArgumentException failure) {
            String message = failure.getLocalizedMessage();
            failure(action, message == null || message.trim().isEmpty() ? text(R.string.auth_recovery_request_failed) : message);
        } catch (JSONException | RuntimeException failure) {
            failure(action, text(R.string.auth_recovery_request_failed));
        }
    }

    private void resetLocal(String email, String code, String password) {
        database.runInTransaction(() -> {
            NguoiDung account = database.nguoiDungDao().getByEmail(email);
            if (account == null || account.getIdNguoiDung() <= 0 || account.getFirebaseUid() != null
                    || account.getRecoveryHash() == null || !Passwords.verify(code, account.getRecoveryHash())) {
                throw new IllegalArgumentException(text(R.string.auth_recovery_local_code_invalid));
            }
            updateLocalPassword(account, password);
        });
    }

    private void resetServer(String email, String code, String password) throws IOException, JSONException {
        CloudClient.reset(email, code, password);
        int owner = database.runInTransaction(() -> {
            NguoiDung account = database.nguoiDungDao().getByEmail(email);
            if (account == null || account.getIdNguoiDung() <= 0 || account.getFirebaseUid() != null) return 0;
            updateLocalPassword(account, password);
            return account.getIdNguoiDung();
        });
        if (owner > 0) CloudSession.clear(getApplication(), owner);
    }

    private void updateLocalPassword(NguoiDung account, String password) {
        account.setMatKhau(Passwords.hash(password));
        account.setRecoveryHash(null);
        database.nguoiDungDao().update(account);
    }

    private FirebaseAccountRepository.Callback firebaseResult(Action action, int message) {
        return new FirebaseAccountRepository.Callback() {
            @Override public void onSuccess() { success(action, message); }
            @Override public void onError(String message) { failure(action, message); }
        };
    }

    private void invalid(Action action, Field field, int message) {
        state.setValue(new State(action, false, false, true, field, text(message)));
    }

    private void success(Action action, int message) {
        state.postValue(new State(action, false, action.resetsPassword, false, Field.NONE, text(message)));
    }

    private void failure(Action action, String message) {
        state.postValue(new State(action, false, false, true, Field.NONE, message));
    }

    private String text(int resource) {
        return UiText.localizedContext(getApplication()).getString(resource);
    }
}
