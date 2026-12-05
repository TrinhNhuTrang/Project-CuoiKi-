package com.example.projectcuoikiltdd.data.repository;
import android.app.Application;
import androidx.lifecycle.LiveData;
import com.example.projectcuoikiltdd.CloudClient;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.dao.NguoiDungDao;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.NguoiDung;
import com.example.projectcuoikiltdd.data.firebase.FirebaseGateway;
import com.example.projectcuoikiltdd.utils.CloudSession;
import com.example.projectcuoikiltdd.utils.Passwords;
import com.example.projectcuoikiltdd.utils.UiText;
public class NguoiDungRepository {
    private final AppDatabase database;
    private final NguoiDungDao dao;
    private final Application app;
    public interface AuthCallback { void onSuccess(NguoiDung user); void onError(String message); }
    public NguoiDungRepository(Application application) { app = application; database = AppDatabase.getDatabase(app); dao = database.nguoiDungDao(); }
    public void dangKy(NguoiDung user, AuthCallback callback) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            try {
                user.setMatKhau(com.example.projectcuoikiltdd.utils.Passwords.hash(user.getMatKhau()));
                database.runInTransaction(() -> {
                    if (dao.getByEmail(user.getEmail()) != null) throw new IllegalArgumentException("Email này đã được đăng ký!");
                    user.setIdNguoiDung((int) dao.insert(user));
                });
                callback.onSuccess(user);
            } catch (IllegalArgumentException | android.database.sqlite.SQLiteConstraintException duplicate) { callback.onError("Email này đã được đăng ký!"); }
            catch (RuntimeException failure) { callback.onError("Chưa tạo được tài khoản. Vui lòng thử lại."); }
        });
    }
    public void dangNhap(String email, String password, AuthCallback callback) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            var localized = UiText.localizedContext(app);
            try {
                NguoiDung account = dao.getByEmail(email);
                if (account == null ? new FirebaseGateway(app).isAvailable() : account.getFirebaseUid() != null) {
                    new FirebaseAccountRepository(app).signIn(email, password, callback);
                } else if (account != null && account.getIdNguoiDung() > 0 && Passwords.verify(password, account.getMatKhau())) {
                    callback.onSuccess(account);
                } else {
                    callback.onError(localized.getString(R.string.auth_credentials_invalid));
                }
            } catch (RuntimeException failure) {
                callback.onError(localized.getString(R.string.auth_database_error));
            }
        });
    }

    public void dangNhapMayChu(String email, String password, AuthCallback callback) {
        AppDatabase.databaseWriteExecutor.execute(() -> {
            try {
                checkLocalAccount(dao.getByEmail(email), password);
                var session = CloudClient.login(email, password);
                String serverEmail = session.getString("email");
                if (!email.equalsIgnoreCase(serverEmail)) throw new IllegalStateException("Tài khoản máy chủ không khớp");
                String token = session.getString("token");
                String serverId = session.getString("id");
                NguoiDung user = database.runInTransaction(() -> {
                    NguoiDung local = dao.getByEmail(serverEmail);
                    checkLocalAccount(local, password);
                    if (local == null) {
                        local = new NguoiDung(session.getString("name"), serverEmail, Passwords.hash(password), "");
                        local.setIdNguoiDung((int) dao.insert(local));
                    }
                    CloudSession.save(app, local.getIdNguoiDung(), token, serverId);
                    return local;
                });
                callback.onSuccess(user);
            } catch (Exception failure) {
                callback.onError(failure.getMessage() == null ? app.getString(R.string.auth_database_error) : failure.getMessage());
            }
        });
    }

    private void checkLocalAccount(NguoiDung user, String password) {
        if (user != null && (user.getIdNguoiDung() <= 0 || user.getFirebaseUid() != null
                || !Passwords.verify(password, user.getMatKhau()))) {
            throw new IllegalStateException(app.getString(R.string.auth_local_account_exists));
        }
    }

    public LiveData<NguoiDung> getById(int id) { return dao.getById(id); }
}
