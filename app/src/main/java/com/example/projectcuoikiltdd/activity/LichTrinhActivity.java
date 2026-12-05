package com.example.projectcuoikiltdd.activity;

import android.content.Intent;
import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.adapter.ChuyenDiAdapter;
import com.example.projectcuoikiltdd.data.entity.ChuyenDi;
import com.example.projectcuoikiltdd.utils.UserSession;
import com.example.projectcuoikiltdd.viewmodel.ChuyenDiViewModel;

import java.util.Calendar;

public class LichTrinhActivity extends LocalizedActivity {
    private static final String STATE_MONTH = "calendarMonth";
    private static final String STATE_DAY = "calendarDay";

    private java.util.List<ChuyenDi> trips=new java.util.ArrayList<>();
    private MonthCalendar calendar;
    private Calendar selectedDay;

    private RecyclerView recyclerViewTrips;
    private TextView tvFilterLabel;
    private ChuyenDiAdapter adapter;
    private ChuyenDiViewModel viewModel;
    private UserSession userSession;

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
        findViewById(R.id.img_avatar).setOnClickListener(v ->
                startActivity(new Intent(this, ProfileActivity.class)));

        findViewById(R.id.itineraryChat).setOnClickListener(v -> startActivity(new Intent(this, ChatActivity.class)));
        setupRecyclerView();
        setupCalendar(savedInstanceState);
        observeTrips();

        BottomNavigation.setup(this, findViewById(R.id.bottom_navigation), R.id.nav_itinerary);
    }

    private void setupRecyclerView() {
        recyclerViewTrips = findViewById(R.id.itineraryTrips);
        tvFilterLabel = findViewById(R.id.tv_filter_label);
        findViewById(R.id.btn_filter_trips).setOnClickListener(this::showTripFilter);

        if (recyclerViewTrips != null) {
            recyclerViewTrips.setLayoutManager(new LinearLayoutManager(this));
            adapter = new ChuyenDiAdapter(
                    trip -> startActivity(ChiTietChuyenDiActivity.openSaved(this, trip.getIdChuyenDi())),
                    this::onEditTrip, this::onConfirmDeleteTrip);
            recyclerViewTrips.setAdapter(adapter);
        }
    }

    private void observeTrips() {
        int currentUserId = userSession.getCurrentUserId(this);
        viewModel.getByNguoiDung(currentUserId).observe(this, tripList -> {
            trips=tripList==null?new java.util.ArrayList<>():tripList;
            applyDateFilter();
            calendar.setHighlights(day->trips.stream().anyMatch(trip->overlaps(trip,day)));
            showCalendarSelection(calendar.getVisibleMonth());
        });
    }


    private void showTripFilter(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, getString(R.string.plan_all_trips, trips.size()));
        menu.getMenu().add(0, 2, 1, R.string.trip_filter_pick_date);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                selectedDay = null;
                applyDateFilter();
                showCalendarSelection(calendar.getVisibleMonth());
                return true;
            }
            if (item.getItemId() == 2) {
                Calendar initial = selectedDay != null ? selectedDay : MonthCalendar.today();
                new DatePickerDialog(this, (picker, year, month, day) ->
                        selectDay(MonthCalendar.date(year, month, day)),
                        initial.get(Calendar.YEAR), initial.get(Calendar.MONTH),
                        initial.get(Calendar.DAY_OF_MONTH)).show();
                return true;
            }
            return false;
        });
        menu.show();
    }

    private void selectDay(Calendar day) {
        selectedDay = day;
        showCalendarSelection(day);
        applyDateFilter();
    }

    private void applyDateFilter() {
        java.util.List<ChuyenDi> shown = new java.util.ArrayList<>();
        for (ChuyenDi trip : trips) {
            if (selectedDay == null || overlaps(trip, selectedDay)) shown.add(trip);
        }
        if (adapter != null) adapter.setTripList(shown);
        tvFilterLabel.setText(selectedDay == null
                ? getString(R.string.plan_all_trips, shown.size())
                : getString(R.string.trip_filter_day_count, selectedDay.get(Calendar.DAY_OF_MONTH),
                        selectedDay.get(Calendar.MONTH) + 1, shown.size()));
        TextView empty = findViewById(R.id.itineraryEmpty);
        empty.setText(selectedDay == null ? R.string.plan_empty_trips : R.string.plan_no_trips_on_day);
        empty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
    }
    static boolean overlaps(ChuyenDi trip, Calendar day) {
        long selected = day.getTimeInMillis();
        return MonthCalendar.tripDate(trip.getNgayBatDau()).getTimeInMillis() <= selected
                && MonthCalendar.tripDate(trip.getNgayKetThuc()).getTimeInMillis() >= selected;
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
                findViewById(R.id.btn_next_month), this::selectDay);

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
        } else {
            selectedLegend.setText(R.string.trip_calendar_no_selection);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        MonthCalendar.saveDate(outState, STATE_MONTH, calendar.getVisibleMonth());
        MonthCalendar.saveDate(outState, STATE_DAY, selectedDay);
    }
}
