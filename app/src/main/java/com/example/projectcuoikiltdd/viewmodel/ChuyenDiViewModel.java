package com.example.projectcuoikiltdd.viewmodel;
import android.app.Application;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.SavedStateHandle;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.entity.ChuyenDi;
import com.example.projectcuoikiltdd.data.entity.TripDraft;
import com.example.projectcuoikiltdd.data.repository.ChatRepository;
import com.example.projectcuoikiltdd.data.repository.ChuyenDiRepository;
import com.example.projectcuoikiltdd.utils.UserSession;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
public class ChuyenDiViewModel extends AndroidViewModel {
    public TripDraft draft;
    public boolean busy, ready, readOnly;
    public long savedId;
    public String error;
    private final ChuyenDiRepository repository;
    private final ChatRepository chat;
    private final SavedStateHandle state;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final MutableLiveData<Integer> changes = new MutableLiveData<>(0);
    private boolean initialized, cleared, retryable;
    private int sourceId, revision;
    private String operation;
    private long retryAt;
    public ChuyenDiViewModel(Application application, SavedStateHandle handle) {
        super(application); state = handle; repository = new ChuyenDiRepository(application); chat = new ChatRepository(application);
    }
    public LiveData<Integer> changes() { return changes; }
    private void changed() {
        if (cleared) return;
        state.set("draft", draft); state.set("sourceId", sourceId); state.set("readOnly", readOnly); state.set("savedId", savedId);
        changes.setValue(++revision);
    }
    public void initializeSaved(int id) {
        if (initialized) return;
        initialized = true;
        sourceId = id;
        draft = state.get("draft");
        if (draft != null && draft.tripId == id && id > 0) {
            readOnly = Boolean.TRUE.equals(state.get("readOnly"));
            ready = true;
            changed();
        } else {
            readOnly = true;
            load();
        }
    }
    private void begin(String action) { operation = action; busy = true; error = null; retryable = false; retryAt = 0; changed(); }

    public boolean canSubmit() {
        return !busy && savedId == 0 && SystemClock.elapsedRealtime() >= retryAt;
    }

    public void submit(TripDraft plan, boolean withSchedule, boolean generate) {
        if (!canSubmit()) return;
        state.set("pendingPlan", plan);
        state.set("pendingSchedule", withSchedule);
        state.set("pendingGeneration", generate);
        state.set("pendingOwner", repository.currentOwner());
        resumeSubmission();
    }

    public void resumeSubmission() {
        if (busy) return;
        Long restoredId = state.get("savedId");
        savedId = restoredId == null ? 0 : restoredId;
        TripDraft plan = state.get("pendingPlan");
        if (plan == null || savedId > 0) return;
        boolean withSchedule = Boolean.TRUE.equals(state.get("pendingSchedule"));
        boolean generate = Boolean.TRUE.equals(state.get("pendingGeneration"));
        int owner = state.get("pendingOwner");
        begin("submit");
        worker.execute(() -> {
            try {
                TripDraft toSave = generate ? chat.generateTrip(plan) : plan;
                long id = withSchedule ? repository.saveTrip(toSave, true, owner)
                        : repository.saveManualTrip(plan, owner,
                                getApplication().getString(R.string.plan_visit_destination, plan.destination));
                main.post(() -> completeSubmission(id));
            } catch (Exception failure) {
                main.post(() -> {
                    clearPendingSubmission();
                    failed(failure);
                });
            }
        });
    }

    public int takeCreatedTrip() {
        int id = (int) savedId;
        savedId = 0;
        state.set("savedId", 0L);
        return id;
    }

    private void completeSubmission(long id) {
        if (cleared) return;
        clearPendingSubmission();
        savedId = id;
        busy = false;
        changed();
    }

    private void clearPendingSubmission() {
        state.remove("pendingPlan");
        state.remove("pendingSchedule");
        state.remove("pendingGeneration");
        state.remove("pendingOwner");
    }

    public void editSaved() {
        if (!ready || busy || draft == null || draft.days.isEmpty()) return;
        readOnly = false;
        changed();
    }

    public void save() {
        if (busy || readOnly || !ready || draft == null) return;
        final TripDraft snapshot;
        try { draft.validate(); snapshot = TripDraft.fromJson(draft.toJson().toString()); }
        catch (Exception invalid) { error = invalid.getMessage(); changed(); return; }
        begin("save"); worker.execute(() -> {
            try { long id = repository.saveDraft(snapshot); main.post(() -> {
                if (cleared) return; savedId = id; draft.tripId = (int) id; busy = false; readOnly = true; changed();
            }); } catch (Exception failure) { main.post(() -> failed(failure)); }
        });
    }
    private void load() {
        begin("load"); worker.execute(() -> {
            try {
                ChuyenDi trip = repository.findNow(sourceId);
                if (trip == null || trip.getIdNguoiDung() != UserSession.getInstance(getApplication()).getCurrentUserId(getApplication())) throw new IllegalArgumentException("Không tìm thấy chuyến đi của bạn.");
                TripDraft loaded;
                if (trip.getLichTrinhJson() != null) loaded = TripDraft.fromJson(trip.getLichTrinhJson());
                else {
                    loaded = new TripDraft(); loaded.name = trip.getTenChuyenDi(); loaded.destination = trip.getDiaChi();
                    loaded.startDate = TripDraft.isoDate(trip.getNgayBatDau()); loaded.endDate = TripDraft.isoDate(trip.getNgayKetThuc());
                    loaded.budget = trip.getChiPhiDuKien(); loaded.note = trip.getGhiChu() == null ? "" : trip.getGhiChu();
                }
                loaded.tripId = sourceId;
                main.post(() -> { if (cleared) return; draft = loaded; savedId = sourceId; ready = true; readOnly = true; busy = false; changed(); });
            } catch (Exception failure) { main.post(() -> failed(failure)); }
        });
    }
    private void failed(Exception failure) {
        if (cleared) return;
        busy = false; error = failure.getMessage(); retryable = !(failure instanceof IllegalArgumentException);
        if (failure instanceof ChatRepository.ApiException) {
            var api = (ChatRepository.ApiException) failure; retryable = api.retryable;
            retryAt = SystemClock.elapsedRealtime() + api.retryAfterSeconds * 1000L;
            if (api.retryAfterSeconds > 0) main.postDelayed(this::changed, api.retryAfterSeconds * 1000L);
        }
        if (error == null) error = "Không thể xử lý lịch trình. Vui lòng thử lại.";
        changed();
    }
    public boolean retryAvailable() { return error != null && retryable; }
    public boolean retryEnabled() { return retryAvailable() && !busy && SystemClock.elapsedRealtime() >= retryAt; }
    public void retry() { if (!retryEnabled()) return; if ("save".equals(operation)) save(); else if ("load".equals(operation)) load(); }
    public void edited() { error = null; changed(); }
    public LiveData<List<ChuyenDi>> getByNguoiDung(int id) { return repository.getByNguoiDung(id); }
    public LiveData<ChuyenDi> getById(int id) { return repository.getById(id); }
    public void delete(ChuyenDi trip) { repository.delete(trip); }
    @Override protected void onCleared() { cleared = true; worker.shutdownNow(); main.removeCallbacksAndMessages(null); }
}
