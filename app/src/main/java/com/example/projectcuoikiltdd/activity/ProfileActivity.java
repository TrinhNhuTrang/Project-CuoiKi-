package com.example.projectcuoikiltdd.activity;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.Window;

import androidx.appcompat.app.AppCompatActivity;
import com.example.projectcuoikiltdd.R;

public class ProfileActivity extends LocalizedActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        Window window = getWindow();
        window.setStatusBarColor(Color.WHITE);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);


        int owner = com.example.projectcuoikiltdd.utils.UserSession.getInstance(this).getCurrentUserId(this);
        var db = com.example.projectcuoikiltdd.data.database.AppDatabase.getDatabase(this);
        db.chuyenDiDao().getByNguoiDung(owner).observe(this, list -> ((android.widget.TextView) findViewById(R.id.profileUpcomingCount)).setText(String.valueOf(list == null ? 0 : list.size())));
        db.yeuThichDao().getDanhSachYeuThich(owner).observe(this, list -> ((android.widget.TextView) findViewById(R.id.profileFavoriteCount)).setText(String.valueOf(list == null ? 0 : list.size())));

        bindMenu((android.view.ViewGroup)findViewById(android.R.id.content));
        db.danhGiaDao().getByOwner(owner).observe(this,rows->((android.widget.TextView)findViewById(R.id.profilePostedReviewCount)).setText(String.valueOf(rows==null?0:rows.size())));
        db.diaDiemDao().getAll().observe(this,places->{
            java.util.Set<String> provinces=new java.util.HashSet<>();
            java.util.Set<String> visited=getSharedPreferences("visited_"+owner,MODE_PRIVATE).getStringSet("ids",java.util.Collections.emptySet());
            if(places!=null)for(var p:places)if(visited.contains(String.valueOf(p.getIdDiadiem()))){String[] address=p.getDiaChi().split(",");provinces.add(address[address.length-1].trim());}
            ((android.widget.TextView)findViewById(R.id.profileProvinceCount)).setText(String.valueOf(provinces.size()));
        });
        findViewById(R.id.imgAvatar).setOnClickListener(v->startActivity(FeatureActivity.open(this,"account")));
        findViewById(R.id.tvName).setOnClickListener(v->startActivity(FeatureActivity.open(this,"account")));
        setupBottomNavigation();
        findViewById(R.id.btnLogout).setOnClickListener(view -> {
            var session = com.example.projectcuoikiltdd.utils.UserSession.getInstance(this);
            Intent intent = new Intent(this, LoginActivity.class);
            if (session.isLoggedIn()) {
                session.logout();
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            }
            startActivity(intent);
        });
    }

    @Override protected void onResume() {
        super.onResume();

        var session = com.example.projectcuoikiltdd.utils.UserSession.getInstance(this);
        int owner=session.getCurrentUserId(this);
        java.util.Set<String> visited=new java.util.HashSet<>(getSharedPreferences("visited_"+owner,MODE_PRIVATE).getStringSet("ids",java.util.Collections.emptySet()));
        com.example.projectcuoikiltdd.data.database.AppDatabase.databaseWriteExecutor.execute(()->{
            java.util.Set<String> provinces=new java.util.HashSet<>();
            for(var place:com.example.projectcuoikiltdd.data.database.AppDatabase.getDatabase(this).diaDiemDao().getAllNow())
                if(visited.contains(String.valueOf(place.getIdDiadiem()))){String[] parts=place.getDiaChi().split(",");provinces.add(parts[parts.length-1].trim());}
            runOnUiThread(()->{if(!isDestroyed())((android.widget.TextView)findViewById(R.id.profileProvinceCount)).setText(String.valueOf(provinces.size()));});
        });
        android.widget.TextView name = findViewById(R.id.tvName), email = findViewById(R.id.tvEmail);
        name.setVisibility(View.VISIBLE); email.setVisibility(View.VISIBLE);
        name.setText(session.getUserName());

        if(session.isLoggedIn())com.example.projectcuoikiltdd.data.database.AppDatabase.getDatabase(this).nguoiDungDao().getById(session.getCurrentUserId(this)).observe(this,user->{
            if(user!=null&&user.getAvatarUri()!=null)com.example.projectcuoikiltdd.utils.PhotoStore.show(findViewById(R.id.imgAvatar),user.getAvatarUri());
        });
        email.setText(session.isLoggedIn() ? session.getUserEmail() : "Đăng nhập để quản lý tài khoản của bạn");
        ((android.widget.TextView) findViewById(R.id.profileAuthLabel)).setText(session.isLoggedIn() ? "Đăng xuất tài khoản" : "Đăng nhập");
    }


    private void bindMenu(android.view.ViewGroup root){
        for(int i=0;i<root.getChildCount();i++){
            android.view.View v=root.getChildAt(i);
            if(v instanceof android.widget.TextView){
                String label=com.example.projectcuoikiltdd.utils.UiText.original(this,((android.widget.TextView)v).getText().toString());String page=null;
                if(label.contains("Hồ sơ cá nhân"))page="account";
                else if(label.contains("Đánh giá &"))page="reviews";
                else if(label.contains("Cài đặt ứng dụng"))page="settings";
                else if(label.contains("Ngôn ngữ"))page="language";
                else if(label.contains("Trung tâm trợ giúp"))page="help";
                else if(label.contains("Điều khoản"))page="terms";
                if(page!=null){String target=page;((android.view.View)v.getParent()).setOnClickListener(w->startActivity(FeatureActivity.open(this,target)));}
                else if(label.contains("Chuyến đi của tôi"))((android.view.View)v.getParent()).setOnClickListener(w->startActivity(new Intent(this,LichTrinhActivity.class)));
                else if(label.contains("Địa điểm yêu thích"))((android.view.View)v.getParent()).setOnClickListener(w->startActivity(new Intent(this,DiaDiemYeuThichActivity.class)));
                else if(label.contains("Bản đồ dấu chân"))((android.view.View)v.getParent()).setOnClickListener(w->startActivity(new Intent(this,MapsActivity.class).putExtra("visitedOnly",true)));
            }
            if(v instanceof android.view.ViewGroup)bindMenu((android.view.ViewGroup)v);
        }
    }
    private void setupBottomNavigation() {
        View navHome = findViewById(R.id.navHome);
        if (navHome != null) {
            navHome.setOnClickListener(v -> {
                Intent intent = new Intent(this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                overridePendingTransition(0, 0);
                finish();
            });
        }

        View navPlace = findViewById(R.id.navPlace);
        if (navPlace != null) {
            navPlace.setOnClickListener(v -> {
                Intent intent = new Intent(this, TimKiemActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                overridePendingTransition(0, 0);
            });
        }

        View navItinerary = findViewById(R.id.navItinerary);
        if (navItinerary != null) {
            navItinerary.setOnClickListener(v -> {
                startActivity(new Intent(this, LichTrinhActivity.class));
                overridePendingTransition(0, 0);
            });
        }

        View navFavorite = findViewById(R.id.navFavorite);
        if (navFavorite != null) {
            navFavorite.setOnClickListener(v -> {
                startActivity(new Intent(this, DiaDiemYeuThichActivity.class));
                overridePendingTransition(0, 0);
            });
        }
    }
}
