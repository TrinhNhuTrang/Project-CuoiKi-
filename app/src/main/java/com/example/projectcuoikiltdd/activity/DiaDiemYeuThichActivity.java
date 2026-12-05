package com.example.projectcuoikiltdd.activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;
import com.example.projectcuoikiltdd.adapter.DiaDiemAdapter;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.DiaDiem;
import com.example.projectcuoikiltdd.utils.UserSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
public class DiaDiemYeuThichActivity extends LocalizedActivity {
    private List<DiaDiem> places = new ArrayList<>();
    private DiaDiemAdapter adapter;
    private final java.util.Map<Integer, String> categories = new java.util.HashMap<>();
    private int filter;
    private boolean sortByName;
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved); setContentView(R.layout.activity_dia_diem_yeu_thich);
        if (saved != null) { filter = saved.getInt("category"); sortByName = saved.getBoolean("sortByName"); }
        findViewById(R.id.favoriteDiscover).setOnClickListener(v -> startActivity(new Intent(this, TimKiemActivity.class)));
        BottomNavigation.setup(this, findViewById(R.id.bottom_navigation), R.id.nav_favorite);
        adapter = new DiaDiemAdapter(false, place -> startActivity(new Intent(this, DetailActivity.class).putExtra(DetailActivity.EXTRA_PLACE_ID, place.getIdDiadiem())));
        ((RecyclerView) findViewById(R.id.favoritePlaces)).setAdapter(adapter);
        findViewById(R.id.favoritePlacesPlaceholder).setVisibility(View.GONE);
        AppDatabase.getDatabase(this).danhMucDao().getAll().observe(this, values -> {
            categories.clear();
            if (values != null) for (var value : values) categories.put(value.getIdDanhMuc(), normalized(value.getTenDanhMuc()));
            applyFilters();
        });
        int[] tabs = {R.id.tabAll, R.id.tabNature, R.id.tabIsland, R.id.tabCaoNguyen};
        for (int index = 0; index < tabs.length; index++) {
            final int selected = index; findViewById(tabs[index]).setOnClickListener(v -> { filter = selected; applyFilters(); });
        }
        findViewById(R.id.btnSort).setOnClickListener(v -> {
            androidx.appcompat.widget.PopupMenu popup = new androidx.appcompat.widget.PopupMenu(this, v);
            popup.getMenu().add(0, 1, 0, "Mới lưu gần đây"); popup.getMenu().add(0, 2, 1, "Tên A–Z");
            popup.setOnMenuItemClickListener(item -> { sortByName = item.getItemId() == 2; applyFilters(); return true; }); popup.show();
        });
        ((EditText) findViewById(R.id.edtSearch)).addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int a,int b,int c) {}
            public void afterTextChanged(android.text.Editable e) {}
            public void onTextChanged(CharSequence s,int a,int b,int c) { applyFilters(); }
        });
        AppDatabase.getDatabase(this).yeuThichDao().getDanhSachYeuThich(UserSession.getInstance(this).getCurrentUserId(this)).observe(this, values -> {
            places = values == null ? new ArrayList<>() : values; applyFilters();
        });
    }
    private void applyFilters() {
        String query = normalized(((EditText) findViewById(R.id.edtSearch)).getText().toString());
        List<DiaDiem> result = new ArrayList<>();
        for (DiaDiem place : places) {
            String text = normalized(place.getTenDiaDiem() + " " + place.getDiaChi() + " " + place.getMoTa());
            String type = categories.getOrDefault(place.getIdDanhMuc(), "");
            boolean category = filter == 0 || (filter == 1 && type.contains("thien nhien"))
                    || (filter == 2 && type.contains("bien"))
                    || (filter == 3 && (text.contains("cao nguyen") || text.contains("da lat") || text.contains("lam dong")));
            if (category && text.contains(query)) result.add(place);
        }
        if (sortByName) result.sort(java.util.Comparator.comparing(place -> normalized(place.getTenDiaDiem())));
        adapter.setData(result);
        ((TextView) findViewById(R.id.favoriteCount)).setText(places.size() + " địa điểm");
        ((TextView) findViewById(R.id.favoriteSummary)).setText(result.isEmpty() ? "Chưa có địa điểm yêu thích phù hợp." : "Tìm thấy " + result.size() + " địa điểm yêu thích.");
        ((TextView) findViewById(R.id.btnSort)).setText(sortByName ? "Sắp xếp: Tên A–Z ▾" : getString(R.string.favorite_sort_recent));
        int[] tabs = {R.id.tabAll, R.id.tabNature, R.id.tabIsland, R.id.tabCaoNguyen};
        for (int i = 0; i < tabs.length; i++) findViewById(tabs[i]).setSelected(i == filter);
    }
    private String normalized(String value) { return java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replace('đ','d').trim(); }
    @Override protected void onSaveInstanceState(Bundle state) { super.onSaveInstanceState(state); state.putInt("category",filter); state.putBoolean("sortByName",sortByName); }
}
