package com.example.projectcuoikiltdd.activity;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.*;
import android.content.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.core.app.ActivityScenario;
import com.example.projectcuoikiltdd.LocalBackup;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.ServerCatalogue;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.*;
import com.example.projectcuoikiltdd.utils.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.json.*;
import java.util.*;
@RunWith(AndroidJUnit4.class)
public class CompletionFlowTest {
    Context context;AppDatabase db;int owner,other,place;
    @Before public void setup(){
        context=InstrumentationRegistry.getInstrumentation().getTargetContext();db=Room.inMemoryDatabaseBuilder(context,AppDatabase.class).build();
        NguoiDung first=new NguoiDung("Chủ dữ liệu","owner@test.local",Passwords.hash("Password123"),"");first.setIdNguoiDung(900001);owner=(int)db.nguoiDungDao().insert(first);
        other=(int)db.nguoiDungDao().insert(new NguoiDung("Người khác","other@test.local",Passwords.hash("Password123"),""));
        int category=(int)db.danhMucDao().insert(new DanhMuc("Thiên nhiên"));
        place=(int)db.diaDiemDao().insert(new DiaDiem(category,"Nơi thật","Ninh Bình",20.25,105.9,"Mô tả","",10000));
    }
    @After public void cleanup(){db.close();context.getSharedPreferences("visited_"+owner,0).edit().clear().apply();}
    @Test public void passwordHashIsSaltedAndVerifiesExactly(){
        String a=Passwords.hash("Password123 "),b=Passwords.hash("Password123 ");assertNotEquals(a,b);assertTrue(Passwords.verify("Password123 ",a));assertFalse(Passwords.verify("Password123",a));assertFalse(Passwords.verify("bad",a));
    }
    @Test public void backupRoundTripKeepsPhotosAndDoesNotTouchOtherOwner()throws Exception{
        var bitmap=android.graphics.Bitmap.createBitmap(20,20,android.graphics.Bitmap.Config.ARGB_8888);bitmap.eraseColor(0xff00aa00);
        java.io.File file=new java.io.File(context.getFilesDir(),"photos/test-"+UUID.randomUUID()+".jpg");file.getParentFile().mkdirs();try(var out=new java.io.FileOutputStream(file)){bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,85,out);}bitmap.recycle();
        try{
            String photos=PhotoStore.encode(List.of(android.net.Uri.fromFile(file).toString()));
            NguoiDung profile = db.nguoiDungDao().findNow(owner);
            String passwordHash = profile.getMatKhau();
            profile.setSoDienThoai("0901234567");
            profile.setAvatarUri(android.net.Uri.fromFile(file).toString());
            db.nguoiDungDao().update(profile);
            db.danhGiaDao().insert(new DanhGia(owner,place,5,"Ảnh du lịch",photos,1000));
            db.danhGiaDao().insert(new DanhGia(other,place,4,"Của người khác","",2000));
            db.yeuThichDao().addOnce(owner,place);
            db.chuyenDiDao().insert(new ChuyenDi(owner,"Chuyến thật","Ninh Bình",1000,2000,120000));
            db.chuyenDiDao().insert(new ChuyenDi(other,"Riêng tư","Nơi khác",3000,4000,0));
            JSONObject backup=LocalBackup.export(context,db,owner);
            assertFalse(backup.toString().contains("password"));assertFalse(backup.toString().contains("matKhau"));assertEquals(1,backup.getJSONObject("images").length());
            profile.setHoTen("Tên đã đổi");
            profile.setAvatarUri(null);
            db.nguoiDungDao().update(profile);
            LocalBackup.restore(context,db,owner,backup);
            NguoiDung restoredProfile = db.nguoiDungDao().findNow(owner);
            assertEquals("Chủ dữ liệu", restoredProfile.getHoTen());
            assertEquals("0901234567", restoredProfile.getSoDienThoai());
            assertEquals(passwordHash, restoredProfile.getMatKhau());
            assertNotEquals(android.net.Uri.fromFile(file).toString(), restoredProfile.getAvatarUri());
            assertTrue(new java.io.File(android.net.Uri.parse(restoredProfile.getAvatarUri()).getPath()).exists());
            assertEquals(1,db.chuyenDiDao().getOwnerNow(owner).size());assertEquals("Riêng tư",db.chuyenDiDao().getOwnerNow(other).get(0).getTenChuyenDi());
            try(var c=db.getOpenHelper().getReadableDatabase().query("SELECT hinhAnh FROM DanhGia WHERE idNguoiDung="+owner)){assertTrue(c.moveToFirst());String restored=PhotoStore.decode(c.getString(0)).get(0);assertNotEquals(android.net.Uri.fromFile(file).toString(),restored);assertTrue(new java.io.File(android.net.Uri.parse(restored).getPath()).exists());new java.io.File(android.net.Uri.parse(restored).getPath()).delete();}
        }finally{file.delete();}
    }
    @Test public void serverCatalogueMergesWithoutOverwritingRoomOrInventingMissingPrice() throws Exception {
        JSONArray catalogue = new JSONArray()
                .put(cataloguePlace(99, "Nơi thật", "Ninh Bình"))
                .put(cataloguePlace(1, "Nơi từ máy chủ", "Lâm Đồng"));
        assertEquals(1, ServerCatalogue.merge(db, catalogue));
        assertEquals(0, ServerCatalogue.merge(db, catalogue));
        assertEquals(2, db.diaDiemDao().getCount());
        assertEquals(10000, db.diaDiemDao().findNow(place).getGiaVe(), 0);
        int importedId = db.diaDiemDao().findIdByNameAndAddress("Nơi từ máy chủ", "Lâm Đồng");
        DiaDiem imported = db.diaDiemDao().findNow(importedId);
        assertNotEquals(place, importedId);
        assertFalse(imported.hasCoordinates());
        assertEquals(DiaDiem.UNKNOWN_TICKET_PRICE, imported.getGiaVe(), 0);
    }

    private static JSONObject cataloguePlace(int id, String name, String address) throws JSONException {
        return new JSONObject().put("id", id).put("tenDiaDiem", name).put("diaChi", address)
                .put("tenLoai", "Thiên nhiên").put("moTa", "Mô tả từ máy chủ")
                .put("viDo", JSONObject.NULL).put("kinhDo", JSONObject.NULL).put("giaVe", JSONObject.NULL);
    }

    @Test public void backupRestoresStopsForDeletedPlacesFromTheirSnapshots() throws Exception {
        TripDraft draft = new TripDraft();
        draft.name = "Lịch trình Ninh Bình";
        draft.destination = "Ninh Bình";
        draft.startDate = "2026-12-06";
        draft.endDate = draft.startDate;
        draft.createEmptyDays();
        draft.places.add(new ChatPlace(cataloguePlace(place, "Nơi đã xóa", "Ninh Bình").put("local", true)));
        draft.places.add(new ChatPlace(cataloguePlace(99, "Nơi trên máy chủ", "Ninh Bình")));
        draft.days.get(0).stops.add(new TripDraft.Stop(place, "MORNING", "Đi bộ buổi sáng"));
        draft.days.get(0).stops.add(new TripDraft.Stop(99, "AFTERNOON", "Tham quan buổi chiều"));
        long date = TripDraft.timestamp(draft.startDate);
        ChuyenDi trip = new ChuyenDi(owner, draft.name, draft.destination, date, date, 0);
        trip.setMaBanNhap(draft.token);
        trip.setLichTrinhJson(draft.toJson().toString());
        db.chuyenDiDao().insert(trip);
        db.diaDiemDao().delete(db.diaDiemDao().findNow(place));

        LocalBackup.restore(context, db, owner, LocalBackup.export(context, db, owner));
        ChuyenDi restored = db.chuyenDiDao().getOwnerNow(owner).get(0);
        TripDraft saved = TripDraft.fromJson(restored.getLichTrinhJson());
        TripDraft.Stop morning = saved.days.get(0).stops.get(0);
        ChatPlace deleted = saved.place(morning.placeId);
        assertEquals("Đi bộ buổi sáng", morning.note);
        assertEquals("Nơi đã xóa", deleted.name);
        assertFalse(deleted.local);
        assertTrue(deleted.id < 0);
        assertEquals(99, saved.days.get(0).stops.get(1).placeId);
        assertEquals(restored.getMaBanNhap(), saved.token);
        assertNull(db.diaDiemDao().findNow(place));
    }
    @Test public void malformedBackupRollsBackPersonalData()throws Exception{
        db.chuyenDiDao().insert(new ChuyenDi(owner,"Giữ nguyên","Ninh Bình",1000,2000,10));
        JSONObject backup=LocalBackup.export(context,db,owner);
        backup.getJSONArray("trips").getJSONObject(0).put("ngayKetThuc",0);
        assertThrows(Exception.class,()->LocalBackup.restore(context,db,owner,backup));
        assertEquals("Giữ nguyên",db.chuyenDiDao().getOwnerNow(owner).get(0).getTenChuyenDi());
    }
    @Test public void calendarFilterIncludesEveryDayOfTrip(){
        var start=MonthCalendar.date(2026,11,3);var end=MonthCalendar.date(2026,11,5);
        var trip=new ChuyenDi(owner,"Ba ngày","Ninh Bình",start.getTimeInMillis(),end.getTimeInMillis(),0);
        assertTrue(LichTrinhActivity.overlaps(trip,start));assertTrue(LichTrinhActivity.overlaps(trip,MonthCalendar.date(2026,11,4)));assertTrue(LichTrinhActivity.overlaps(trip,end));assertFalse(LichTrinhActivity.overlaps(trip,MonthCalendar.date(2026,11,6)));
        long localMidnight = TripDraft.timestamp("2026-12-05");
        var oneDay = new ChuyenDi(owner, "Một ngày", "Ninh Bình", localMidnight, localMidnight, 0);
        assertTrue(LichTrinhActivity.overlaps(oneDay, end));
        assertFalse(LichTrinhActivity.overlaps(oneDay, MonthCalendar.date(2026, 11, 4)));
    }
    @Test public void personalPagesOpenWithoutCrashing(){
        for(String page:new String[]{"account","reviews","settings","language","help","terms","recover","manage","sync"}){
            try(ActivityScenario<FeatureActivity> screen=ActivityScenario.launch(FeatureActivity.open(context,page))){screen.onActivity(a->assertNotNull(a.findViewById(android.R.id.content)));}
        }
    }
    @Test public void detailKeepsAddPlanAtBottomWhilePlaceContentScrolls() {
        DiaDiem destination = AppDatabase.getDatabase(context).diaDiemDao().getAllNow().get(0);
        Intent intent = new Intent(context, DetailActivity.class)
                .putExtra(DetailActivity.EXTRA_PLACE_ID, destination.getIdDiadiem());
        try (ActivityScenario<DetailActivity> screen = ActivityScenario.launch(intent)) {
            onView(withId(R.id.placeName)).check(matches(withText(destination.getTenDiaDiem())));
            screen.onActivity(activity -> {
                ScrollView scroll = activity.findViewById(R.id.placeDetailScroll);
                View addPlan = activity.findViewById(R.id.btnAddPlan);
                View visited = activity.findViewById(R.id.btnMarkVisited);
                ViewGroup footer = (ViewGroup) addPlan.getParent();
                ViewGroup root = (ViewGroup) footer.getParent();
                assertEquals(View.VISIBLE, visited.getVisibility());
                assertEquals(1, footer.getChildCount());
                assertEquals(root.getHeight() - root.getPaddingBottom(), footer.getBottom());
                assertEquals(footer.getHeight() - footer.getPaddingBottom(), addPlan.getBottom());
                assertEquals(scroll.getBottom(), footer.getTop());
                scroll.fullScroll(View.FOCUS_DOWN);
            });
            onView(withId(R.id.btnAddPlan)).perform(click());
            onView(withId(R.id.edt_trip_name)).check(matches(withText("Khám phá " + destination.getTenDiaDiem())));
            androidx.test.espresso.Espresso.pressBack();
        }
    }
    @Test public void privateProviderRejectsAccountAndMutationUris(){
        assertThrows(IllegalArgumentException.class,()->context.getContentResolver().query(android.net.Uri.parse("content://com.example.projectcuoikiltdd.travel/accounts"),null,null,null,null));
        assertThrows(UnsupportedOperationException.class,()->context.getContentResolver().delete(android.net.Uri.parse("content://com.example.projectcuoikiltdd.travel/trips"),null,null));
    }
}
