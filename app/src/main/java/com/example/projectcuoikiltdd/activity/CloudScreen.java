package com.example.projectcuoikiltdd.activity;
import android.widget.*;
import android.content.*;
import com.example.projectcuoikiltdd.CloudClient;
import com.example.projectcuoikiltdd.LocalBackup;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.ServerCatalogue;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.utils.*;
import org.json.JSONObject;
final class CloudScreen {
    private final FeatureActivity a;private final AppDatabase db;private final int owner;private boolean busy;
    CloudScreen(FeatureActivity a,AppDatabase db,int owner){this.a=a;this.db=db;this.owner=owner;}
    private interface Work{void run()throws Exception;}
    private void work(Work job) {
        a.withBackendAccess(() -> {
            if (busy || a.isFinishing() || a.isDestroyed()) return;
            busy = true;
            AppDatabase.databaseWriteExecutor.execute(() -> {
                try {
                    if (UserSession.getInstance(a).getCurrentUserId(a) != owner) {
                        throw new IllegalStateException("Tài khoản đã thay đổi. Hãy mở lại màn hình đồng bộ.");
                    }
                    job.run();
                } catch (Exception error) {
                    onScreen(() -> new androidx.appcompat.app.AlertDialog.Builder(a)
                            .setTitle("Chưa đồng bộ được")
                            .setMessage(error.getMessage() == null ? "Vui lòng thử lại" : error.getMessage())
                            .setPositiveButton("Đóng", null).show());
                } finally {
                    a.runOnUiThread(() -> busy = false);
                }
            });
        });
    }

    private void onScreen(Runnable action) {
        a.runOnUiThread(() -> {
            if (!a.isFinishing() && !a.isDestroyed()) action.run();
        });
    }

    private String requireToken() throws Exception {
        String token = CloudSession.token(a, owner);
        if (token.isEmpty()) throw new IllegalStateException("Hãy đăng nhập máy chủ trước");
        return token;
    }
    void show(){
        a.page("Đồng bộ & Sao lưu");
        a.action("Tải danh mục địa điểm từ máy chủ", () -> work(() -> {
            int added = ServerCatalogue.merge(db, CloudClient.catalogue());
            onScreen(() -> Toast.makeText(a, added == 0 ? "Danh mục đã có trên thiết bị"
                    : a.getString(R.string.catalogue_places_added, added), Toast.LENGTH_LONG).show());
        }));
        if(owner<=0){a.label("Vui lòng đăng nhập tài khoản trên thiết bị trước.");a.action("Đăng nhập",()->a.startActivity(new Intent(a,LoginActivity.class)));return;}
        a.label("Bản sao gồm hồ sơ, lịch trình, danh mục, địa điểm, yêu thích, đánh giá, ảnh và dấu chân.");
        EditText email=a.input("Email máy chủ",UserSession.getInstance(a).getUserEmail(),false),password=a.input("Mật khẩu máy chủ","",true);
        a.action("Đăng ký máy chủ",()->authenticate(email,password,true));
        a.action("Đăng nhập máy chủ",()->authenticate(email,password,false));
        a.action("Tải dữ liệu lên",()->work(()->{
            String token = requireToken();
            var remote=CloudClient.request("GET","/api/account/backup/status",null,token);
            long revision=remote.getLong("revision");
            if(revision>0){onScreen(()->new androidx.appcompat.app.AlertDialog.Builder(a).setTitle("Thay bản sao máy chủ?").setMessage("Bản sao trên máy chủ sẽ được thay bằng dữ liệu trên thiết bị hiện tại.").setPositiveButton("Tải lên",(d,w)->work(()->uploadNow(token,revision))).setNegativeButton("Hủy",null).show());}
            else uploadNow(token,0);
        }));
        a.action("Tải dữ liệu xuống",()->new androidx.appcompat.app.AlertDialog.Builder(a).setTitle("Khôi phục bản sao?").setMessage("Hồ sơ, lịch trình, đánh giá, yêu thích và dấu chân của tài khoản hiện tại sẽ được thay bằng bản sao máy chủ.").setPositiveButton("Khôi phục",(d,w)->work(()->{
            var response=CloudClient.request("GET","/api/account/backup",null,requireToken());
            String payload=response.optString("payload");if(payload.isEmpty())throw new Exception("Máy chủ chưa có bản sao");
            LocalBackup.restore(a,db,owner,new JSONObject(payload));
            UserSession.getInstance(a).refreshUser(db.nguoiDungDao().findNow(owner));
            onScreen(()->Toast.makeText(a,"Đã khôi phục dữ liệu vào Room",Toast.LENGTH_LONG).show());
        })).setNegativeButton("Hủy",null).show());
        a.action("Đăng xuất máy chủ",()->work(()->{String token=CloudSession.token(a,owner);if(!token.isEmpty())CloudClient.request("POST","/api/account/logout",new JSONObject(),token);CloudSession.clear(a,owner);a.runOnUiThread(()->Toast.makeText(a,"Đã đăng xuất máy chủ",Toast.LENGTH_SHORT).show());}));
    }
    private void authenticate(EditText email,EditText password,boolean register){String e=email.getText().toString().trim(),p=password.getText().toString();work(()->{
        // Bind each cloud account to the same verified email as the local account.
        if(!e.equalsIgnoreCase(UserSession.getInstance(a).getUserEmail()))throw new Exception("Dùng email trùng với tài khoản trên thiết bị để bảo vệ dữ liệu từng người dùng");
        JSONObject response=CloudClient.request("POST","/api/account/"+(register?"register":"login"),new JSONObject().put("email",e).put("password",p).put("name",UserSession.getInstance(a).getUserName()),null);
        CloudSession.save(a,owner,response.getString("token"),response.getString("id"));a.runOnUiThread(()->{password.setText("");Toast.makeText(a,"Đã kết nối tài khoản máy chủ",Toast.LENGTH_SHORT).show();});
    });}
    private void uploadNow(String token,long revision)throws Exception{
        String payload=db.runInTransaction(() -> LocalBackup.export(a,db,owner)).toString();
        if(payload.length()>CloudClient.MAX_BACKUP_BYTES || payload.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>CloudClient.MAX_BACKUP_BYTES)
            throw new Exception("Bản sao vượt 8 MB. Hãy giảm số ảnh hoặc dung lượng ảnh.");
        CloudClient.request("PUT","/api/account/backup",new JSONObject().put("revision",revision).put("payload",payload),token);
        a.runOnUiThread(()->Toast.makeText(a,"Đã lưu bản sao lên máy chủ",Toast.LENGTH_LONG).show());
    }
    static void signIn(androidx.appcompat.app.AppCompatActivity a,String provider){
        String state=java.util.UUID.randomUUID().toString().replace("-",""),verifier=java.util.UUID.randomUUID().toString()+java.util.UUID.randomUUID();
        a.getSharedPreferences("oauth_pending",0).edit().putString("state",state).putString("verifier",verifier).putLong("expires",System.currentTimeMillis()+600000).apply();
        AppDatabase.databaseWriteExecutor.execute(()->{try{
            String challenge=android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(java.nio.charset.StandardCharsets.US_ASCII)),android.util.Base64.URL_SAFE|android.util.Base64.NO_PADDING|android.util.Base64.NO_WRAP);
            JSONObject response=CloudClient.request("GET","/api/account/oauth/start?provider="+provider+"&appState="+state+"&challenge="+challenge,null,null);
            a.runOnUiThread(()->{try{a.startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(response.optString("url"))));}catch(Exception e){Toast.makeText(a,"Chưa có trình duyệt để đăng nhập",Toast.LENGTH_LONG).show();}});
        }catch(Exception e){a.runOnUiThread(()->new androidx.appcompat.app.AlertDialog.Builder(a).setTitle("Đăng nhập "+provider).setMessage(e.getMessage()).setPositiveButton("Đóng",null).show());}});
    }
}
