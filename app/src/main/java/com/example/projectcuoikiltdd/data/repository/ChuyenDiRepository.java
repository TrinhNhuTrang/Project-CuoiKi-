package com.example.projectcuoikiltdd.data.repository;
import android.app.Application;
import androidx.lifecycle.LiveData;
import com.example.projectcuoikiltdd.data.dao.ChuyenDiDao;
import com.example.projectcuoikiltdd.data.dao.DiaDiemDao;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.ChatPlace;
import com.example.projectcuoikiltdd.data.entity.ChuyenDi;
import com.example.projectcuoikiltdd.data.entity.TripDraft;
import com.example.projectcuoikiltdd.utils.UserSession;
import java.util.List;
import org.json.JSONException;
public class ChuyenDiRepository {
    private final ChuyenDiDao dao;
    private final DiaDiemDao places;
    private android.content.Context context;
    public ChuyenDiRepository(Application application) { this(AppDatabase.getDatabase(application)); context = application; }
    public ChuyenDiRepository(AppDatabase database) {
        dao = database.chuyenDiDao();
        places = database.diaDiemDao();
    }
    public long saveDraft(TripDraft draft) throws JSONException {
        return saveTrip(draft, true, currentOwner());
    }
    public int currentOwner() {
        return context == null ? 0 : UserSession.getInstance(context).getCurrentUserId(context);
    }

    public long saveManualTrip(TripDraft plan, int owner, String stopNote) throws JSONException {
        var matches = places.findExactName(plan.destination);
        if (matches.size() != 1) return saveTrip(plan, false, owner);

        TripDraft schedule = plan.copyDetails();
        ChatPlace place = new ChatPlace(matches.get(0));
        schedule.places.add(place);
        schedule.createEmptyDays();
        for (TripDraft.Day day : schedule.days) {
            day.stops.add(new TripDraft.Stop(place.id, "MORNING", stopNote));
        }
        return saveTrip(schedule, true, owner);
    }

    public long saveTrip(TripDraft draft, boolean withSchedule, int owner) throws JSONException {
        if (withSchedule) draft.validate();
        if (owner != currentOwner()) throw new IllegalArgumentException("Tài khoản đã thay đổi. Hãy mở lại màn hình lịch trình.");
        ChuyenDi trip = new ChuyenDi(owner, draft.name.trim(), draft.destination.trim(), TripDraft.timestamp(draft.startDate), TripDraft.timestamp(draft.endDate), draft.budget, draft.note);
        if (draft.tripId > 0) {
            ChuyenDi existing = findNow(draft.tripId);
            if (existing == null || existing.getIdNguoiDung() != owner) throw new IllegalArgumentException("Không thể cập nhật chuyến đi này.");
            trip.setIdChuyenDi(draft.tripId);
        }
        trip.setMaBanNhap(draft.token);
        if (withSchedule) trip.setLichTrinhJson(draft.toJson().toString());
        return dao.saveLocal(trip);
    }
    public ChuyenDi findNow(int id) { return dao.findNow(id); }
    public void delete(ChuyenDi trip) { AppDatabase.databaseWriteExecutor.execute(() -> dao.delete(trip)); }
    public LiveData<List<ChuyenDi>> getByNguoiDung(int id) { return dao.getByNguoiDung(id); }
    public LiveData<ChuyenDi> getById(int id) { return dao.getById(id); }
}
