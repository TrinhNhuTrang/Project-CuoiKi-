package com.example.projectcuoikiltdd;

import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import com.example.projectcuoikiltdd.activity.DetailActivity;
import com.example.projectcuoikiltdd.activity.DiaDiemYeuThichActivity;
import com.example.projectcuoikiltdd.activity.LichTrinhActivity;
import com.example.projectcuoikiltdd.activity.LoginActivity;
import com.example.projectcuoikiltdd.activity.MainActivity;
import com.example.projectcuoikiltdd.activity.ProfileActivity;
import com.example.projectcuoikiltdd.activity.RegisterActivity;
import com.example.projectcuoikiltdd.activity.TimKiemActivity;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.NguoiDung;
import com.example.projectcuoikiltdd.data.entity.TripDraft;
import com.example.projectcuoikiltdd.data.firebase.FirebaseGateway;
import com.example.projectcuoikiltdd.data.repository.ChuyenDiRepository;
import com.example.projectcuoikiltdd.utils.UserSession;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class AuthFlowTest {
    private String originalLanguage;
    private Context context;
    private AppDatabase db;
    private UserSession session;
    private NguoiDung account;
    private NguoiDung original;
    private boolean originalRemembered;
    private final ArrayList<ActivityScenario<?>> scenarios = new ArrayList<>();
    private final ArrayList<String> tripTokens = new ArrayList<>();
    private final ArrayList<String> accountEmails = new ArrayList<>();
    private final ArrayList<com.example.projectcuoikiltdd.data.entity.DiaDiem> placeFixtures = new ArrayList<>();
    private final ArrayList<com.example.projectcuoikiltdd.data.entity.DanhMuc> categoryFixtures = new ArrayList<>();
    private static final String PASSWORD = "TestPass123 ";

    @Before public void setup() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        originalLanguage=context.getSharedPreferences("preferences",0).getString("language","vi");
        context.getSharedPreferences("preferences",0).edit().putString("language","vi").commit();
        db = AppDatabase.getDatabase(context);
        session = UserSession.getInstance(context);
        if (session.isLoggedIn()) {
            original = new NguoiDung(session.getUserName(), session.getUserEmail(), "", "");
            original.setIdNguoiDung(session.getCurrentUserId(context));
        }
        originalRemembered = context.getSharedPreferences("user_session", Context.MODE_PRIVATE).contains("user_id");
        session.logout();
        account = new NguoiDung("Tài khoản kiểm thử", "auth-" + UUID.randomUUID() + "@example.test", PASSWORD, "");
        account.setIdNguoiDung((int) db.nguoiDungDao().insert(account));
        accountEmails.add(account.getEmail());
    }

    @After public void cleanup() {
        for (int i = scenarios.size() - 1; i >= 0; i--) scenarios.get(i).close();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for (Activity activity : new ArrayList<>(ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))) activity.finish();
        });
        for (String token : tripTokens) {
            var trip = db.chuyenDiDao().findByDraft(token);
            if (trip != null) db.chuyenDiDao().delete(trip);
        }
        for (String email : accountEmails) {
            var user = db.nguoiDungDao().getByEmail(email);
            if (user != null) db.nguoiDungDao().delete(user);
        }
        for (var place : placeFixtures) db.diaDiemDao().delete(place);
        for (var category : categoryFixtures) db.danhMucDao().delete(category);
        context.getSharedPreferences("preferences",0).edit().putString("language",originalLanguage).commit();
        if (original == null) session.logout();
        else session.saveUser(context, original, originalRemembered);
    }

    private <T extends Activity> ActivityScenario<T> launch(Class<T> type) {
        ActivityScenario<T> scenario = ActivityScenario.launch(new Intent(context, type));
        scenarios.add(scenario);
        return scenario;
    }

    private void onScreen(Class<? extends Activity> type, Consumer<Activity> action) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Activity found = null;
            for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                if (type.isInstance(activity)) found = activity;
            assertNotNull("Expected screen " + type.getSimpleName(), found);
            action.accept(found);
        });
    }

    private void await(Runnable assertion) throws Exception {
        long end = android.os.SystemClock.elapsedRealtime() + 8000;
        do {
            try { assertion.run(); return; }
            catch (AssertionError failure) {
                if (android.os.SystemClock.elapsedRealtime() >= end) throw failure;
                Thread.sleep(50);
            }
        } while (true);
    }

    private void login(boolean remember, String password) {
        onScreen(LoginActivity.class, activity -> {
            ((EditText) activity.findViewById(R.id.edtLoginEmail)).setText(account.getEmail().toUpperCase(java.util.Locale.ROOT));
            ((EditText) activity.findViewById(R.id.edtLoginPassword)).setText(password);
            ((CheckBox) activity.findViewById(R.id.cbRemember)).setChecked(remember);
            activity.findViewById(R.id.btnLogin).performClick();
        });
    }

    private UserSession reopenedSession() throws Exception {
        var constructor = UserSession.class.getDeclaredConstructor(Context.class);
        constructor.setAccessible(true);
        return constructor.newInstance(context);
    }

    @Test public void itineraryAllFilterRestoresTripsAcrossDatesAndRecreation() throws Exception {
        session.saveUser(context, account, false);
        java.util.Calendar today = java.util.Calendar.getInstance();
        int year = today.get(java.util.Calendar.YEAR);
        int month = today.get(java.util.Calendar.MONTH);
        for (int day : new int[]{10, 20}) {
            java.util.Calendar date = new java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC"));
            date.clear();
            date.set(year, month, day);
            var trip = new com.example.projectcuoikiltdd.data.entity.ChuyenDi(account.getIdNguoiDung(),
                    "Chuyến đi ngày " + day, "Đà Lạt", date.getTimeInMillis(), date.getTimeInMillis(), 0);
            String token = UUID.randomUUID().toString();
            tripTokens.add(token);
            trip.setMaBanNhap(token);
            db.chuyenDiDao().insert(trip);
        }
        var screen = launch(LichTrinhActivity.class);
        await(() -> screen.onActivity(activity -> assertEquals(2,
                ((androidx.recyclerview.widget.RecyclerView) activity.findViewById(R.id.itineraryTrips))
                        .getAdapter().getItemCount())));
        screen.onActivity(activity -> {
            String description = activity.getString(R.string.trip_calendar_full_date, 10, month + 1, year);
            var cells = new ArrayList<android.view.View>();
            activity.findViewById(R.id.itineraryCalendarDays).findViewsWithText(cells, description,
                    android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            assertEquals(1, cells.size());
            cells.get(0).performClick();
            assertEquals(1, ((androidx.recyclerview.widget.RecyclerView) activity.findViewById(R.id.itineraryTrips))
                    .getAdapter().getItemCount());
        });
        onView(withId(R.id.btn_filter_trips)).perform(scrollTo(), click());
        onView(withText("Tất cả (2)")).perform(click());
        screen.onActivity(activity -> assertEquals(2,
                ((androidx.recyclerview.widget.RecyclerView) activity.findViewById(R.id.itineraryTrips))
                        .getAdapter().getItemCount()));
        screen.recreate();
        await(() -> screen.onActivity(activity -> {
            assertEquals(2, ((androidx.recyclerview.widget.RecyclerView) activity.findViewById(R.id.itineraryTrips))
                    .getAdapter().getItemCount());
            assertEquals("Tất cả (2)", ((TextView) activity.findViewById(R.id.tv_filter_label)).getText().toString());
            assertEquals(android.view.View.GONE, activity.findViewById(R.id.tv_viewing_date).getVisibility());
            assertEquals(android.view.View.GONE, activity.findViewById(R.id.itineraryEmpty).getVisibility());
            assertEquals(activity.getString(R.string.trip_calendar_no_selection),
                    ((TextView) activity.findViewById(R.id.tv_legend_selected)).getText().toString());
        }));
    }

    @Test public void guestCanLoginWrongPasswordIsRejectedAndLogoutClearsTask() throws Exception {
        launch(ProfileActivity.class).onActivity(activity -> {
            assertEquals("Khách", ((TextView) activity.findViewById(R.id.tvName)).getText().toString());
            assertEquals("Đăng nhập", ((TextView) activity.findViewById(R.id.profileAuthLabel)).getText().toString());
            activity.findViewById(R.id.btnLogout).performClick();
        });
        await(() -> onScreen(LoginActivity.class, activity -> {}));
        login(true, "wrong-password");
        await(() -> onScreen(LoginActivity.class, activity -> {
            assertTrue(activity.findViewById(R.id.btnLogin).isEnabled());
            assertNotNull(((EditText) activity.findViewById(R.id.edtLoginPassword)).getError());
        }));
        assertFalse(session.isLoggedIn());
        onView(withText(R.string.auth_login_failed)).check(matches(isDisplayed()));
        onView(withText(R.string.auth_try_again)).perform(click());
        onView(withId(R.id.loginErrorMessage)).check(matches(withText(R.string.auth_credentials_invalid)));
        login(true, PASSWORD);
        await(() -> onScreen(MainActivity.class, activity -> activity.findViewById(R.id.homeProfileButton).performClick()));
        await(() -> onScreen(ProfileActivity.class, activity -> {
            assertEquals(account.getHoTen(), ((TextView) activity.findViewById(R.id.tvName)).getText().toString());
            assertEquals(account.getEmail(), ((TextView) activity.findViewById(R.id.tvEmail)).getText().toString());
        }));
        assertEquals(account.getIdNguoiDung(), reopenedSession().getCurrentUserId(context));
        onScreen(ProfileActivity.class, activity -> activity.findViewById(R.id.btnLogout).performClick());
        await(() -> onScreen(LoginActivity.class, activity -> assertTrue(activity.isTaskRoot())));
        assertFalse(session.isLoggedIn());
        assertFalse(reopenedSession().isLoggedIn());
        assertEquals(0, session.getCurrentUserId(context));
        assertEquals("", session.getUserEmail());
    }

    @Test public void validationMessagesRemainVisibleAfterRecreationAndClearWhenEditing() throws Exception {
        var screen = launch(LoginActivity.class);
        screen.onActivity(activity -> {
            activity.findViewById(R.id.btnLogin).performClick();
            assertEquals(activity.getString(R.string.auth_email_required),
                    ((TextView) activity.findViewById(R.id.loginErrorMessage)).getText().toString());
            ((EditText) activity.findViewById(R.id.edtLoginEmail)).setText("email-khong-hop-le");
            activity.findViewById(R.id.btnLogin).performClick();
        });
        screen.recreate();
        onView(withId(R.id.loginErrorMessage)).check(matches(isDisplayed()))
                .check(matches(withText(R.string.auth_email_invalid)));
        screen.onActivity(activity -> {
            ((EditText) activity.findViewById(R.id.edtLoginEmail)).setText(account.getEmail());
            assertEquals(android.view.View.GONE, activity.findViewById(R.id.loginErrorMessage).getVisibility());
            activity.findViewById(R.id.btnLogin).performClick();
            assertEquals(activity.getString(R.string.auth_password_required),
                    ((TextView) activity.findViewById(R.id.loginErrorMessage)).getText().toString());
        });
        assertFalse(session.isLoggedIn());
    }

    @Test public void loginChecksCurrentDatabaseRowsAndCannotUseDeletedAccount() throws Exception {
        org.junit.Assume.assumeFalse(new FirebaseGateway(context).isAvailable());
        // The form must query the current Room table, rather than accepting a built-in account.
        assertNotNull(db.nguoiDungDao().login(account.getEmail(), PASSWORD));
        db.nguoiDungDao().delete(account);
        assertNull(db.nguoiDungDao().login(account.getEmail(), PASSWORD));
        var screen = launch(LoginActivity.class);
        login(true, PASSWORD);
        await(() -> screen.onActivity(activity -> assertNotNull(
                ((EditText) activity.findViewById(R.id.edtLoginPassword)).getError())));
        onView(withText(R.string.auth_login_failed)).check(matches(isDisplayed()));
        onView(withText(R.string.auth_try_again)).perform(click());
        screen.recreate();
        onView(withId(R.id.loginErrorMessage)).check(matches(isDisplayed()))
                .check(matches(withText(R.string.auth_credentials_invalid)));
        assertFalse(session.isLoggedIn());
    }

    @Test public void uncheckedRememberKeepsOnlyTheCurrentProcessSession() throws Exception {
        launch(LoginActivity.class);
        login(false, PASSWORD);
        await(() -> onScreen(MainActivity.class, activity -> {}));
        assertTrue(session.isLoggedIn());
        assertEquals(account.getIdNguoiDung(), session.getCurrentUserId(context));
        assertFalse(reopenedSession().isLoggedIn());
        assertEquals(0, reopenedSession().getCurrentUserId(context));
    }

    @Test public void logoutSeparatesGuestTripsWithoutDeletingAccountTrips() throws Exception {
        session.saveUser(context, account);
        var repository = new ChuyenDiRepository((Application) context.getApplicationContext());
        TripDraft owned = draft("Chuyến tài khoản " + UUID.randomUUID());
        long id = repository.saveDraft(owned);
        session.logout();
        TripDraft guest = draft("Chuyến khách " + UUID.randomUUID());
        long guestId = repository.saveDraft(guest);
        assertEquals(account.getIdNguoiDung(), repository.findNow((int) id).getIdNguoiDung());
        assertEquals(0, repository.findNow((int) guestId).getIdNguoiDung());
        var screen = launch(LichTrinhActivity.class);
        await(() -> screen.onActivity(activity -> {
            var recycler = (androidx.recyclerview.widget.RecyclerView) activity.findViewById(R.id.itineraryTrips);
            assertNotNull(recycler.getAdapter());
            assertTrue(recycler.getAdapter().getItemCount() > 0);
            for (int i = 0; i < recycler.getChildCount(); i++)
                assertFalse(containsText(recycler.getChildAt(i), owned.name));
        }));
        assertNotNull(repository.findNow((int) id));
    }

    private TripDraft draft(String name) {
        TripDraft draft = new TripDraft();
        draft.name = name;
        draft.destination = "Ninh Bình";
        draft.startDate = "2026-12-05";
        draft.endDate = "2026-12-05";
        draft.createEmptyDays();
        tripTokens.add(draft.token);
        return draft;
    }

    private boolean containsText(android.view.View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return true;
        if (view instanceof android.view.ViewGroup) {
            var group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) if (containsText(group.getChildAt(i), text)) return true;
        }
        return false;
    }

    private com.example.projectcuoikiltdd.data.entity.DiaDiem placeFixture() {
        var category = new com.example.projectcuoikiltdd.data.entity.DanhMuc("Thiên nhiên kiểm thử " + UUID.randomUUID());
        category.setIdDanhMuc((int) db.danhMucDao().insert(category)); categoryFixtures.add(category);
        var place = new com.example.projectcuoikiltdd.data.entity.DiaDiem(category.getIdDanhMuc(), "Điểm kiểm thử Đà Lạt " + UUID.randomUUID(),
                "Đà Lạt, Lâm Đồng", 11.94, 108.43, "Đồi cao nguyên và biển mây", "img_da_lat", 0);
        place.setIdDiadiem((int) db.diaDiemDao().insert(place)); placeFixtures.add(place);
        return place;
    }

    @Test public void favoriteTogglePersistsAndFavoritesScreenReadsRoom() throws Exception {
        session.saveUser(context, account);
        var place = placeFixture();
        ActivityScenario<DetailActivity> detail = ActivityScenario.launch(new Intent(context, DetailActivity.class)
                .putExtra(DetailActivity.EXTRA_PLACE_ID, place.getIdDiadiem()));
        scenarios.add(detail);
        await(() -> detail.onActivity(activity -> assertEquals(place.getTenDiaDiem(),
                ((TextView) activity.findViewById(R.id.placeName)).getText().toString())));
        detail.onActivity(activity -> activity.findViewById(R.id.btnHeart).performClick());
        await(() -> assertTrue(db.yeuThichDao().containsNow(account.getIdNguoiDung(), place.getIdDiadiem())));
        var favorites = launch(DiaDiemYeuThichActivity.class);
        await(() -> favorites.onActivity(activity -> assertEquals(1,
                ((androidx.recyclerview.widget.RecyclerView) activity.findViewById(R.id.favoritePlaces)).getAdapter().getItemCount())));
        favorites.onActivity(activity -> activity.findViewById(R.id.tabNature).performClick());
        await(() -> favorites.onActivity(activity -> assertEquals(1,
                ((androidx.recyclerview.widget.RecyclerView) activity.findViewById(R.id.favoritePlaces)).getAdapter().getItemCount())));
        favorites.onActivity(activity -> activity.findViewById(R.id.tabIsland).performClick());
        favorites.onActivity(activity -> assertEquals(0,
                ((androidx.recyclerview.widget.RecyclerView) activity.findViewById(R.id.favoritePlaces)).getAdapter().getItemCount()));
        favorites.onActivity(activity -> activity.findViewById(R.id.tabAll).performClick());
        favorites.onActivity(activity -> ((EditText) activity.findViewById(R.id.edtSearch)).setText("khong khop"));
        favorites.onActivity(activity -> assertEquals(0,
                ((androidx.recyclerview.widget.RecyclerView) activity.findViewById(R.id.favoritePlaces)).getAdapter().getItemCount()));
        favorites.close();
        ActivityScenario<DetailActivity> reopened = ActivityScenario.launch(new Intent(context, DetailActivity.class)
                .putExtra(DetailActivity.EXTRA_PLACE_ID, place.getIdDiadiem()));
        scenarios.add(reopened);
        await(() -> reopened.onActivity(activity -> {
            assertEquals(place.getTenDiaDiem(), ((TextView) activity.findViewById(R.id.placeName)).getText().toString());
            assertEquals("Bỏ yêu thích", activity.findViewById(R.id.btnHeart).getContentDescription().toString());
        }));
        reopened.onActivity(activity -> activity.findViewById(R.id.btnHeart).performClick());
        await(() -> assertFalse(db.yeuThichDao().containsNow(account.getIdNguoiDung(), place.getIdDiadiem())));
    }

    @Test public void unaccentedSearchKeepsCategoryFilterAfterRecreation() throws Exception {
        var place = placeFixture();
        ActivityScenario<TimKiemActivity> screen = ActivityScenario.launch(new Intent(context, TimKiemActivity.class)
                .putExtra(TimKiemActivity.EXTRA_FILTER_CATEGORY_ID, place.getIdDanhMuc()));
        scenarios.add(screen);
        await(() -> screen.onActivity(activity -> assertEquals(1,
                ((androidx.recyclerview.widget.RecyclerView) activity.findViewById(R.id.searchPlaces)).getAdapter().getItemCount())));
        screen.onActivity(activity -> ((EditText) activity.findViewById(R.id.edtSearch)).setText("diem kiem thu da lat"));
        screen.recreate();
        await(() -> screen.onActivity(activity -> {
            assertEquals(1, ((androidx.recyclerview.widget.RecyclerView) activity.findViewById(R.id.searchPlaces)).getAdapter().getItemCount());
            assertEquals("Bộ lọc (1)", ((TextView) activity.findViewById(R.id.btnFilter)).getText().toString());
        }));
    }

    @Test public void registrationValidatesConfirmationAndRejectsDuplicateEmail() throws Exception {
        boolean firebase = new FirebaseGateway(context).isAvailable();
        launch(RegisterActivity.class).onActivity(activity -> {
            ((EditText) activity.findViewById(R.id.edtName)).setText("Người đăng ký");
            ((EditText) activity.findViewById(R.id.edtEmail)).setText(account.getEmail());
            ((EditText) activity.findViewById(R.id.edtPassword)).setText(PASSWORD);
            ((EditText) activity.findViewById(R.id.edtConfirm)).setText("different");
            ((CheckBox) activity.findViewById(R.id.cbAgree)).setChecked(true);
            activity.findViewById(R.id.btnRegister).performClick();
            assertNotNull(((EditText) activity.findViewById(R.id.edtConfirm)).getError());
            ((EditText) activity.findViewById(R.id.edtConfirm)).setText(PASSWORD);
            activity.findViewById(R.id.btnRegister).performClick();
        });
        await(() -> onScreen(RegisterActivity.class, activity -> {
            if (firebase) {
                TextView error = activity.findViewById(R.id.firebaseRegisterError);
                assertEquals(android.view.View.VISIBLE, error.getVisibility());
                assertEquals(activity.getString(R.string.firebase_existing_local_account), error.getText().toString());
            } else {
                assertNotNull(((EditText) activity.findViewById(R.id.edtEmail)).getError());
            }
            assertTrue(activity.findViewById(R.id.btnRegister).isEnabled());
        }));
        assertFalse(session.isLoggedIn());
        if (firebase) return;
        String email = "register-" + UUID.randomUUID() + "@example.test";
        accountEmails.add(email);
        onScreen(RegisterActivity.class, activity -> {
            ((EditText) activity.findViewById(R.id.edtEmail)).setText(email);
            activity.findViewById(R.id.btnRegister).performClick();
        });
        await(() -> onScreen(LoginActivity.class, activity -> {}));
        assertNotNull(db.nguoiDungDao().login(email, PASSWORD));
        assertFalse(session.isLoggedIn());
    }
}
