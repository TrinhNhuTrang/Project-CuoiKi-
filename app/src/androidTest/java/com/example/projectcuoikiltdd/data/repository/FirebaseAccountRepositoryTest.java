package com.example.projectcuoikiltdd.data.repository;

import static org.junit.Assert.*;

import android.content.Context;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.NguoiDung;
import com.example.projectcuoikiltdd.data.firebase.FirebaseProfile;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class FirebaseAccountRepositoryTest {
    private Context context;
    private AppDatabase database;

    @Before public void open() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
    }

    @After public void close() {
        database.close();
    }

    @Test public void sameUidUpdatesTheProfileAndKeepsTheLocalOwnerId() {
        NguoiDung first = save("uid-1", "demo@example.test", "Tên cũ", "");
        NguoiDung updated = save("uid-1", "new@example.test", "Tên mới", "0901234567");
        assertEquals(first.getIdNguoiDung(), updated.getIdNguoiDung());
        assertNull(updated.getMatKhau());
        assertEquals("Tên mới", database.nguoiDungDao().getByFirebaseUid("uid-1").getHoTen());
        assertEquals("0901234567", database.nguoiDungDao().getByFirebaseUid("uid-1").getSoDienThoai());
        assertNull(database.nguoiDungDao().getByEmail("demo@example.test"));
        assertNull(database.nguoiDungDao().login("new@example.test", "Password123"));
    }

    @Test public void anotherUidCannotTakeOverAnExistingEmail() {
        database.nguoiDungDao().insert(new NguoiDung("Tài khoản thiết bị", "old@example.test", "legacy", ""));
        assertThrows(IllegalStateException.class, () -> save("uid-1", "OLD@example.test", "Tên khác", ""));
        save("uid-1", "firebase@example.test", "Tài khoản Firebase", "");
        assertThrows(IllegalStateException.class, () -> save("uid-2", "firebase@example.test", "Tên khác", ""));
        assertEquals("Tài khoản thiết bị", database.nguoiDungDao().getByEmail("old@example.test").getHoTen());
        assertEquals("Tài khoản Firebase", database.nguoiDungDao().getByFirebaseUid("uid-1").getHoTen());
        assertNull(database.nguoiDungDao().getByFirebaseUid("uid-2"));
    }

    private NguoiDung save(String uid, String email, String name, String phone) {
        return FirebaseAccountRepository.saveLocalProfile(context, database, new FirebaseProfile(uid, email, name, phone));
    }
}
