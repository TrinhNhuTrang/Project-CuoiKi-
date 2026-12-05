package com.example.projectcuoikiltdd.activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.entity.ChatPlace;
import com.example.projectcuoikiltdd.data.entity.TripDraft;
import com.example.projectcuoikiltdd.viewmodel.ChuyenDiViewModel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ChiTietChuyenDiActivity extends LocalizedActivity {
    public static final String EXTRA_ID = "tripId";
    private ChuyenDiViewModel model;
    private EditText name;
    private EditText budget;
    private EditText note;
    private TripDraft boundDraft;

    public static Intent openSaved(Context context, int id) {
        return new Intent(context, ChiTietChuyenDiActivity.class).putExtra(EXTRA_ID, id);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        androidx.activity.EdgeToEdge.enable(this);
        setContentView(R.layout.activity_chi_tiet_chuyen_di);
        View root = findViewById(R.id.tripPlanRoot);
        WindowCompat.getInsetsController(getWindow(), root).setAppearanceLightStatusBars(true);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        name = findViewById(R.id.planName);
        budget = findViewById(R.id.planBudget);
        note = findViewById(R.id.planNote);
        model = new ViewModelProvider(this).get(ChuyenDiViewModel.class);
        findViewById(R.id.planBack).setOnClickListener(view -> finish());
        findViewById(R.id.planRetry).setOnClickListener(view -> model.retry());
        findViewById(R.id.planSave).setOnClickListener(view -> saveOrOpenList());
        findViewById(R.id.planEditSaved).setOnClickListener(view -> model.editSaved());
        model.initializeSaved(getIntent().getIntExtra(EXTRA_ID, 0));

        model.changes().observe(this, revision -> render());
        Button share=new Button(this);share.setText("Chia sẻ lịch trình");
        ((LinearLayout)findViewById(R.id.planDays).getParent()).addView(share);
        share.setOnClickListener(v->{if(model.draft==null||!model.ready)return;var d=model.draft;StringBuilder message=new StringBuilder(d.name).append("\n").append(d.destination).append("\n").append(d.startDate).append(" → ").append(d.endDate);
            for(int i=0;i<d.days.size();i++){message.append("\n\nNgày ").append(i+1);for(var stop:d.days.get(i).stops)message.append("\n• ").append(d.place(stop.placeId).name).append(": ").append(stop.note);}
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,message.toString()),"Chia sẻ lịch trình"));
        });
    }

    private void saveOrOpenList() {
        if (model.readOnly) {
            Intent intent = new Intent(this, LichTrinhActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
            return;
        }
        try {
            model.draft.name = name.getText().toString().trim();
            model.draft.note = note.getText().toString().trim();
            model.draft.budget = TripDraft.parseBudget(budget.getText().toString());
            model.save();
        } catch (IllegalArgumentException exception) { toast(exception.getMessage()); }
    }

    private void render() {
        boolean editable = model.ready && !model.busy && !model.readOnly;
        name.setEnabled(editable);
        budget.setEnabled(editable);
        note.setEnabled(editable);
        TextView planState = findViewById(R.id.planState);
        planState.setVisibility(model.ready ? View.VISIBLE : View.GONE);
        planState.setText(model.readOnly ? R.string.plan_saved : R.string.plan_edit_saved);
        findViewById(R.id.planEditSaved).setVisibility(model.ready && model.readOnly && !model.busy
                && model.draft != null && !model.draft.places.isEmpty() ? View.VISIBLE : View.GONE);
        findViewById(R.id.planProgress).setVisibility(model.busy ? View.VISIBLE : View.GONE);
        findViewById(R.id.planProgressText).setVisibility(model.busy ? View.VISIBLE : View.GONE);
        TextView failure = findViewById(R.id.planError);
        failure.setText(model.error);
        failure.setVisibility(model.error == null ? View.GONE : View.VISIBLE);
        findViewById(R.id.planRetry).setVisibility(model.retryAvailable() ? View.VISIBLE : View.GONE);
        findViewById(R.id.planRetry).setEnabled(model.retryEnabled());
        Button save = findViewById(R.id.planSave);
        save.setEnabled(model.ready && !model.busy);
        save.setText(model.readOnly ? R.string.plan_list : R.string.plan_update_trip);
        if (model.draft == null) return;
        TripDraft draft = model.draft;
        ((TextView) findViewById(R.id.planDestination)).setText(draft.destination);
        ((TextView) findViewById(R.id.planDates)).setText(getString(R.string.plan_trip_dates, draft.startDate, draft.endDate));
        if (boundDraft != draft) {
            name.setText(draft.name);
            note.setText(draft.note);
            budget.setText(draft.budget == 0 ? "" : String.format(java.util.Locale.US, "%.0f", draft.budget));
            boundDraft = draft;
        }
        LinearLayout days = findViewById(R.id.planDays);
        days.removeAllViews();
        if (!model.ready) return;
        if (draft.days.isEmpty()) days.addView(label(getString(R.string.plan_legacy), 14));
        for (int dayIndex = 0; dayIndex < draft.days.size(); dayIndex++) {
            TripDraft.Day day = draft.days.get(dayIndex);
            LinearLayout card = column();
            card.setBackgroundResource(R.drawable.bg_chat_place);
            LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
            layout.bottomMargin = dp(14);
            days.addView(card, layout);
            TextView heading = label(getString(R.string.plan_day, dayIndex + 1, day.date), 17);
            heading.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(heading);
            if (day.stops.isEmpty()) card.addView(label(getString(R.string.plan_empty_day), 13));
            day.stops.sort(Comparator.comparingInt(stop -> TripDraft.periodIndex(stop.period)));
            for (TripDraft.Stop stop : day.stops) {
                ChatPlace place = draft.place(stop.placeId);
                LinearLayout stopCard = column();
                stopCard.setBackgroundResource(R.drawable.bg_card);
                LinearLayout.LayoutParams stopLayout = new LinearLayout.LayoutParams(-1, -2);
                stopLayout.topMargin = dp(10);
                card.addView(stopCard, stopLayout);
                stopCard.addView(label(getResources().getStringArray(R.array.plan_periods)[TripDraft.periodIndex(stop.period)]
                        + " · " + place.name, 15));
                stopCard.addView(label(place.address, 12));
                stopCard.addView(label(stop.note, 14));
                if (editable) {
                    Button edit = button(R.string.plan_edit);
                    edit.setOnClickListener(view -> editStop(day, stop));
                    stopCard.addView(edit);
                }
            }
            if (editable) {
                Button add = button(R.string.plan_add);
                add.setEnabled(day.stops.size() < 3 && !draft.places.isEmpty());
                add.setOnClickListener(view -> addStop(day));
                card.addView(add);
            }
        }
    }

    private void addStop(TripDraft.Day day) {
        List<ChatPlace> unused = new ArrayList<>(model.draft.places);
        for (TripDraft.Stop stop : day.stops) unused.removeIf(place -> place.id == stop.placeId);
        if (unused.isEmpty()) { toast(getString(R.string.plan_no_unused)); return; }
        String[] names = new String[unused.size()];
        for (int index = 0; index < names.length; index++) names[index] = unused.get(index).name;
        new AlertDialog.Builder(this).setTitle(R.string.plan_add).setItems(names, (dialog, selected) -> {
            for (String period : TripDraft.PERIODS) {
                if (day.stops.stream().noneMatch(stop -> stop.period.equals(period))) {
                    day.stops.add(new TripDraft.Stop(unused.get(selected).id, period, unused.get(selected).description));
                    model.edited();
                    return;
                }
            }
            toast(getString(R.string.plan_too_many));
        }).show();
    }

    private void editStop(TripDraft.Day source, TripDraft.Stop stop) {
        LinearLayout content = column();
        content.addView(label(getString(R.string.plan_move_day), 13));
        Spinner daySelector = new Spinner(this);
        List<String> dates = new ArrayList<>();
        for (TripDraft.Day day : model.draft.days) dates.add(day.date);
        daySelector.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, dates));
        daySelector.setSelection(model.draft.days.indexOf(source));
        content.addView(daySelector);
        content.addView(label(getString(R.string.plan_period), 13));
        Spinner period = new Spinner(this);
        period.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                getResources().getStringArray(R.array.plan_periods)));
        period.setSelection(TripDraft.periodIndex(stop.period));
        content.addView(period);
        EditText description = new EditText(this);
        description.setHint(R.string.plan_stop_note);
        description.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        description.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});
        description.setText(stop.note);
        content.addView(description);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(model.draft.place(stop.placeId).name)
                .setView(content).setNegativeButton(R.string.plan_cancel, null)
                .setNeutralButton(R.string.plan_remove, (popup, which) -> { source.stops.remove(stop); model.edited(); })
                .setPositiveButton(R.string.plan_apply, null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            TripDraft.Day target = model.draft.days.get(daySelector.getSelectedItemPosition());
            String selectedPeriod = TripDraft.PERIODS[period.getSelectedItemPosition()];
            boolean occupied = target.stops.stream().anyMatch(other -> other != stop && other.period.equals(selectedPeriod));
            if (occupied || (target != source && target.stops.size() >= 3)) { toast(getString(R.string.plan_too_many)); return; }
            if (target.stops.stream().anyMatch(other -> other != stop && other.placeId == stop.placeId)) {
                toast(getString(R.string.plan_duplicate_place_day));
                return;
            }
            if (description.getText().toString().trim().isEmpty()) { description.setError(getString(R.string.plan_stop_note)); return; }
            source.stops.remove(stop);
            stop.period = selectedPeriod;
            stop.note = description.getText().toString().trim();
            target.stops.add(stop);
            model.edited();
            dialog.dismiss();
        }));
        dialog.show();
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(14), dp(14), dp(14), dp(14));
        return layout;
    }

    private TextView label(String value, int size) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.text_title));
        text.setPadding(0, dp(4), 0, dp(4));
        return text;
    }

    private Button button(int text) {
        com.google.android.material.button.MaterialButton button = new com.google.android.material.button.MaterialButton(this);
        button.setText(text);
        button.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.white));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(this, R.color.green_primary)));
        return button;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void toast(String value) { Toast.makeText(this, value, Toast.LENGTH_LONG).show(); }
}
