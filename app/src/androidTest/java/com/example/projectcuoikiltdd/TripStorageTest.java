package com.example.projectcuoikiltdd;

import static org.junit.Assert.*;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.ChatPlace;
import com.example.projectcuoikiltdd.data.entity.TripDraft;
import com.example.projectcuoikiltdd.data.repository.ChuyenDiRepository;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class TripStorageTest {
    @Test
    public void migrationPreservesAllLegacyTablesAndTrips() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String filename = "trip-migration-" + UUID.randomUUID() + ".db";
        SQLiteDatabase legacy = context.openOrCreateDatabase(filename, Context.MODE_PRIVATE, null);
        createVersionOne(legacy);
        legacy.execSQL("INSERT INTO NguoiDung VALUES (1,'Người dùng cũ','legacy@example.test','test-password','')");
        legacy.execSQL("INSERT INTO DanhMuc VALUES (1,'Danh mục cũ')");
        legacy.execSQL("INSERT INTO DiaDiem VALUES (1,1,'Địa điểm cục bộ','Địa chỉ cũ',0,0,'Mô tả cũ',NULL,0)");
        legacy.execSQL("INSERT INTO ChuyenDi VALUES (1,1,'Chuyến đi cũ','Địa chỉ cũ',1000,2000,123456)");
        legacy.execSQL("INSERT INTO YeuThich VALUES (1,1,1,1000)");
        legacy.execSQL("INSERT INTO DanhGia VALUES (1,1,1,5,'Đánh giá cũ',NULL,1000)");
        legacy.setVersion(1);
        legacy.close();
        AppDatabase migrated = Room.databaseBuilder(context, AppDatabase.class, filename)
                .addMigrations(AppDatabase.ALL_MIGRATIONS).build();
        try {
            var trip = migrated.chuyenDiDao().findNow(1);
            assertEquals("Chuyến đi cũ", trip.getTenChuyenDi());
            assertEquals(123456, trip.getChiPhiDuKien(), 0);
            assertNull(trip.getLichTrinhJson());
            for (String table : new String[]{"NguoiDung", "DanhMuc", "DiaDiem", "ChuyenDi", "YeuThich", "DanhGia"}) {
                try (var cursor = migrated.getOpenHelper().getWritableDatabase().query("SELECT COUNT(*) FROM " + table)) {
                    assertTrue(cursor.moveToFirst());
                    assertEquals(1, cursor.getInt(0));
                }
            }
        } finally {
            migrated.close();
            context.deleteDatabase(filename);
        }
    }

    @Test
    public void concurrentSaveAndRetryCreateOneTripWithEditableSnapshot() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase database = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
        var workers = Executors.newFixedThreadPool(2);
        try {
            TripDraft draft = sampleDraft();
            draft.name = "Tên đã chỉnh sửa";
            draft.days.get(0).stops.get(0).note = "Ghi chú đã chỉnh sửa";
            ChuyenDiRepository repository = new ChuyenDiRepository(database);
            var first = workers.submit(() -> repository.saveDraft(draft));
            var second = workers.submit(() -> repository.saveDraft(draft));
            long id = first.get();
            assertEquals(id, (long) second.get());
            assertEquals(id, repository.saveDraft(draft));
            var saved = repository.findNow((int) id);
            TripDraft reopened = TripDraft.fromJson(saved.getLichTrinhJson());
            assertEquals("Tên đã chỉnh sửa", reopened.name);
            assertEquals("Ghi chú đã chỉnh sửa", reopened.days.get(0).stops.get(0).note);
            assertEquals("Đồi chè Cầu Đất", reopened.place(1).name);
            assertNull(reopened.place(1).ticketPrice);
            assertEquals(1500000, reopened.budget, 0);
            try (var cursor = database.getOpenHelper().getWritableDatabase().query("SELECT COUNT(*) FROM ChuyenDi")) {
                cursor.moveToFirst();
                assertEquals(1, cursor.getInt(0));
            }
            assertEquals(0, saved.getIdNguoiDung());
        } finally {
            workers.shutdownNow();
            database.close();
        }
    }

    @Test
    public void draftRejectsMissingDaysDuplicateStopsAndUnknownIds() throws Exception {
        TripDraft draft = sampleDraft();
        draft.days.get(0).stops.add(new TripDraft.Stop(1, "AFTERNOON", "Bị trùng"));
        assertThrows(IllegalArgumentException.class, draft::validate);
        draft.days.get(0).stops.clear();
        assertThrows(IllegalArgumentException.class, draft::validate);
        draft.days.get(0).stops.add(new TripDraft.Stop(999, "MORNING", "ID chưa có"));
        assertThrows(IllegalArgumentException.class, draft::validate);
    }

    private TripDraft sampleDraft() throws Exception {
        TripDraft draft = new TripDraft();
        draft.name = "Đà Lạt một ngày";
        draft.destination = "Đà Lạt";
        draft.startDate = "2026-12-05";
        draft.endDate = "2026-12-05";
        draft.budget = 1500000;
        draft.createEmptyDays();
        draft.ai = true;
        draft.places.add(new ChatPlace(new JSONObject().put("id", 1).put("tenDiaDiem", "Đồi chè Cầu Đất")
                .put("diaChi", "Đà Lạt, Lâm Đồng").put("moTa", "Cảnh quan cao nguyên.")));
        draft.days.get(0).stops.add(new TripDraft.Stop(1, "MORNING", "Tham quan đồi chè"));
        return draft;
    }

    @Test public void migrationFromEarlierAiVersionKeepsSnapshotAndAddsNote() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String filename = "trip-v2-migration-" + UUID.randomUUID() + ".db";
        SQLiteDatabase legacy = context.openOrCreateDatabase(filename, Context.MODE_PRIVATE, null);
        createVersionOne(legacy);
        legacy.execSQL("ALTER TABLE ChuyenDi ADD COLUMN maBanNhap TEXT");
        legacy.execSQL("ALTER TABLE ChuyenDi ADD COLUMN lichTrinhJson TEXT");
        legacy.execSQL("CREATE UNIQUE INDEX index_ChuyenDi_maBanNhap ON ChuyenDi(maBanNhap)");
        legacy.execSQL("INSERT INTO NguoiDung VALUES (1,'Người dùng cũ','legacy@example.test','test-password','')");
        legacy.execSQL("INSERT INTO ChuyenDi VALUES (1,1,'Chuyến AI cũ','Đà Lạt',1000,2000,123456,'old-token','old-snapshot')");
        legacy.setVersion(2);
        legacy.close();
        AppDatabase migrated = Room.databaseBuilder(context, AppDatabase.class, filename)
                .addMigrations(AppDatabase.ALL_MIGRATIONS).build();
        try {
            var trip = migrated.chuyenDiDao().findNow(1);
            assertEquals("old-snapshot", trip.getLichTrinhJson());
            assertEquals("old-token", trip.getMaBanNhap());
            assertNull(trip.getGhiChu());
        } finally { migrated.close(); context.deleteDatabase(filename); }
    }

    @Test public void appSavesDraftForCurrentUserWithNote() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = AppDatabase.getDatabase(context);
        TripDraft draft = sampleDraft();
        draft.note = "Ghi chú theo tài khoản";
        ChuyenDiRepository repository = new ChuyenDiRepository((android.app.Application) context.getApplicationContext());
        try {
            long id = repository.saveDraft(draft);
            var saved = repository.findNow((int) id);
            assertEquals(com.example.projectcuoikiltdd.utils.UserSession.getInstance(context).getCurrentUserId(context), saved.getIdNguoiDung());
            assertEquals(draft.note, saved.getGhiChu());
            draft.tripId = (int) id;
            draft.name = "Tên cập nhật trong bản nháp";
            assertEquals(id, repository.saveDraft(draft));
            assertEquals(draft.name, repository.findNow((int) id).getTenChuyenDi());
        } finally {
            var trip = db.chuyenDiDao().findByDraft(draft.token);
            if (trip != null) db.chuyenDiDao().delete(trip);
        }
    }

    @Test(timeout = 30000)
    public void savingTripsWhileReadingSessionKeepsPlacesAccessible() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = AppDatabase.getDatabase(context);
        var session = com.example.projectcuoikiltdd.utils.UserSession.getInstance(context);
        var repository = new ChuyenDiRepository((android.app.Application) context.getApplicationContext());
        var workers = Executors.newFixedThreadPool(3);
        var start = new java.util.concurrent.CountDownLatch(1);
        java.util.List<TripDraft> drafts = new java.util.ArrayList<>();
        for (int index = 0; index < 10; index++) drafts.add(sampleDraft());
        try {
            var saves = workers.submit(() -> {
                start.await();
                for (TripDraft draft : drafts) repository.saveDraft(draft);
                return true;
            });
            var sessionReads = workers.submit(() -> {
                start.await();
                int owner = session.getCurrentUserId(context);
                for (int index = 0; index < 100; index++) assertEquals(owner, session.getCurrentUserId(context));
                return true;
            });
            var placeReads = workers.submit(() -> {
                start.await();
                for (int index = 0; index < 10; index++) assertNotNull(db.diaDiemDao().getAllNow());
                return true;
            });
            start.countDown();
            assertTrue(saves.get(10, java.util.concurrent.TimeUnit.SECONDS));
            assertTrue(sessionReads.get(10, java.util.concurrent.TimeUnit.SECONDS));
            assertTrue(placeReads.get(10, java.util.concurrent.TimeUnit.SECONDS));
            assertFalse(db.getOpenHelper().getWritableDatabase().inTransaction());
        } finally {
            workers.shutdownNow();
            for (TripDraft draft : drafts) {
                var trip = db.chuyenDiDao().findByDraft(draft.token);
                if (trip != null) db.chuyenDiDao().delete(trip);
            }
        }
    }

    @Test public void migrationFromVersionFourKeepsAccountAndTripNote() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String filename = "trip-v4-" + UUID.randomUUID() + ".db";
        SQLiteDatabase old = context.openOrCreateDatabase(filename, Context.MODE_PRIVATE, null);
        createVersionOne(old);
        old.execSQL("ALTER TABLE ChuyenDi ADD COLUMN ghiChu TEXT");
        old.execSQL("INSERT INTO NguoiDung VALUES (7,'Tài khoản trước nâng cấp','v4@example.test','test-password','')");
        old.execSQL("INSERT INTO ChuyenDi VALUES (9,7,'Chuyến cũ','Ninh Bình',1000,2000,250000,'Giữ ghi chú')");
        old.setVersion(4); old.close();
        AppDatabase upgraded = Room.databaseBuilder(context, AppDatabase.class, filename)
                .addMigrations(AppDatabase.ALL_MIGRATIONS).build();
        try {
            assertNotNull(upgraded.nguoiDungDao().getByEmail("v4@example.test"));
            var trip = upgraded.chuyenDiDao().findNow(9);
            assertEquals(7, trip.getIdNguoiDung());
            assertEquals("Giữ ghi chú", trip.getGhiChu());
            assertEquals(250000, trip.getChiPhiDuKien(), 0);
            assertNull(trip.getMaBanNhap()); assertNull(trip.getLichTrinhJson());
        } finally { upgraded.close(); context.deleteDatabase(filename); }
    }

    private void createVersionOne(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE NguoiDung (idNguoiDung INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, hoTen TEXT, email TEXT, matKhau TEXT, soDienThoai TEXT)");
        db.execSQL("CREATE UNIQUE INDEX index_NguoiDung_email ON NguoiDung(email)");
        db.execSQL("CREATE TABLE DanhMuc (idDanhMuc INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, tenDanhMuc TEXT)");
        db.execSQL("CREATE TABLE DiaDiem (idDiadiem INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, idDanhMuc INTEGER NOT NULL, tenDiaDiem TEXT, diaChi TEXT, viDo REAL NOT NULL, kinhDo REAL NOT NULL, moTa TEXT, hinhAnh TEXT, giaVe REAL NOT NULL, FOREIGN KEY(idDanhMuc) REFERENCES DanhMuc(idDanhMuc) ON UPDATE NO ACTION ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX index_DiaDiem_idDanhMuc ON DiaDiem(idDanhMuc)");
        db.execSQL("CREATE TABLE YeuThich (idYeuThich INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, idNguoiDung INTEGER NOT NULL, idDiadiem INTEGER NOT NULL, ngayTao INTEGER NOT NULL, FOREIGN KEY(idNguoiDung) REFERENCES NguoiDung(idNguoiDung) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(idDiadiem) REFERENCES DiaDiem(idDiadiem) ON UPDATE NO ACTION ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX index_YeuThich_idNguoiDung ON YeuThich(idNguoiDung)");
        db.execSQL("CREATE INDEX index_YeuThich_idDiadiem ON YeuThich(idDiadiem)");
        db.execSQL("CREATE TABLE ChuyenDi (idChuyenDi INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, idNguoiDung INTEGER NOT NULL, tenChuyenDi TEXT, diaChi TEXT, ngayBatDau INTEGER NOT NULL, ngayKetThuc INTEGER NOT NULL, chiPhiDuKien REAL NOT NULL, FOREIGN KEY(idNguoiDung) REFERENCES NguoiDung(idNguoiDung) ON UPDATE NO ACTION ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX index_ChuyenDi_idNguoiDung ON ChuyenDi(idNguoiDung)");
        db.execSQL("CREATE TABLE DanhGia (idDanhGia INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, idNguoiDung INTEGER NOT NULL, idDiadiem INTEGER NOT NULL, soSao REAL NOT NULL, noiDung TEXT, hinhAnh TEXT, ngayDanhGia INTEGER NOT NULL, FOREIGN KEY(idNguoiDung) REFERENCES NguoiDung(idNguoiDung) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(idDiadiem) REFERENCES DiaDiem(idDiadiem) ON UPDATE NO ACTION ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX index_DanhGia_idNguoiDung ON DanhGia(idNguoiDung)");
        db.execSQL("CREATE INDEX index_DanhGia_idDiadiem ON DanhGia(idDiadiem)");
    }
}

