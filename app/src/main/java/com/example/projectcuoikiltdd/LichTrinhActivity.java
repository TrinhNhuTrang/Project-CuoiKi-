package com.example.projectcuoikiltdd;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.projectcuoikiltdd.adapter.ChuyenDiAdapter;
import com.example.projectcuoikiltdd.data.entity.ChuyenDi;
import com.example.projectcuoikiltdd.utils.UserSession;
import com.example.projectcuoikiltdd.viewmodel.ChuyenDiViewModel;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class LichTrinhActivity extends AppCompatActivity {
    private static final String STATE_MONTH = "calendarMonth";
    private static final String STATE_DAY = "calendarDay";
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    private MonthCalendar calendar;
    private Calendar selectedDay;

    private RecyclerView recyclerViewTrips;
    private TextView tvFilterLabel;
    private ChuyenDiAdapter adapter;
    private ChuyenDiViewModel viewModel;
    private UserSession userSession;
    private List<ChuyenDi> allTrips;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_lich_trinh);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0);
            return insets;
        });

        userSession = UserSession.getInstance(this);
        viewModel = new ViewModelProvider(this).get(ChuyenDiViewModel.class);

        findViewById(R.id.btn_tao_chuyen_di).setOnClickListener(v ->
                startActivity(new Intent(this, TaoChuyenDiActivity.class)));
        findViewById(R.id.itineraryDiscover).setOnClickListener(v ->
                startActivity(new Intent(this, TimKiemActivity.class)));
        View imgAvatar = findViewById(R.id.img_avatar);
        if (imgAvatar != null) {
            imgAvatar.setOnClickListener(v ->
                    startActivity(new Intent(this, ProfileActivity.class)));
        }

        View btnFilterTrips = findViewById(R.id.btn_filter_trips);
        if (btnFilterTrips != null) {
            btnFilterTrips.setOnClickListener(v -> {
                selectedDay = null;
                showCalendarSelection(calendar.getVisibleMonth());
                filterTripsBySelectedDay(null);
            });
        }


        setupRecyclerView();
        setupCalendar(savedInstanceState);
        observeTrips();

        BottomNavigation.setup(this, findViewById(R.id.bottom_navigation), R.id.nav_itinerary);
    }

    private void setupRecyclerView() {
        recyclerViewTrips = findViewById(R.id.itineraryTrips);
        tvFilterLabel = findViewById(R.id.tv_filter_label);

        if (recyclerViewTrips != null) {
            recyclerViewTrips.setLayoutManager(new LinearLayoutManager(this));
            adapter = new ChuyenDiAdapter(this::onEditTrip, this::onConfirmDeleteTrip);
            recyclerViewTrips.setAdapter(adapter);
        }
    }

    private void observeTrips() {
        int currentUserId = userSession.getCurrentUserId(this);
        viewModel.getByNguoiDung(currentUserId).observe(this, tripList -> {
            allTrips = tripList;
            if (adapter != null) {
                adapter.setTripList(tripList);
            }
            if (calendar != null) {
                calendar.setTripList(tripList);
            }
            if (tvFilterLabel != null) {
                int count = tripList != null ? tripList.size() : 0;
                tvFilterLabel.setText("Tất cả (" + count + ")");
            }
            if (selectedDay != null) {
                filterTripsBySelectedDay(selectedDay);
            }
        });
    }

    private void filterTripsBySelectedDay(Calendar day) {
        if (allTrips == null || adapter == null) return;
        if (day == null) {
            adapter.setTripList(allTrips);
            if (tvFilterLabel != null) {
                tvFilterLabel.setText("Tất cả (" + allTrips.size() + ")");
            }
            return;
        }

        long dayTime = day.getTimeInMillis();
        List<ChuyenDi> filtered = new ArrayList<>();
        for (ChuyenDi trip : allTrips) {
            if (trip.getNgayBatDau() <= 0 || trip.getNgayKetThuc() <= 0) continue;
            Calendar sCal = new GregorianCalendar(UTC, Locale.ROOT);
            sCal.setTimeInMillis(trip.getNgayBatDau());
            sCal.set(Calendar.HOUR_OF_DAY, 0);
            sCal.set(Calendar.MINUTE, 0);
            sCal.set(Calendar.SECOND, 0);
            sCal.set(Calendar.MILLISECOND, 0);

            Calendar eCal = new GregorianCalendar(UTC, Locale.ROOT);
            eCal.setTimeInMillis(trip.getNgayKetThuc());
            eCal.set(Calendar.HOUR_OF_DAY, 23);
            eCal.set(Calendar.MINUTE, 59);
            eCal.set(Calendar.SECOND, 59);
            eCal.set(Calendar.MILLISECOND, 999);

            if (dayTime >= sCal.getTimeInMillis() && dayTime <= eCal.getTimeInMillis()) {
                filtered.add(trip);
            }
        }

        adapter.setTripList(filtered);
        if (tvFilterLabel != null) {
            int dayNumber = day.get(Calendar.DAY_OF_MONTH);
            int monthNumber = day.get(Calendar.MONTH) + 1;
            tvFilterLabel.setText("Ngày " + dayNumber + "/" + monthNumber + " (" + filtered.size() + ")");
        }
    }

    private void onEditTrip(ChuyenDi trip) {
        if (trip == null) return;
        Intent intent = new Intent(this, TaoChuyenDiActivity.class);
        intent.putExtra(TaoChuyenDiActivity.EXTRA_TRIP_ID, trip.getIdChuyenDi());
        startActivity(intent);
    }

    private void onConfirmDeleteTrip(ChuyenDi trip) {
        if (trip == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Xóa chuyến đi")
                .setMessage("Bạn có chắc chắn muốn xóa chuyến đi '" + (trip.getTenChuyenDi() != null ? trip.getTenChuyenDi() : "") + "'?")
                .setPositiveButton("Xóa", (dialog, which) -> {
                    viewModel.delete(trip);
                    Toast.makeText(LichTrinhActivity.this, "Đã xóa chuyến đi!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void setupCalendar(Bundle state) {
        calendar = new MonthCalendar(findViewById(R.id.tv_month_year),
                findViewById(R.id.itineraryCalendarDays), findViewById(R.id.btn_prev_month),
                findViewById(R.id.btn_next_month), day -> {
                    selectedDay = day;
                    showCalendarSelection(day);
                    filterTripsBySelectedDay(day);
                });

        Calendar today = MonthCalendar.today();
        TextView todayLegend = findViewById(R.id.itineraryTodayLegend);
        todayLegend.setText(getString(R.string.trip_calendar_today,
                today.get(Calendar.DAY_OF_MONTH), today.get(Calendar.MONTH) + 1));

        selectedDay = MonthCalendar.restoreDate(state, STATE_DAY);
        Calendar month = MonthCalendar.restoreDate(state, STATE_MONTH);
        showCalendarSelection(month != null ? month : today);
    }

    private void showCalendarSelection(Calendar month) {
        calendar.show(month, selectedDay, null);
        TextView selectedLegend = findViewById(R.id.tv_legend_selected);
        TextView viewingDate = findViewById(R.id.tv_viewing_date);
        viewingDate.setVisibility(selectedDay == null ? View.GONE : View.VISIBLE);
        if (selectedDay != null) {
            int day = selectedDay.get(Calendar.DAY_OF_MONTH);
            int monthNumber = selectedDay.get(Calendar.MONTH) + 1;
            selectedLegend.setText(getString(R.string.trip_calendar_selected, day, monthNumber));
            viewingDate.setText(getString(R.string.trip_calendar_viewing_date, day, monthNumber));
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        MonthCalendar.saveDate(outState, STATE_MONTH, calendar.getVisibleMonth());
        MonthCalendar.saveDate(outState, STATE_DAY, selectedDay);
    }
}
