package com.example.projectcuoikiltdd.activity;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.DanhMuc;
import com.example.projectcuoikiltdd.data.entity.DiaDiem;
import com.example.projectcuoikiltdd.data.entity.TripDraft;
import com.example.projectcuoikiltdd.viewmodel.ChatViewModel;
import com.example.projectcuoikiltdd.viewmodel.ChuyenDiViewModel;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AiFlowTest {
    private String originalLanguage;
    private AiTestServer server;
    private final ArrayList<ActivityScenario<?>> scenarios = new ArrayList<>();

    
@Before public void setup() throws Exception {
        originalLanguage=context().getSharedPreferences("preferences",0).getString("language","vi");
        context().getSharedPreferences("preferences",0).edit().putString("language","vi").commit();
        server = new AiTestServer();
    }

    @After public void cleanup() throws Exception {
        for (int index = scenarios.size() - 1; index >= 0; index--) scenarios.get(index).close();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for (Activity activity : new ArrayList<>(ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(Stage.RESUMED))) activity.finish();
        });
        if (server != null) server.close();
        context().getSharedPreferences("preferences",0).edit().putString("language",originalLanguage).commit();
    }

    private Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }

    private <T extends Activity> ActivityScenario<T> launch(Class<T> type) {
        ActivityScenario<T> scenario = ActivityScenario.launch(new Intent(context(), type));
        scenarios.add(scenario);
        return scenario;
    }

    private void send(ActivityScenario<ChatActivity> scenario, String text) {
        scenario.onActivity(activity -> {
            ((EditText) activity.findViewById(R.id.chatInput)).setText(text);
            activity.findViewById(R.id.chatSend).performClick();
        });
    }

    private ChatViewModel chat(Activity activity) { return new ViewModelProvider((ChatActivity) activity).get(ChatViewModel.class); }
    private ChuyenDiViewModel trip(Activity activity) {
        return new ViewModelProvider((ChiTietChuyenDiActivity) activity).get(ChuyenDiViewModel.class);
    }

    private void await(Runnable assertion) throws Exception { await(8000, assertion); }
    private void await(long timeout, Runnable assertion) throws Exception {
        long end = android.os.SystemClock.elapsedRealtime() + timeout;
        AssertionError last = null;
        do {
            try { assertion.run(); return; }
            catch (AssertionError failure) { last = failure; }
            Thread.sleep(50);
        } while (android.os.SystemClock.elapsedRealtime() < end);
        throw last == null ? new AssertionError("Timed out") : last;
    }

    private String answer(String text) {
        return "{\"status\":\"ANSWER\",\"reply\":\"" + text + "\",\"places\":[],\"itinerary\":null}";
    }

    private String place() {
        return "{\"id\":1,\"tenDiaDiem\":\"Đồi chè Cầu Đất\",\"diaChi\":\"Đà Lạt, Lâm Đồng\","
                + "\"moTa\":\"Cảnh quan cao nguyên.\",\"giaVe\":null,\"viDo\":null,\"kinhDo\":null}";
    }

    private String planResponse() {
        return "{\"status\":\"ANSWER\",\"reply\":\"Lịch trình nháp\",\"places\":[" + place() + "],\"itinerary\":{"
                + "\"destination\":\"Đà Lạt\",\"startDate\":\"2026-12-05\",\"endDate\":\"2026-12-05\","
                + "\"days\":[{\"date\":\"2026-12-05\",\"stops\":[{\"placeId\":1,\"period\":\"MORNING\","
                + "\"note\":\"Tham quan đồi chè.\"}]}]}}";
    }

    private String threeDayProposalResponse() throws Exception {
        org.json.JSONArray places = new org.json.JSONArray();
        org.json.JSONArray days = new org.json.JSONArray();
        String[] names = {"Tràng An", "Mù Cang Chải", "Fansipan"};
        String[] areas = {"Ninh Bình", "Yên Bái", "Lào Cai"};
        for (int index = 0; index < 3; index++) {
            places.put(new JSONObject(place()).put("id", index + 1).put("tenDiaDiem", names[index]).put("diaChi", areas[index]));
            days.put(new JSONObject().put("date", JSONObject.NULL).put("stops", new org.json.JSONArray().put(
                    new JSONObject().put("placeId", index + 1).put("period", "MORNING").put("note", "Ghi chú ngày " + (index + 1)))));
        }
        return new JSONObject().put("status", "ANSWER").put("reply", "Mình gợi ý lịch trình 3 ngày dưới đây.")
                .put("places", places).put("itinerary", new JSONObject().put("destination", "Ninh Bình, Yên Bái, Lào Cai")
                        .put("startDate", JSONObject.NULL).put("endDate", JSONObject.NULL).put("days", days)).toString();
    }

    @Test public void suggestThreeDaysInChatThenCreateKeepsExactlyThatPlan() throws Exception {
        server.replies.add(new AiTestServer.Reply(200, threeDayProposalResponse()));
        ActivityScenario<ChatActivity> screen = launch(ChatActivity.class);
        send(screen, "Gợi ý lịch trình 3 ngày rồi tạo");
        await(() -> screen.onActivity(activity -> assertEquals(2, chat(activity).messages.size())));
        screen.recreate();
        for (int day = 1; day <= 3; day++) onView(withText("Ngày " + day)).check(matches(withText("Ngày " + day)));
        screen.onActivity(activity -> activity.<androidx.recyclerview.widget.RecyclerView>findViewById(R.id.chatMessages).scrollBy(0, 5000));
        onView(withText(R.string.plan_create)).perform(click());
        await(() -> assertNotNull(resumed(TaoChuyenDiActivity.class)));
        AtomicReference<Intent> intent = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            TaoChuyenDiActivity form = resumed(TaoChuyenDiActivity.class);
            intent.set(new Intent(form.getIntent()));
            form.finish();
        });
        ActivityScenario<TaoChuyenDiActivity> form = ActivityScenario.launch(intent.get());
        scenarios.add(form);
        form.recreate();
        form.onActivity(activity -> {
            java.util.Calendar today = MonthCalendar.today();
            String description = activity.getString(R.string.trip_calendar_full_date,
                    today.get(java.util.Calendar.DAY_OF_MONTH), today.get(java.util.Calendar.MONTH) + 1,
                    today.get(java.util.Calendar.YEAR));
            assertTrue(clickDescription(activity.findViewById(R.id.createTripCalendarDays), description));
            activity.findViewById(R.id.btn_save_trip).performClick();
        });
        int id = awaitSavedTrip();
        AppDatabase db = AppDatabase.getDatabase(context());
        try {
            TripDraft saved = TripDraft.fromJson(db.chuyenDiDao().findNow(id).getLichTrinhJson());
            assertEquals(3, saved.days.size());
            assertEquals("Ghi chú ngày 2", saved.days.get(1).stops.get(0).note);
            assertEquals("Mù Cang Chải", saved.place(2).name);
            assertEquals(TripDraft.isoDate(MonthCalendar.today()), saved.startDate);
            assertEquals(1, server.calls.get());
        } finally {
            db.chuyenDiDao().delete(db.chuyenDiDao().findNow(id));
        }
    }

    @Test public void itineraryReplyOffersCreateButtonAndKeepsThreeDaysInForm() throws Exception {
        server.replies.add(new AiTestServer.Reply(200, new JSONObject().put("status", "NEEDS_INPUT")
                .put("reply", "Nhấn Tạo lịch trình để chọn điểm đến và ngày khởi hành.")
                .put("places", new org.json.JSONArray()).put("itinerary", JSONObject.NULL)
                .put("tripSetup", new JSONObject().put("durationDays", 3).put("destination", "Đà Lạt")
                        .put("startDate", JSONObject.NULL).put("endDate", JSONObject.NULL)).toString()));
        ActivityScenario<ChatActivity> screen = launch(ChatActivity.class);
        send(screen, "Lên cho tôi 1 lịch trình đi 3 ngày");
        await(() -> screen.onActivity(activity -> assertEquals(2, chat(activity).messages.size())));
        screen.recreate();
        onView(withText(R.string.plan_create)).perform(click());
        await(() -> assertNotNull(resumed(TaoChuyenDiActivity.class)));
        AtomicReference<Intent> intent = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            TaoChuyenDiActivity activity = resumed(TaoChuyenDiActivity.class);
            assertEquals("Đà Lạt", ((EditText) activity.findViewById(R.id.edt_destination)).getText().toString());
            assertEquals("Lịch trình 3 ngày", ((EditText) activity.findViewById(R.id.edt_trip_name)).getText().toString());
            assertEquals("", ((TextView) activity.findViewById(R.id.tv_start_date)).getText().toString());
            intent.set(new Intent(activity.getIntent()));
            activity.finish();
        });
        ActivityScenario<TaoChuyenDiActivity> form = ActivityScenario.launch(intent.get());
        scenarios.add(form);
        form.recreate();
        form.onActivity(activity -> {
            java.util.Calendar today = MonthCalendar.today();
            String description = activity.getString(R.string.trip_calendar_full_date,
                    today.get(java.util.Calendar.DAY_OF_MONTH), today.get(java.util.Calendar.MONTH) + 1,
                    today.get(java.util.Calendar.YEAR));
            assertTrue(clickDescription(activity.findViewById(R.id.createTripCalendarDays), description));
            java.util.Calendar end = (java.util.Calendar) today.clone();
            end.add(java.util.Calendar.DAY_OF_MONTH, 2);
            String expected = String.format(java.util.Locale.getDefault(), "%02d/%02d/%d",
                    end.get(java.util.Calendar.DAY_OF_MONTH), end.get(java.util.Calendar.MONTH) + 1,
                    end.get(java.util.Calendar.YEAR));
            assertEquals(expected, ((TextView) activity.findViewById(R.id.tv_end_date)).getText().toString());
        });
        assertEquals(1, server.calls.get());
    }

    @Test public void rotateWhileWaitingAndDoubleSendProduceOneExchange() throws Exception {
        AiTestServer.Reply reply = new AiTestServer.Reply(200, answer("Chào bạn")).hold();
        server.replies.add(reply);
        ActivityScenario<ChatActivity> screen = launch(ChatActivity.class);
        send(screen, "Xin chào Việt Hành");
        assertEquals("Xin chào Việt Hành", server.takeRequest().json().getString("message"));
        screen.onActivity(activity -> activity.findViewById(R.id.chatSend).performClick());
        screen.recreate();
        screen.onActivity(activity -> {
            assertTrue(chat(activity).busy);
            assertEquals(1, chat(activity).messages.size());
        });
        reply.gate.countDown();
        await(() -> screen.onActivity(activity -> {
            assertFalse(chat(activity).busy);
            assertEquals(2, chat(activity).messages.size());
            assertEquals("Chào bạn", chat(activity).messages.get(1).content);
        }));
        assertEquals(1, server.calls.get());
    }

    @Test public void newConversationIgnoresOldResponseAndResetsHistory() throws Exception {
        AiTestServer.Reply old = new AiTestServer.Reply(200, answer("Phản hồi cũ")).hold();
        server.replies.add(old);
        server.replies.add(new AiTestServer.Reply(200, answer("Phản hồi mới")));
        ActivityScenario<ChatActivity> screen = launch(ChatActivity.class);
        send(screen, "Tin cũ");
        server.takeRequest();
        screen.onActivity(activity -> activity.findViewById(R.id.chatNew).performClick());
        send(screen, "Tin mới");
        assertEquals(0, server.takeRequest().json().getJSONArray("history").length());
        await(() -> screen.onActivity(activity -> assertEquals(2, chat(activity).messages.size())));
        old.gate.countDown();
        assertTrue(old.completed.await(3, TimeUnit.SECONDS));
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        screen.recreate();
        screen.onActivity(activity -> {
            assertEquals(2, chat(activity).messages.size());
            assertEquals("Tin mới", chat(activity).messages.get(0).content);
            assertEquals("Phản hồi mới", chat(activity).messages.get(1).content);
        });
    }

    @Test public void rateLimitWaitsAndRetryDoesNotDuplicateUserMessage() throws Exception {
        AiTestServer.Reply limited = new AiTestServer.Reply(429,
                "{\"message\":\"Chờ giới hạn yêu cầu\",\"retryable\":true}");
        limited.retryAfter = "2";
        server.replies.add(limited);
        server.replies.add(new AiTestServer.Reply(200, answer("Đã thử lại")));
        ActivityScenario<ChatActivity> screen = launch(ChatActivity.class);
        send(screen, "Đà Lạt");
        await(() -> screen.onActivity(activity -> assertTrue(chat(activity).hasFailedMessage())));
        screen.onActivity(activity -> {
            assertFalse(activity.findViewById(R.id.chatRetry).isEnabled());
            chat(activity).retry();
            assertEquals(1, chat(activity).messages.size());
        });
        assertEquals(1, server.calls.get());
        screen.recreate();
        await(5000, () -> screen.onActivity(activity -> assertTrue(activity.findViewById(R.id.chatRetry).isEnabled())));
        screen.onActivity(activity -> activity.findViewById(R.id.chatRetry).performClick());
        await(() -> screen.onActivity(activity -> assertEquals(2, chat(activity).messages.size())));
        assertEquals(2, server.calls.get());
    }

    @Test public void timeoutMalformedResponseAndEditKeepRecoverableMessage() throws Exception {
        server.replies.add(new AiTestServer.Reply(504, "{\"message\":\"Quá thời gian chờ\",\"retryable\":true}"));
        server.replies.add(new AiTestServer.Reply(200, "{"));
        server.replies.add(new AiTestServer.Reply(200, answer("Đã phục hồi")));
        ActivityScenario<ChatActivity> screen = launch(ChatActivity.class);
        send(screen, "Tin cần sửa");
        await(() -> screen.onActivity(activity -> assertTrue(chat(activity).hasFailedMessage())));
        screen.onActivity(activity -> {
            assertEquals("Quá thời gian chờ", chat(activity).error);
            activity.findViewById(R.id.chatEdit).performClick();
            assertEquals("Tin cần sửa", ((EditText) activity.findViewById(R.id.chatInput)).getText().toString());
            assertEquals(0, chat(activity).messages.size());
        });
        send(screen, "Tin đã sửa");
        await(() -> screen.onActivity(activity -> assertTrue(chat(activity).hasFailedMessage())));
        screen.onActivity(activity -> {
            assertTrue(chat(activity).error.contains("Phản hồi chưa hợp lệ"));
            activity.findViewById(R.id.chatRetry).performClick();
        });
        await(() -> screen.onActivity(activity -> assertEquals(2, chat(activity).messages.size())));
        screen.onActivity(activity -> assertEquals("Tin đã sửa", chat(activity).messages.get(0).content));
    }

    @Test public void realSocketReadTimeoutRetainsMessageForRetry() throws Exception {
        AiTestServer.Reply stalled = new AiTestServer.Reply(200, answer("Phản hồi quá trễ")).hold();
        server.replies.add(stalled);
        ActivityScenario<ChatActivity> screen = launch(ChatActivity.class);
        send(screen, "Kiểm tra kết nối chậm");
        server.takeRequest();
        await(47000, () -> screen.onActivity(activity -> assertTrue(chat(activity).hasFailedMessage())));
        screen.onActivity(activity -> {
            assertFalse(chat(activity).busy);
            assertTrue(chat(activity).retryable);
            assertEquals(1, chat(activity).messages.size());
            assertTrue(chat(activity).error.contains("Chưa nhận được phản hồi"));
        });
        stalled.gate.countDown();
    }

    @Test public void disconnectedBackendKeepsOneMessageAndAllowsEditing() throws Exception {
        server.close();
        ActivityScenario<ChatActivity> screen = launch(ChatActivity.class);
        send(screen, "Tin khi mất mạng");
        await(() -> screen.onActivity(activity -> assertTrue(chat(activity).hasFailedMessage())));
        screen.onActivity(activity -> {
            assertTrue(chat(activity).retryable);
            assertEquals(1, chat(activity).messages.size());
            assertFalse(activity.findViewById(R.id.chatSend).isEnabled());
            activity.findViewById(R.id.chatEdit).performClick();
            assertEquals("Tin khi mất mạng", ((EditText) activity.findViewById(R.id.chatInput)).getText().toString());
            assertTrue(activity.findViewById(R.id.chatSend).isEnabled());
        });
    }

    @Test public void missingPlaceAndConfigurationErrorHaveRecoveryActions() throws Exception {
        server.replies.add(new AiTestServer.Reply(200,
                "{\"status\":\"ANSWER\",\"reply\":\"Khám phá Đà Lạt\",\"places\":[" + place() + "],\"itinerary\":null}"));
        server.replies.add(new AiTestServer.Reply(404, "{}"));
        server.replies.add(new AiTestServer.Reply(503, "{\"message\":\"Kiểm tra cấu hình backend\",\"retryable\":false}"));
        ActivityScenario<ChatActivity> screen = launch(ChatActivity.class);
        send(screen, "Đà Lạt");
        await(() -> screen.onActivity(activity -> assertEquals(2, chat(activity).messages.size())));
        onView(withId(R.id.chatPlaceName)).perform(click());
        await(() -> screen.onActivity(activity -> {
            assertFalse(chat(activity).busy);
            assertNotNull(chat(activity).error);
            assertTrue(chat(activity).error.contains("Địa điểm đã mất"));
            assertNull(chat(activity).selectedName);
        }));
        send(screen, "Tin khi chưa cấu hình");
        await(() -> screen.onActivity(activity -> assertTrue(chat(activity).hasFailedMessage())));
        screen.onActivity(activity -> {
            assertFalse(chat(activity).retryable);
            assertEquals(View.GONE, activity.findViewById(R.id.chatRetry).getVisibility());
            assertEquals(View.VISIBLE, activity.findViewById(R.id.chatEdit).getVisibility());
        });
    }

    @Test public void detailLoadsSourceDataAndAsksAboutSelectedPlace() throws Exception {
        server.replies.add(new AiTestServer.Reply(200,
                "{\"status\":\"ANSWER\",\"reply\":\"Khám phá Đà Lạt\",\"places\":[" + place() + "],\"itinerary\":null}"));
        server.replies.add(new AiTestServer.Reply(200, place()));
        server.replies.add(new AiTestServer.Reply(200, answer("Chưa có dữ liệu giá vé")));
        ActivityScenario<ChatActivity> screen = launch(ChatActivity.class);
        send(screen, "Đà Lạt");
        server.takeRequest();
        await(() -> screen.onActivity(activity -> assertEquals(2, chat(activity).messages.size())));
        onView(withId(R.id.chatPlaceName)).perform(click());
        assertEquals("/api/dia-diem/1", server.takeRequest().path);
        await(() -> assertNotNull(resumed(DetailActivity.class)));
        onView(withId(R.id.placeName)).check(matches(withText("Đồi chè Cầu Đất")));
        onView(withId(R.id.placePrice)).check(matches(withText(R.string.chat_price_unknown)));
        onView(withId(R.id.btnBackTop)).perform(click());
        send(screen, "Giá vé ở đó bao nhiêu?");
        assertEquals(1, server.takeRequest().json().getJSONObject("context").getInt("selectedPlaceId"));
    }

    @Test public void createWithAiSavesOnceAcrossRotation() throws Exception {
        String today = TripDraft.isoDate(MonthCalendar.today());
        AiTestServer.Reply generated = new AiTestServer.Reply(200, planResponse().replace("2026-12-05", today)).hold();
        server.replies.add(generated);
        String name = "Chuyến tạo bằng AI " + java.util.UUID.randomUUID();
        ActivityScenario<TaoChuyenDiActivity> form = launch(TaoChuyenDiActivity.class);
        form.onActivity(activity -> {
            activity.<EditText>findViewById(R.id.edt_trip_name).setText(name);
            activity.findViewById(R.id.chip_dalat).performClick();
            selectToday(activity);
            activity.findViewById(R.id.btn_save_trip).performClick();
            activity.findViewById(R.id.btn_save_trip).performClick();
        });
        assertEquals(today, server.takeRequest().json().getJSONObject("context").getString("startDate"));
        form.recreate();
        generated.gate.countDown();
        int id = awaitSavedTrip();
        AppDatabase db = AppDatabase.getDatabase(context());
        try {
            var saved = db.chuyenDiDao().findNow(id);
            assertEquals(name, saved.getTenChuyenDi());
            assertEquals("Đồi chè Cầu Đất", TripDraft.fromJson(saved.getLichTrinhJson()).place(1).name);
            assertEquals(1, server.calls.get());
        } finally {
            db.chuyenDiDao().delete(db.chuyenDiDao().findNow(id));
        }
    }

    @Test public void onePlaceIsSavedAcrossTwoAiRequestsForAnEightDayTrip() throws Exception {
        var start = MonthCalendar.today();
        start.set(java.util.Calendar.DAY_OF_MONTH, 5);
        var finish = (java.util.Calendar) start.clone();
        finish.add(java.util.Calendar.DAY_OF_MONTH, 7);
        server.replies.add(new AiTestServer.Reply(200, repeatedPlacePlan(start, 7)));
        server.replies.add(new AiTestServer.Reply(200, repeatedPlacePlan(finish, 1)));

        String name = "Một địa điểm trong tám ngày " + java.util.UUID.randomUUID();
        Intent intent = new Intent(context(), TaoChuyenDiActivity.class)
                .putExtra(DetailActivity.EXTRA_PLACE_ID, 1)
                .putExtra(DetailActivity.EXTRA_PLACE_NAME, "Đồi chè Cầu Đất")
                .putExtra(DetailActivity.EXTRA_PLACE_ADDRESS, "Đà Lạt, Lâm Đồng");
        ActivityScenario<TaoChuyenDiActivity> form = ActivityScenario.launch(intent);
        scenarios.add(form);
        form.onActivity(activity -> {
            activity.<EditText>findViewById(R.id.edt_trip_name).setText(name);
            assertEquals("Đồi chè Cầu Đất", activity.<EditText>findViewById(R.id.edt_destination).getText().toString());
            selectDate(activity, start);
            selectDate(activity, finish);
            activity.findViewById(R.id.btn_save_trip).performClick();
        });
        JSONObject first = server.takeRequest().json().getJSONObject("context");
        JSONObject second = server.takeRequest().json().getJSONObject("context");
        assertEquals("Đồi chè Cầu Đất", first.getString("destination"));
        assertEquals("Đồi chè Cầu Đất", second.getString("destination"));
        var lastFirstSegment = (java.util.Calendar) finish.clone();
        lastFirstSegment.add(java.util.Calendar.DAY_OF_MONTH, -1);
        assertEquals(TripDraft.isoDate(lastFirstSegment), first.getString("endDate"));
        assertEquals(TripDraft.isoDate(finish), second.getString("startDate"));

        int id = awaitSavedTrip();
        var trips = AppDatabase.getDatabase(context()).chuyenDiDao();
        try {
            TripDraft saved = TripDraft.fromJson(trips.findNow(id).getLichTrinhJson());
            assertEquals(name, saved.name);
            assertEquals(8, saved.days.size());
            assertEquals(1, saved.places.size());
            for (TripDraft.Day day : saved.days) assertEquals(1, day.stops.get(0).placeId);
            assertEquals(TripDraft.isoDate(finish), saved.days.get(7).date);
        } finally {
            trips.delete(trips.findNow(id));
        }
    }

    private String repeatedPlacePlan(java.util.Calendar firstDay, int count) throws Exception {
        var date = (java.util.Calendar) firstDay.clone();
        var days = new org.json.JSONArray();
        String last = null;
        for (int i = 0; i < count; i++) {
            last = TripDraft.isoDate(date);
            days.put(new JSONObject().put("date", last).put("stops", new org.json.JSONArray().put(
                    new JSONObject().put("placeId", 1).put("period", "MORNING").put("note", "Tham quan đồi chè."))));
            date.add(java.util.Calendar.DAY_OF_MONTH, 1);
        }
        return new JSONObject(planResponse()).put("itinerary", new JSONObject()
                .put("destination", "Đồi chè Cầu Đất").put("startDate", TripDraft.isoDate(firstDay))
                .put("endDate", last).put("days", days)).toString();
    }

    private void selectDate(TaoChuyenDiActivity activity, java.util.Calendar date) {
        View calendar = activity.findViewById(R.id.createTripCalendarDays);
        TextView month = activity.findViewById(R.id.tv_cal_month);
        String heading = activity.getString(R.string.trip_calendar_month,
                date.get(java.util.Calendar.MONTH) + 1, date.get(java.util.Calendar.YEAR));
        assertEquals(heading, month.getText().toString());
        String description = activity.getString(R.string.trip_calendar_full_date,
                date.get(java.util.Calendar.DAY_OF_MONTH), date.get(java.util.Calendar.MONTH) + 1,
                date.get(java.util.Calendar.YEAR));
        assertTrue(clickDescription(calendar, description));
    }

    @Test public void datedChatPlanSavesDirectlyAndCanBeEditedAfterward() throws Exception {
        server.replies.add(new AiTestServer.Reply(200, planResponse()));
        ActivityScenario<ChatActivity> chatScreen = launch(ChatActivity.class);
        send(chatScreen, "Lên lịch tham quan Đà Lạt ngày 05/12/2026");
        await(() -> chatScreen.onActivity(activity -> assertEquals(2, chat(activity).messages.size())));
        chatScreen.onActivity(activity -> activity.<androidx.recyclerview.widget.RecyclerView>findViewById(R.id.chatMessages).scrollBy(0, 5000));
        onView(withText(R.string.plan_create)).perform(click());
        int id = awaitSavedTrip();
        AppDatabase db = AppDatabase.getDatabase(context());
        try {
            assertNotNull(db.chuyenDiDao().findNow(id).getLichTrinhJson());
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> resumed(ChiTietChuyenDiActivity.class).finish());
            ActivityScenario<ChiTietChuyenDiActivity> saved = ActivityScenario.launch(ChiTietChuyenDiActivity.openSaved(context(), id));
            scenarios.add(saved);
            await(() -> saved.onActivity(activity -> assertTrue(trip(activity).ready)));
            saved.onActivity(activity -> {
                activity.findViewById(R.id.planEditSaved).performClick();
                activity.<EditText>findViewById(R.id.planNote).setText("Ghi chú sau khi tạo");
                clickFirstText(activity.findViewById(R.id.planDays), "Chỉnh sửa");
            });
            onView(withText("Tham quan đồi chè.")).perform(replaceText("Ghi chú điểm dừng đã sửa"));
            onView(withText(R.string.plan_apply)).perform(click());
            saved.onActivity(activity -> activity.findViewById(R.id.planSave).performClick());
            await(() -> saved.onActivity(activity -> assertTrue(trip(activity).readOnly)));
            TripDraft reopened = TripDraft.fromJson(db.chuyenDiDao().findNow(id).getLichTrinhJson());
            assertEquals("Ghi chú sau khi tạo", reopened.note);
            assertEquals("Ghi chú điểm dừng đã sửa", reopened.days.get(0).stops.get(0).note);
            assertEquals(1, server.calls.get());
        } finally {
            db.chuyenDiDao().delete(db.chuyenDiDao().findNow(id));
        }
    }

    private int awaitSavedTrip() throws Exception {
        int[] saved = {0};
        await(() -> InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            ChiTietChuyenDiActivity details = resumed(ChiTietChuyenDiActivity.class);
            assertNotNull(details);
            assertTrue(trip(details).ready);
            assertTrue(trip(details).readOnly);
            saved[0] = details.getIntent().getIntExtra(ChiTietChuyenDiActivity.EXTRA_ID, 0);
            assertTrue(saved[0] > 0);
        }));
        return saved[0];
    }

    private void selectToday(TaoChuyenDiActivity activity) {
        var today = MonthCalendar.today();
        String description = activity.getString(R.string.trip_calendar_full_date,
                today.get(java.util.Calendar.DAY_OF_MONTH), today.get(java.util.Calendar.MONTH) + 1,
                today.get(java.util.Calendar.YEAR));
        View calendar = activity.findViewById(R.id.createTripCalendarDays);
        assertTrue(clickDescription(calendar, description));
        assertTrue(clickDescription(calendar, description));
    }

    @Test public void manualTripFormWorksWithoutAiOrNetwork() throws Exception {
        String fixtureName = "Chuyến tự lên kế hoạch " + java.util.UUID.randomUUID();
        var start = MonthCalendar.today();
        start.set(java.util.Calendar.DAY_OF_MONTH, 5);
        var end = (java.util.Calendar) start.clone();
        end.add(java.util.Calendar.DAY_OF_MONTH, 9);
        ActivityScenario<TaoChuyenDiActivity> form = launch(TaoChuyenDiActivity.class);
        form.onActivity(activity -> {
            ((EditText) activity.findViewById(R.id.edt_trip_name)).setText(fixtureName);
            activity.findViewById(R.id.chip_dalat).performClick();
            selectDate(activity, start);
            selectDate(activity, end);
            activity.findViewById(R.id.box_ai_suggest).performClick();
            activity.findViewById(R.id.btn_save_trip).performClick();
        });
        AppDatabase database = AppDatabase.getDatabase(context());
        int[] savedId = {0};
        try {
            int openedId = awaitSavedTrip();
            await(() -> {
                try (var cursor = database.getOpenHelper().getReadableDatabase().query(
                        "SELECT idChuyenDi FROM ChuyenDi WHERE tenChuyenDi = ?", new Object[]{fixtureName})) {
                    assertTrue(cursor.moveToFirst());
                    savedId[0] = cursor.getInt(0);
                }
            });
            var saved = database.chuyenDiDao().findNow(savedId[0]);
            assertEquals(openedId, saved.getIdChuyenDi());
            assertEquals(fixtureName, saved.getTenChuyenDi());
            assertNull(saved.getLichTrinhJson());
            assertEquals(TripDraft.isoDate(start), TripDraft.isoDate(saved.getNgayBatDau()));
            assertEquals(TripDraft.isoDate(end), TripDraft.isoDate(saved.getNgayKetThuc()));
            assertEquals(0, server.calls.get());
        } finally {
            if (savedId[0] > 0) database.chuyenDiDao().delete(database.chuyenDiDao().findNow(savedId[0]));
        }
    }

    @Test public void manualTripAddsTheSelectedPlaceToEveryDay() throws Exception {
        var database = AppDatabase.getDatabase(context());
        String placeName = "Điểm tham quan " + java.util.UUID.randomUUID();
        var category = new DanhMuc(placeName);
        category.setIdDanhMuc((int) database.danhMucDao().insert(category));
        var place = new DiaDiem(category.getIdDanhMuc(), placeName, "Ninh Bình",
                20.25, 105.9, "Địa điểm kiểm thử", "", 0);
        int placeId = (int) database.diaDiemDao().insert(place);
        int savedId = 0;
        try {
            var start = MonthCalendar.today();
            start.set(java.util.Calendar.DAY_OF_MONTH, 5);
            var end = (java.util.Calendar) start.clone();
            end.add(java.util.Calendar.DAY_OF_MONTH, 9);
            var intent = new Intent(context(), TaoChuyenDiActivity.class)
                    .putExtra(DetailActivity.EXTRA_PLACE_ID, placeId)
                    .putExtra(DetailActivity.EXTRA_PLACE_NAME, placeName)
                    .putExtra(DetailActivity.EXTRA_PLACE_ADDRESS, place.getDiaChi());
            var form = ActivityScenario.<TaoChuyenDiActivity>launch(intent);
            scenarios.add(form);
            form.onActivity(activity -> {
                selectDate(activity, start);
                selectDate(activity, end);
                activity.findViewById(R.id.box_ai_suggest).performClick();
                activity.findViewById(R.id.btn_save_trip).performClick();
            });

            savedId = awaitSavedTrip();
            var saved = database.chuyenDiDao().findNow(savedId);
            var schedule = TripDraft.fromJson(saved.getLichTrinhJson());
            assertEquals(10, schedule.days.size());
            assertEquals(1, schedule.places.size());
            assertTrue(schedule.place(placeId).local);
            for (TripDraft.Day day : schedule.days) {
                assertEquals(1, day.stops.size());
                assertEquals(placeId, day.stops.get(0).placeId);
            }
            assertEquals(0, server.calls.get());
        } finally {
            if (savedId > 0) database.chuyenDiDao().delete(database.chuyenDiDao().findNow(savedId));
            database.danhMucDao().delete(category);
        }
    }

    private <T extends Activity> T resumed(Class<T> type) {
        AtomicReference<T> result = new AtomicReference<>();
        Runnable read = () -> {
            for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)) {
                if (type.isInstance(activity)) result.set(type.cast(activity));
            }
        };
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) read.run();
        else InstrumentationRegistry.getInstrumentation().runOnMainSync(read);
        return result.get();
    }

    private boolean clickDescription(View view, String description) {
        if (description.contentEquals(view.getContentDescription() == null ? "" : view.getContentDescription())) {
            view.performClick();
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                if (clickDescription(group.getChildAt(index), description)) return true;
            }
        }
        return false;
    }

    private boolean clickFirstText(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) {
            view.performClick();
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                if (clickFirstText(group.getChildAt(index), text)) return true;
            }
        }
        return false;
    }

    @Test public void roomCatalogueAndDetailKeepLocalIdentity() throws Exception {
        AppDatabase database = AppDatabase.getDatabase(context());
        await(() -> assertFalse(database.diaDiemDao().getAllNow().isEmpty()));
        var catalogue = database.diaDiemDao().getAllNow();
        assertFalse(catalogue.isEmpty());
        var local = catalogue.get(0);
        JSONObject place = new JSONObject().put("id", local.getIdDiadiem()).put("tenDiaDiem", local.getTenDiaDiem())
                .put("diaChi", local.getDiaChi()).put("moTa", local.getMoTa()).put("giaVe", local.getGiaVe());
        server.replies.add(new AiTestServer.Reply(200, new JSONObject().put("status", "ANSWER").put("reply", "Gợi ý địa điểm")
                .put("source", "ROOM").put("places", new org.json.JSONArray().put(place)).put("itinerary", JSONObject.NULL).toString()));
        var repository = new com.example.projectcuoikiltdd.data.repository.ChatRepository(context());
        var result = repository.send(repository.request("Gợi ý", java.util.Collections.emptyList(), null));
        JSONObject request = server.takeRequest().json();
        assertEquals(catalogue.size(), request.getJSONArray("catalogue").length());
        assertEquals(local.getTenDiaDiem(), request.getJSONArray("catalogue").getJSONObject(0).getString("tenDiaDiem"));
        assertTrue(result.places.get(0).local);
        assertEquals(local.getTenDiaDiem(), repository.detail(result.places.get(0)).name);
        assertEquals(1, server.calls.get());
    }
}
