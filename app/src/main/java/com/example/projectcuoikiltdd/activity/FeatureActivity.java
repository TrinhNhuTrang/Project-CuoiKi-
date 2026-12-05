package com.example.projectcuoikiltdd.activity;
import android.os.Bundle;
import android.content.*;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;

import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import com.example.projectcuoikiltdd.adapter.DanhGiaAdapter;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.TripReminder;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.*;
import com.example.projectcuoikiltdd.data.firebase.FirebaseGateway;
import com.example.projectcuoikiltdd.data.firebase.FirebaseProfile;
import com.example.projectcuoikiltdd.data.repository.FirebaseAccountRepository;
import com.example.projectcuoikiltdd.utils.*;
import com.example.projectcuoikiltdd.viewmodel.PasswordRecoveryViewModel;
import com.example.projectcuoikiltdd.viewmodel.PasswordRecoveryViewModel.Action;
import com.example.projectcuoikiltdd.viewmodel.PasswordRecoveryViewModel.Field;
import java.util.*;
/** Local account and personal tools; all database mutations run off the UI thread. */
public class FeatureActivity extends LocalizedActivity {
    static final String EXTRA_RECOVERY_EMAIL = "recovery_email";

    private LinearLayout body;private AppDatabase db;private int owner;private NguoiDung user;
    private final androidx.activity.result.ActivityResultLauncher<androidx.activity.result.PickVisualMediaRequest> avatar=
        registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),uri->{
            if(uri!=null&&user!=null)work(()->{user.setAvatarUri(PhotoStore.importPhoto(this,uri));db.nguoiDungDao().update(user);},()->{message("Đã cập nhật ảnh đại diện");account();});
        });
    public static Intent open(Context c,String page){return new Intent(c,FeatureActivity.class).putExtra("page",page);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);db=AppDatabase.getDatabase(this);owner=UserSession.getInstance(this).getCurrentUserId(this);
        String page=getIntent().getStringExtra("page");
        if("reviews".equals(page))reviews();else if("settings".equals(page))settings();
        else if("language".equals(page))language();else if("help".equals(page))help();
        else if("terms".equals(page))terms();else if("recover".equals(page))recover();
        else if("manage".equals(page))management();else if("sync".equals(page))cloud();else account();
    }
    private void screen(String title){
        ScrollView scroll=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);int p=dp(18);body.setPadding(p,p,p,p);body.setBackgroundColor(0xffeffbef);scroll.addView(body);setContentView(scroll);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll,(v,insets)->{var bars=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;});
        button("‹ Quay lại",this::finish);TextView header=text(title);header.setTextSize(23);header.setTypeface(null,android.graphics.Typeface.BOLD);
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value){TextView v=new TextView(this);v.setText(UiText.get(this,value));v.setTextColor(0xff173f23);v.setTextSize(16);v.setPadding(0,dp(10),0,dp(10));body.addView(v);return v;}
    private Button button(String label,Runnable action){Button b=new Button(this);b.setText(UiText.get(this,label));b.setAllCaps(false);body.addView(b,new LinearLayout.LayoutParams(-1,-2));b.setOnClickListener(v->action.run());return b;}
    private EditText field(String hint,String value,boolean secret){EditText v=new EditText(this);v.setHint(UiText.get(this,hint));v.setSingleLine();v.setText(value==null?"":value);if(secret)v.setInputType(129);body.addView(v);return v;}
    private void message(String s){Toast.makeText(this,UiText.get(this,s),Toast.LENGTH_LONG).show();}
    private interface Job{void run()throws Exception;}
    private void work(Job action,Runnable success){AppDatabase.databaseWriteExecutor.execute(()->{try{action.run();runOnUiThread(()->{if(!isDestroyed())success.run();});}catch(Exception e){runOnUiThread(()->{if(!isDestroyed())new AlertDialog.Builder(this).setTitle("Chưa hoàn tất").setMessage(e.getMessage()==null?"Vui lòng thử lại":e.getMessage()).setPositiveButton("Đóng",null).show();});}});}
    private void requireUser(Runnable action){if(owner<=0){screen("Tài khoản");text("Vui lòng đăng nhập để quản lý tài khoản.");button("Đăng nhập",()->startActivity(new Intent(this,LoginActivity.class)));}else work(()->{user=db.nguoiDungDao().findNow(owner);if(user==null)throw new Exception("Tài khoản không còn tồn tại");},action);}
    private void account(){requireUser(()->{
        screen("Hồ sơ cá nhân");if(user.getAvatarUri()!=null){ImageView image=new ImageView(this);body.addView(image,new LinearLayout.LayoutParams(dp(112),dp(112)));PhotoStore.show(image,user.getAvatarUri());}
        button("Chọn ảnh đại diện",()->avatar.launch(new androidx.activity.result.PickVisualMediaRequest.Builder().setMediaType(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
        text(user.getEmail());EditText name=field("Họ tên",user.getHoTen(),false),phone=field("Số điện thoại",user.getSoDienThoai(),false);phone.setInputType(3);
        Button save = button("Lưu hồ sơ", () -> {});
        save.setOnClickListener(view -> saveProfile(save, name, phone));
        if (user.getFirebaseUid() == null) {
            button("Đổi mật khẩu",this::changePassword);
            button("Tạo mã khôi phục",()->{
            EditText password=new EditText(this);password.setInputType(129);password.setHint("Mật khẩu hiện tại");
            new AlertDialog.Builder(this).setTitle("Xác nhận mật khẩu").setView(password).setPositiveButton("Tạo mã",(d,w)->work(()->{
                if(!Passwords.verify(password.getText().toString(),user.getMatKhau()))throw new Exception("Mật khẩu hiện tại không đúng");
                String code=UUID.randomUUID().toString();user.setRecoveryHash(Passwords.hash(code));db.nguoiDungDao().update(user);
                runOnUiThread(()->new AlertDialog.Builder(this).setTitle("Lưu mã này ở nơi riêng tư").setMessage(code+"\n\nMã dùng được một lần để đặt lại mật khẩu khi quên. Tạo mã mới sẽ hủy mã cũ.").setPositiveButton("Đã lưu",null).show());
            },()->{})).setNegativeButton("Hủy",null).show();
            });
        } else {
            Button reset = button(getString(R.string.firebase_reset), () -> {});
            reset.setOnClickListener(view -> resetFirebasePassword(reset, user.getEmail(),
                    () -> message(getString(R.string.firebase_reset_sent))));
        }
        button("Đồng bộ với máy chủ",()->startActivity(open(this,"sync")));
    });}

    private void saveProfile(Button save, EditText name, EditText phone) {
        String value = name.getText().toString().trim(), number = phone.getText().toString().trim();
        String uid = user.getFirebaseUid();
        if (value.length() < 2 || (uid != null && !FirebaseProfile.validName(value))) {
            name.setError(uid == null ? "Nhập họ tên" : getString(R.string.firebase_invalid_name));
            return;
        }
        if (!FirebaseProfile.validPhone(number)) {
            phone.setError(getString(R.string.firebase_invalid_phone));
            return;
        }
        Runnable saved = () -> {
            user.setHoTen(value);
            user.setSoDienThoai(number);
            UserSession.getInstance(this).refreshUser(user);
            message(uid == null ? "Đã lưu hồ sơ" : getString(R.string.firebase_profile_saved));
        };
        if (uid == null) {
            work(() -> db.nguoiDungDao().updateProfile(owner, value, number), saved);
        } else {
            save.setEnabled(false);
            new FirebaseAccountRepository(this).saveProfile(owner, uid, value, number, firebaseResult(save, saved));
        }
    }

    private void resetFirebasePassword(Button button, String email, Runnable success) {
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            message(getString(R.string.auth_email_invalid));
            return;
        }
        button.setEnabled(false);
        new FirebaseAccountRepository(this).resetPassword(email, firebaseResult(button, success));
    }

    private FirebaseAccountRepository.Callback firebaseResult(Button button, Runnable success) {
        return new FirebaseAccountRepository.Callback() {
            @Override public void onSuccess() { finishOnScreen(success); }
            @Override public void onError(String error) { finishOnScreen(() -> new AlertDialog.Builder(FeatureActivity.this)
                    .setMessage(error).setPositiveButton(android.R.string.ok, null).show()); }
            private void finishOnScreen(Runnable action) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    button.setEnabled(true);
                    action.run();
                });
            }
        };
    }
    private boolean validPassword(EditText p){String s=p.getText().toString();if(s.length()<8||!s.matches(".*[A-Za-z].*")||!s.matches(".*[0-9].*")){p.setError("Ít nhất 8 ký tự, gồm chữ và số");return false;}return true;}
    private void changePassword(){
        screen("Đổi mật khẩu");EditText current=field("Mật khẩu hiện tại","",true),next=field("Mật khẩu mới","",true),confirm=field("Nhập lại mật khẩu mới","",true);
        button("Đổi mật khẩu",()->{if(!validPassword(next))return;if(!next.getText().toString().equals(confirm.getText().toString())){confirm.setError("Mật khẩu chưa khớp");return;}
            work(()->{if(!Passwords.verify(current.getText().toString(),user.getMatKhau()))throw new Exception("Mật khẩu hiện tại không đúng");user.setMatKhau(Passwords.hash(next.getText().toString()));db.nguoiDungDao().update(user);},()->{message("Đã đổi mật khẩu");account();});});
    }
    private void recover() {
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setContentView(R.layout.activity_forgot_password);
        EditText email = findViewById(R.id.edtForgotEmail);
        EditText code = findViewById(R.id.edtRecoveryCode);
        EditText password = findViewById(R.id.edtNewPass);
        EditText confirm = findViewById(R.id.edtConfirmPass);
        TextView sendResult = findViewById(R.id.tvResult);
        TextView resetResult = findViewById(R.id.tvResetResult);
        email.setText(getIntent().getStringExtra(EXTRA_RECOVERY_EMAIL));

        findViewById(R.id.btnBack).setOnClickListener(view -> finish());
        findViewById(R.id.tvBackToLogin).setOnClickListener(view -> finish());

        PasswordRecoveryViewModel model = new ViewModelProvider(this).get(PasswordRecoveryViewModel.class);
        Map<Action, Integer> actions = new EnumMap<>(Action.class);
        actions.put(Action.SEND_SERVER, R.id.btnSendReset);
        actions.put(Action.SEND_FIREBASE, R.id.btnSendFirebaseReset);
        actions.put(Action.RESET_LOCAL, R.id.btnConfirmReset);
        actions.put(Action.RESET_SERVER, R.id.btnConfirmEmailReset);
        actions.put(Action.RESET_FIREBASE, R.id.btnConfirmFirebaseReset);
        Map<Field, EditText> fields = new EnumMap<>(Field.class);
        fields.put(Field.EMAIL, email);
        fields.put(Field.CODE, code);
        fields.put(Field.PASSWORD, password);
        fields.put(Field.CONFIRMATION, confirm);
        if (model.firebaseAvailable()) {
            findViewById(R.id.btnSendFirebaseReset).setVisibility(View.VISIBLE);
            findViewById(R.id.btnConfirmFirebaseReset).setVisibility(View.VISIBLE);
            TextView codeLabel = findViewById(R.id.tvRecoveryCodeLabel);
            codeLabel.setText(R.string.auth_recovery_code_or_link);
        }
        actions.forEach((action, id) -> findViewById(id).setOnClickListener(view -> {
            String address = email.getText().toString();
            String recoveryCode = code.getText().toString();
            String newPassword = password.getText().toString();
            String confirmation = confirm.getText().toString();
            Runnable submit = () -> model.submit(action, address, recoveryCode, newPassword, confirmation);
            if (action.needsBackend) withBackendAccess(submit);
            else submit.run();
        }));

        model.state().observe(this, state -> {
            boolean enabled = !state.busy && !state.complete;
            actions.values().forEach(id -> findViewById(id).setEnabled(enabled));
            fields.forEach((field, input) -> {
                input.setEnabled(enabled);
                input.setError(state.field == field ? state.message : null);
            });
            EditText invalid = fields.get(state.field);
            if (invalid != null) invalid.requestFocus();
            if (state.complete) {
                code.setText("");
                password.setText("");
                confirm.setText("");
            }

            sendResult.setVisibility(View.GONE);
            resetResult.setVisibility(View.GONE);
            if (state.action != null && state.message != null && invalid == null) {
                TextView result = state.action.resetsPassword ? resetResult : sendResult;
                result.setBackgroundResource(state.error ? R.drawable.bg_login_error : R.drawable.bg_field);
                result.setTextColor(state.error ? 0xffa51d25 : getColor(R.color.green_dark));
                result.setText(UiText.get(this, state.message));
                result.setVisibility(View.VISIBLE);
                if (!state.busy) result.post(() -> result.requestRectangleOnScreen(
                        new android.graphics.Rect(0, 0, result.getWidth(), result.getHeight())));
            }
        });
    }

    private void reviews(){
        screen("Đánh giá & Ảnh đã đăng");androidx.recyclerview.widget.RecyclerView list=new androidx.recyclerview.widget.RecyclerView(this);list.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(this));body.addView(list);
        DanhGiaAdapter adapter=new DanhGiaAdapter(owner,new DanhGiaAdapter.OnReviewActionListener(){
            public void onEdit(DanhGia r){startActivity(new Intent(FeatureActivity.this,ReviewActivity.class).putExtra(DetailActivity.EXTRA_PLACE_ID,r.getIdDiadiem()).putExtra("editReview",r.getIdDanhGia()));}
            public void onDelete(DanhGia r){new AlertDialog.Builder(FeatureActivity.this).setMessage("Xóa đánh giá này?").setPositiveButton("Xóa",(d,w)->work(()->db.danhGiaDao().delete(r),()->message("Đã xóa"))).setNegativeButton("Hủy",null).show();}
        });list.setAdapter(adapter);TextView empty=text("");
        db.danhGiaDao().getByOwner(owner).observe(this,rows->{adapter.setData(rows);empty.setText(rows==null||rows.isEmpty()?"Bạn chưa đăng đánh giá nào.":"");});
    }
    private android.content.SharedPreferences prefs(){return getSharedPreferences("preferences",MODE_PRIVATE);}
    private void settings(){
        screen("Cài đặt & Thông báo");Switch reminders=new Switch(this);reminders.setText("Nhắc chuyến đi trước 1 ngày");reminders.setChecked(prefs().getBoolean("reminders",false));body.addView(reminders);
        reminders.setOnCheckedChangeListener((b,on)->{prefs().edit().putBoolean("reminders",on).apply();if(on&&android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},41);TripReminder.schedule(this,on);});
        button("Cài đặt thông báo của hệ thống",()->startActivity(new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE",getPackageName())));
        button("Quản lý địa điểm và danh mục",()->startActivity(open(this,"manage")));
        button("Xuất lịch trình CSV",()->DataExport.trips(this));
        button("Đồng bộ & Sao lưu",()->startActivity(open(this,"sync")));
        text("Dữ liệu được lưu bằng Room trên thiết bị. Đồng bộ chỉ thực hiện khi bạn bấm tải lên hoặc tải xuống.");
    }
    private void language(){

        screen("Ngôn ngữ & Tiền tệ");
        Spinner language=new Spinner(this);language.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Tiếng Việt","English"}));language.setSelection(prefs().getString("language","vi").equals("en")?1:0);body.addView(language);
        button("Áp dụng ngôn ngữ / Apply language",()->{prefs().edit().putString("language",language.getSelectedItemPosition()==1?"en":"vi").apply();startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));});
        text("Nội dung địa điểm và câu trả lời AI giữ theo dữ liệu gốc. Chọn định dạng tiền bên dưới.");
        String[] units={"VND – Đồng Việt Nam","USD – Đô la Mỹ"};Spinner currency=new Spinner(this);currency.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,units));currency.setSelection(prefs().getString("currency","VND").equals("USD")?1:0);body.addView(currency);
        EditText rate=field("Tỷ giá quy đổi VND cho 1 USD",prefs().getString("usdRate","25000"),false);rate.setInputType(8194);text("Tỷ giá do bạn nhập, chỉ dùng hiển thị tham khảo; giá gốc được lưu bằng VND.");
        button("Lưu định dạng tiền",()->{try{double r=Double.parseDouble(rate.getText().toString());if(!Double.isFinite(r)||r<=0)throw new Exception();prefs().edit().putString("currency",currency.getSelectedItemPosition()==1?"USD":"VND").putString("usdRate",String.valueOf(r)).apply();message("Đã lưu");}catch(Exception e){rate.setError("Nhập tỷ giá lớn hơn 0");}});
    }
    private void help(){screen("Trợ giúp & An toàn");text("• Tạo lịch trình: chọn điểm đến, ngày bắt đầu, ngày kết thúc, rồi nhấn Tạo lịch trình.\n• AI gợi ý từ danh sách địa điểm của ứng dụng. Giá vé và thời gian có thể thay đổi; xác nhận với điểm đến trước khi đi.\n• Ảnh: chọn tối đa 5 ảnh, giữ ảnh để bỏ trước khi gửi.\n• Mất mật khẩu: dùng mã khôi phục riêng đã tạo trong Hồ sơ.\n• Dữ liệu thiết bị: không gỡ ứng dụng khi chưa sao lưu.");button("Hướng dẫn bảo vệ dữ liệu",()->startActivity(open(this,"terms")));}
    private void terms(){screen("Điều khoản & Quyền riêng tư");text("Ứng dụng Việt Hành phục vụ lập kế hoạch du lịch.\n\nTài khoản, lịch trình, đánh giá và ảnh được lưu trên thiết bị. Mật khẩu của tài khoản thiết bị được băm với salt. Khi bật đồng bộ, dữ liệu bạn chọn được gửi đến máy chủ đã cấu hình.\n\nTin nhắn và danh sách địa điểm được gửi qua backend đến Gemini để tạo gợi ý. Không gửi mật khẩu hoặc thông tin riêng tư vào chat.\n\nQuyền vị trí chỉ dùng khi bạn yêu cầu xem vị trí hiện tại. Ứng dụng chỉ đọc ảnh mà bạn chọn. Chia sẻ dùng trình chọn ứng dụng của hệ thống.\n\nBạn có thể sửa/xóa lịch trình, đánh giá và ảnh đã đăng. Khi xóa địa điểm, các yêu thích và đánh giá liên quan cũng bị xóa sau khi xác nhận.");
        if (new FirebaseGateway(this).isAvailable()) text(getString(R.string.firebase_privacy));
    }
    private void management(){new LocalManagement(this,db,body).show();}
    private void cloud(){new CloudScreen(this,db,owner).show();}
    // Package access for companion screens sharing the same simple visual components.
    void page(String s){screen(s);} TextView label(String s){return text(s);} Button action(String s,Runnable r){return button(s,r);} EditText input(String h,String v,boolean secret){return field(h,v,secret);} LinearLayout container(){return body;}
}
