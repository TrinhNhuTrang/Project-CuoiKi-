package com.example.projectcuoikiltdd.activity;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;

import com.example.projectcuoikiltdd.adapter.DanhGiaAdapter;
import com.example.projectcuoikiltdd.adapter.DiaDiemAdapter;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.entity.DanhGia;
import com.example.projectcuoikiltdd.data.entity.DiaDiem;
import com.example.projectcuoikiltdd.utils.UserSession;
import com.example.projectcuoikiltdd.viewmodel.DanhGiaViewModel;
import com.example.projectcuoikiltdd.viewmodel.DiaDiemViewModel;
import com.google.android.gms.maps.model.LatLng;
import java.text.NumberFormat;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class DetailActivity extends LocalizedActivity {
    public static final String EXTRA_PLACE_ID = "place_id";
    public static final String EXTRA_PLACE_NAME = "place_name";
    public static final String EXTRA_PLACE_ADDRESS = "place_address";
    public static final String EXTRA_PLACE_DESCRIPTION = "place_description";
    public static final String EXTRA_PLACE_PRICE = "place_price";
    public static final String EXTRA_PLACE_LATITUDE = "place_latitude";
    public static final String EXTRA_PLACE_LONGITUDE = "place_longitude";

    private int placeId = -1;
    private DiaDiem currentPlace;
    private boolean favorite, favoriteBusy;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnBackTop).setOnClickListener(v -> finish());

        placeId = getIntent().getIntExtra(EXTRA_PLACE_ID, -1);

        setupFavorite();
        bindShare((android.view.ViewGroup)findViewById(android.R.id.content));
        setupVisited();

        // Chuyển sang màn Đánh giá mang theo ID địa điểm
        findViewById(R.id.tabReview).setOnClickListener(v -> openReviewScreen());
        findViewById(R.id.placeRating).setOnClickListener(v -> openReviewScreen());

        // Nút thêm vào lịch trình -> chuyển sang TaoChuyenDiActivity kèm tên địa điểm
        findViewById(R.id.btnAddPlan).setOnClickListener(v -> {
            Intent intent = new Intent(DetailActivity.this, TaoChuyenDiActivity.class);

            intent.putExtra(EXTRA_PLACE_ID,placeId);
            intent.putExtra(EXTRA_PLACE_NAME,((TextView)findViewById(R.id.placeName)).getText().toString());
            intent.putExtra(EXTRA_PLACE_ADDRESS,((TextView)findViewById(R.id.placeAddress)).getText().toString());
            startActivity(intent);
            Toast.makeText(this, "Chuyển sang tạo lịch trình cho điểm đến này", Toast.LENGTH_SHORT).show();
        });

        DiaDiemViewModel diaDiemViewModel = new ViewModelProvider(this).get(DiaDiemViewModel.class);
        DanhGiaViewModel danhGiaViewModel = new ViewModelProvider(this).get(DanhGiaViewModel.class);

        if (placeId != -1) {
            diaDiemViewModel.getById(placeId).observe(this, diaDiem -> {
                if (diaDiem != null) {
                    currentPlace = diaDiem;
                    bindPlaceData(diaDiem);
                } else {
                    bindMapButton(null, null, null);
                }
            });

            // Cập nhật điểm trung bình & số lượng đánh giá theo thời gian thực
            TextView tvRating = findViewById(R.id.placeRating);
            TextView tvRatingCount = findViewById(R.id.placeRatingCount);

            danhGiaViewModel.getDiemTrungBinh(placeId).observe(this, avg -> {
                if (avg != null && avg > 0) {
                    tvRating.setText(String.format(Locale.US, "⭐ %.1f", avg));
                } else {
                    tvRating.setText("⭐ Chưa có");
                }
            });

            danhGiaViewModel.getSoLuongDanhGia(placeId).observe(this, count -> {
                int total = count != null ? count : 0;
                tvRatingCount.setText(total + " đánh giá");
            });

            // Hiển thị danh sách đánh giá nổi bật ngay trên màn Detail
            RecyclerView rvHighlights = findViewById(R.id.placeReviewHighlights);
            DanhGiaAdapter highlightAdapter = new DanhGiaAdapter(com.example.projectcuoikiltdd.utils.UserSession.getInstance(this).getCurrentUserId(this), new DanhGiaAdapter.OnReviewActionListener() {
                @Override public void onEdit(DanhGia danhGia) { openReviewScreen(); }
                @Override public void onDelete(DanhGia danhGia) { danhGiaViewModel.delete(danhGia); }
            });
            rvHighlights.setAdapter(highlightAdapter);
            danhGiaViewModel.getByDiaDiem(placeId).observe(this, highlightAdapter::setData);
        } else {
            // Dự phòng nếu mở từ Intent truyền chuỗi trực tiếp
            Intent place = getIntent();
            String name = place.getStringExtra(EXTRA_PLACE_NAME);
            String address = place.getStringExtra(EXTRA_PLACE_ADDRESS);
            ((TextView) findViewById(R.id.placeName)).setText(name);
            ((TextView) findViewById(R.id.placeAddress)).setText(address);
            ((TextView) findViewById(R.id.placeDescription)).setText(place.getStringExtra(EXTRA_PLACE_DESCRIPTION));

            ((TextView) findViewById(R.id.placePrice)).setText(R.string.chat_price_unknown);
            ((TextView) findViewById(R.id.placePriceUnit)).setText("");

            double suppliedPrice = place.getDoubleExtra(EXTRA_PLACE_PRICE, Double.NaN);
            if (Double.isFinite(suppliedPrice) && suppliedPrice >= 0) {
                double ticketPrice = place.getDoubleExtra(EXTRA_PLACE_PRICE, 0);
                TextView tvPrice = findViewById(R.id.placePrice);
                TextView tvPriceUnit = findViewById(R.id.placePriceUnit);
                if (tvPrice != null && tvPriceUnit != null) {
                    if (ticketPrice <= 0) {
                        tvPrice.setText("Miễn phí");
                        tvPriceUnit.setText("Vé tham quan");
                    } else {
                        NumberFormat nf = NumberFormat.getInstance(new Locale("vi", "VN"));
                        tvPrice.setText(com.example.projectcuoikiltdd.utils.Money.format(this,ticketPrice));
                        tvPriceUnit.setText("Giá vé / người");
                    }
                }
            }

            double latitude = place.getDoubleExtra(EXTRA_PLACE_LATITUDE, Double.NaN);
            double longitude = place.getDoubleExtra(EXTRA_PLACE_LONGITUDE, Double.NaN);
            LatLng location = null;
            if (latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180
                    && (latitude != 0 || longitude != 0)) {
                location = new LatLng(latitude, longitude);
            }
            bindMapButton(location, name, address);
        }
    }


    private void bindShare(android.view.ViewGroup root){
        for(int i=0;i<root.getChildCount();i++){android.view.View v=root.getChildAt(i);if(v instanceof ImageView){
            android.graphics.drawable.Drawable icon=((ImageView)v).getDrawable();
            // Share icons have the dedicated content description added in XML.
            if(v.getContentDescription()!=null && "Chia sẻ địa điểm".equals(com.example.projectcuoikiltdd.utils.UiText.original(this,v.getContentDescription().toString())))v.setOnClickListener(w->startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,((TextView)findViewById(R.id.placeName)).getText()+"\n"+((TextView)findViewById(R.id.placeAddress)).getText()+"\n"+((TextView)findViewById(R.id.placeDescription)).getText()),"Chia sẻ địa điểm")));
        }if(v instanceof android.view.ViewGroup)bindShare((android.view.ViewGroup)v);}
    }
    private void setupVisited() {
        if (placeId <= 0) return;
        Button button = findViewById(R.id.btnMarkVisited);
        int owner = UserSession.getInstance(this).getCurrentUserId(this);
        var preferences = getSharedPreferences("visited_" + owner, MODE_PRIVATE);
        String id = String.valueOf(placeId);
        button.setText(preferences.getStringSet("ids", Collections.emptySet()).contains(id)
                ? R.string.place_marked_visited : R.string.place_mark_visited);
        button.setVisibility(View.VISIBLE);
        button.setOnClickListener(view -> {
            Set<String> visited = new HashSet<>(preferences.getStringSet("ids", Collections.emptySet()));
            boolean marked = visited.add(id);
            if (!marked) visited.remove(id);
            preferences.edit().putStringSet("ids", visited).apply();
            button.setText(marked ? R.string.place_marked_visited : R.string.place_mark_visited);
        });
    }

    private void setupFavorite() {
        ImageView heart = findViewById(R.id.btnHeart);
        if (placeId <= 0) { heart.setVisibility(android.view.View.GONE); return; }
        int owner = com.example.projectcuoikiltdd.utils.UserSession.getInstance(this).getCurrentUserId(this);
        var database = com.example.projectcuoikiltdd.data.database.AppDatabase.getDatabase(this);
        database.yeuThichDao().isYeuThich(owner, placeId).observe(this, value -> {
            favorite = Boolean.TRUE.equals(value);
            heart.setImageResource(favorite ? R.drawable.ic_heart_filled : R.drawable.ic_heart_outline);
            heart.setContentDescription(favorite ? "Bỏ yêu thích" : "Thêm yêu thích");
        });
        heart.setOnClickListener(view -> {
            if (!com.example.projectcuoikiltdd.utils.UserSession.getInstance(this).isLoggedIn()) {
                startActivity(new Intent(this, LoginActivity.class)); return;
            }
            if (favoriteBusy || currentPlace == null) return;
            favoriteBusy = true; heart.setEnabled(false);
            boolean remove = favorite;
            com.example.projectcuoikiltdd.data.database.AppDatabase.databaseWriteExecutor.execute(() -> {
                String failure = null;
                try { if (remove) database.yeuThichDao().remove(owner, placeId); else database.yeuThichDao().addOnce(owner, placeId); }
                catch (RuntimeException invalid) { failure = "Chưa lưu được yêu thích. Vui lòng thử lại."; }
                String message = failure;
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    favoriteBusy = false; heart.setEnabled(true);
                    if (message != null) Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
                });
            });
        });
    }

    private void bindPlaceData(DiaDiem diaDiem) {
        ((TextView) findViewById(R.id.placeName)).setText(diaDiem.getTenDiaDiem());
        ((TextView) findViewById(R.id.placeAddress)).setText("📍 " + diaDiem.getDiaChi());
        ((TextView) findViewById(R.id.placeDescription)).setText(diaDiem.getMoTa());
        ((TextView) findViewById(R.id.placeBadge)).setText("🌿 ĐIỂM ĐẾN VIỆT HÀNH");
        ((TextView) findViewById(R.id.placeVisitDuration)).setText("Chưa có dữ liệu thời gian tham quan");

        TextView tvPrice = findViewById(R.id.placePrice);
        TextView tvPriceUnit = findViewById(R.id.placePriceUnit);
        if (diaDiem.getGiaVe() < 0) {
            tvPrice.setText("Chưa có giá vé");
            tvPriceUnit.setText("Vé tham quan");
        } else if (diaDiem.getGiaVe() == 0) {
            tvPrice.setText("Miễn phí");
            tvPriceUnit.setText("Vé tham quan");
        } else {
            NumberFormat nf = NumberFormat.getInstance(new Locale("vi", "VN"));
            tvPrice.setText(com.example.projectcuoikiltdd.utils.Money.format(this,diaDiem.getGiaVe()));
            tvPriceUnit.setText("Giá vé / người");
        }

        ImageView imgCover = findViewById(R.id.placeCover);
        imgCover.setImageResource(DiaDiemAdapter.resolveImageRes(this, diaDiem.getHinhAnh(), diaDiem.getTenDiaDiem()));

        LatLng location = null;
        if (diaDiem.hasCoordinates()) {
            location = new LatLng(diaDiem.getViDo(), diaDiem.getKinhDo());
        }
        bindMapButton(location, diaDiem.getTenDiaDiem(), diaDiem.getDiaChi());
    }

    private void bindMapButton(LatLng location, String name, String address) {
        View button = findViewById(R.id.placeOpenMap);
        button.setVisibility(location == null ? View.GONE : View.VISIBLE);
        findViewById(R.id.placeMapUnavailable).setVisibility(location == null ? View.VISIBLE : View.GONE);
        button.setOnClickListener(location == null ? null
                : view -> startActivity(PlaceMapActivity.intentFor(this, location, name, address)));
    }

    private void openReviewScreen() {
        if(placeId<=0){Toast.makeText(this,"Địa điểm này chưa được lưu trên thiết bị để đánh giá.",Toast.LENGTH_LONG).show();return;}
        Intent intent = new Intent(DetailActivity.this, ReviewActivity.class);
        intent.putExtra(EXTRA_PLACE_ID, placeId);
        startActivity(intent);
    }
}
