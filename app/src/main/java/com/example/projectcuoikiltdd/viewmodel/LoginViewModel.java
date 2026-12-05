package com.example.projectcuoikiltdd.viewmodel;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.entity.NguoiDung;
import com.example.projectcuoikiltdd.data.firebase.FirebaseGateway;
import com.example.projectcuoikiltdd.data.repository.NguoiDungRepository;
import com.example.projectcuoikiltdd.utils.UiText;

public class LoginViewModel extends AndroidViewModel {
    public enum Field { NONE, EMAIL, PASSWORD }

    public static final class State {
        public final boolean busy;
        public final String error;
        public final Field field;
        public final NguoiDung user;
        public final boolean remember;
        private boolean noticePending;
        private boolean successPending;

        private State(boolean busy, String error, Field field, NguoiDung user, boolean remember, boolean notice) {
            this.busy = busy;
            this.error = error;
            this.field = field;
            this.user = user;
            this.remember = remember;
            noticePending = notice;
            successPending = user != null;
        }

        public boolean takeNotice() {
            boolean pending = noticePending;
            noticePending = false;
            return pending;
        }

        public boolean takeSuccess() {
            boolean pending = successPending;
            successPending = false;
            return pending;
        }
    }

    private final NguoiDungRepository repository;
    private final MutableLiveData<State> state = new MutableLiveData<>(idle());
    private volatile boolean cleared;

    public LoginViewModel(@NonNull Application application) {
        super(application);
        repository = new NguoiDungRepository(application);
    }

    public LiveData<State> state() { return state; }
    private static State idle() { return new State(false, null, Field.NONE, null, false, false); }

    public void clearError() {
        State current = state.getValue();
        if (current != null && !current.busy && current.error != null) state.setValue(idle());
    }

    public void login(String email, String password, boolean remember) {
        login(email, password, remember, false);
    }

    public void loginToServer(String email, String password, boolean remember) {
        login(email, password, remember, true);
    }

    private void login(String email, String password, boolean remember, boolean server) {
        State current = state.getValue();
        if (current != null && (current.busy || current.user != null)) return;
        email = email.trim();
        if (email.isEmpty()) { invalid(R.string.auth_email_required, Field.EMAIL); return; }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            invalid(R.string.auth_email_invalid, Field.EMAIL); return;
        }
        if (password.isEmpty()) { invalid(R.string.auth_password_required, Field.PASSWORD); return; }
        state.setValue(new State(true, null, Field.NONE, null, remember, false));
        NguoiDungRepository.AuthCallback callback = new NguoiDungRepository.AuthCallback() {
            @Override public void onSuccess(NguoiDung user) {
                if (!cleared) state.postValue(new State(false, null, Field.NONE, user, remember, false));
                else if (user.getFirebaseUid() != null) new FirebaseGateway(getApplication()).signOut();
            }
            @Override public void onError(String message) {
                var localized = UiText.localizedContext(getApplication());
                boolean invalidCredentials = localized.getString(R.string.auth_credentials_invalid).equals(message)
                        || localized.getString(R.string.firebase_credentials_invalid).equals(message);
                Field field = !server && invalidCredentials ? Field.PASSWORD : Field.NONE;
                if (!cleared) state.postValue(new State(false, message, field, null, remember, true));
            }
        };
        if (server) repository.dangNhapMayChu(email, password, callback);
        else repository.dangNhap(email, password, callback);
    }

    private void invalid(int message, Field field) {
        state.setValue(new State(false, UiText.localizedContext(getApplication()).getString(message), field, null, false, false));
    }

    @Override protected void onCleared() { cleared = true; }
}
