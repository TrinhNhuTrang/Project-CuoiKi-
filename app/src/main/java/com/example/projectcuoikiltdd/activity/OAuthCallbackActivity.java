package com.example.projectcuoikiltdd.activity;
import android.os.Bundle;
import android.content.Intent;
import androidx.appcompat.app.AppCompatActivity;
import com.example.projectcuoikiltdd.CloudClient;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.NguoiDung;
import com.example.projectcuoikiltdd.utils.*;
public class OAuthCallbackActivity extends LocalizedActivity {
    @Override public void onCreate(Bundle state){
        super.onCreate(state);android.widget.TextView status=new android.widget.TextView(this);status.setText("Đang xác minh đăng nhập…");status.setPadding(32,100,32,32);setContentView(status);
        android.net.Uri uri=getIntent().getData();var prefs=getSharedPreferences("oauth_pending",0);
        String expected=prefs.getString("state",""),verifier=prefs.getString("verifier","");long expires=prefs.getLong("expires",0);prefs.edit().clear().apply();
        if(uri==null||!"viethanh".equals(uri.getScheme())||!"auth".equals(uri.getHost())||expected.isEmpty()||!expected.equals(uri.getQueryParameter("state"))||expires<System.currentTimeMillis()||uri.getQueryParameter("code")==null){status.setText("Đăng nhập đã hủy hoặc phiên không hợp lệ.");status.setOnClickListener(v->finish());return;}
        String code=uri.getQueryParameter("code");
        AppDatabase.databaseWriteExecutor.execute(()->{try{
            var response=CloudClient.request("POST","/api/account/oauth/exchange",new org.json.JSONObject().put("code",code).put("verifier",verifier),null);
            var db=AppDatabase.getDatabase(this);String email=response.getString("email");
            NguoiDung user=db.nguoiDungDao().getByEmail(email);
            if (user != null && user.getFirebaseUid() != null) {
                throw new IllegalStateException(getString(R.string.firebase_login_required));
            }
            if(user==null){user=new NguoiDung(response.getString("name"),email,Passwords.hash(java.util.UUID.randomUUID().toString()),"");user.setIdNguoiDung((int)db.nguoiDungDao().insert(user));}
            CloudSession.save(this,user.getIdNguoiDung(),response.getString("token"),response.getString("id"));UserSession.getInstance(this).saveUser(this,user);
            runOnUiThread(()->{startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));finish();});
        }catch(Exception e){runOnUiThread(()->{status.setText("Chưa đăng nhập được. "+e.getMessage());status.setOnClickListener(v->finish());});}});
    }
}
