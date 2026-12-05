package com.example.projectcuoikiltdd.data.database;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.example.projectcuoikiltdd.data.dao.ChuyenDiDao;
import com.example.projectcuoikiltdd.data.dao.DanhGiaDao;
import com.example.projectcuoikiltdd.data.dao.DanhMucDao;
import com.example.projectcuoikiltdd.data.dao.DiaDiemDao;
import com.example.projectcuoikiltdd.data.dao.NguoiDungDao;
import com.example.projectcuoikiltdd.data.dao.YeuThichDao;
import com.example.projectcuoikiltdd.data.entity.ChuyenDi;
import com.example.projectcuoikiltdd.data.entity.DanhGia;
import com.example.projectcuoikiltdd.data.entity.DanhMuc;
import com.example.projectcuoikiltdd.data.entity.DiaDiem;
import com.example.projectcuoikiltdd.data.entity.NguoiDung;
import com.example.projectcuoikiltdd.data.entity.YeuThich;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Database(
        entities = {
                NguoiDung.class,
                DanhMuc.class,
                DiaDiem.class,
                YeuThich.class,
                ChuyenDi.class,
                DanhGia.class
        },
        version = 8,
        exportSchema = false
)
public abstract class AppDatabase extends RoomDatabase {
    public static final Migration MIGRATION_1_2 = tripMigration(1, 2);
    public static final Migration MIGRATION_2_3 = tripMigration(2, 3);
    public static final Migration MIGRATION_3_4 = tripMigration(3, 4);
    public static final Migration MIGRATION_4_5 = tripMigration(4, 5);

    public static final Migration MIGRATION_5_6 = new Migration(5,6) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE NguoiDung ADD COLUMN avatarUri TEXT");
            db.execSQL("ALTER TABLE NguoiDung ADD COLUMN recoveryHash TEXT");
            try(android.database.Cursor c=db.query("SELECT idNguoiDung,matKhau FROM NguoiDung")) {
                while(c.moveToNext()) {
                    String password=c.getString(1);
                    if(password!=null&&!password.startsWith("pbkdf2$"))
                        db.execSQL("UPDATE NguoiDung SET matKhau=? WHERE idNguoiDung=?",new Object[]{com.example.projectcuoikiltdd.utils.Passwords.hash(password),c.getInt(0)});
                }
            }
        }
    };

    public static final Migration MIGRATION_6_7 = new Migration(6,7){
        @Override public void migrate(@NonNull SupportSQLiteDatabase db){
            for(String column:new String[]{"scenery","service","cleanliness","value"})db.execSQL("ALTER TABLE DanhGia ADD COLUMN "+column+" REAL");
        }
    };
    public static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE NguoiDung ADD COLUMN firebaseUid TEXT");
            db.execSQL("CREATE UNIQUE INDEX index_NguoiDung_firebaseUid ON NguoiDung(firebaseUid)");
        }
    };
    public static final Migration[] ALL_MIGRATIONS = {
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8
    };

    private static Migration tripMigration(int from, int to) {
        return new Migration(from, to) {
            @Override public void migrate(@NonNull SupportSQLiteDatabase database) {
                java.util.Set<String> columns = new java.util.HashSet<>();
                try (android.database.Cursor cursor = database.query("PRAGMA table_info(ChuyenDi)")) {
                    int name = cursor.getColumnIndexOrThrow("name");
                    while (cursor.moveToNext()) columns.add(cursor.getString(name));
                }
                for (String column : new String[]{"ghiChu", "maBanNhap", "lichTrinhJson"})
                    if (!columns.contains(column)) database.execSQL("ALTER TABLE ChuyenDi ADD COLUMN " + column + " TEXT");
                database.execSQL("DROP INDEX IF EXISTS index_ChuyenDi_maBanNhap");
            }
        };
    }
    public abstract NguoiDungDao nguoiDungDao();
    public abstract DanhMucDao danhMucDao();
    public abstract DiaDiemDao diaDiemDao();
    public abstract YeuThichDao yeuThichDao();
    public abstract ChuyenDiDao chuyenDiDao();
    public abstract DanhGiaDao danhGiaDao();

    private static volatile AppDatabase INSTANCE;
    private static android.content.SharedPreferences seedState;
    private static final int NUMBER_OF_THREADS = 4;
    public static final ExecutorService databaseWriteExecutor =
            Executors.newFixedThreadPool(NUMBER_OF_THREADS);

    public static AppDatabase getDatabase(final Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    seedState=context.getApplicationContext().getSharedPreferences("database_seed",Context.MODE_PRIVATE);
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    "dulich_db.db"
                            )
                            .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                            .addMigrations(ALL_MIGRATIONS)
                            .addCallback(roomCallback)
                            .build();
                }
            }
        }
        return INSTANCE;
    }

    private static final RoomDatabase.Callback roomCallback = new RoomDatabase.Callback() {
        @Override
        public void onOpen(@NonNull SupportSQLiteDatabase db) {
            super.onOpen(db);

            // Keep the demo owner needed by seeded reviews; never store a plain password.
            try(android.database.Cursor existing=db.query("SELECT 1 FROM NguoiDung WHERE idNguoiDung=1")){
                if(!existing.moveToFirst())db.execSQL("INSERT OR IGNORE INTO NguoiDung (idNguoiDung,hoTen,email,matKhau) VALUES(1,?,?,?)",new Object[]{"Nguyễn Mai Linh","mailinh.travel@gmail.com",com.example.projectcuoikiltdd.utils.Passwords.hash("12345678")});
            }
            databaseWriteExecutor.execute(() -> {
                if (INSTANCE == null) return;
                DiaDiemDao ddDao = INSTANCE.diaDiemDao();
                DanhMucDao dmDao = INSTANCE.danhMucDao();

                // Nếu database chưa có địa điểm nào -> tự động nạp dữ liệu mẫu ngay lập tức
                if (ddDao.getCount() == 0 && !seedState.getBoolean("seeded",false)) {
                    long idThienNhien = dmDao.insert(new DanhMuc("Thiên nhiên"));
                    long idDiTich = dmDao.insert(new DanhMuc("Di tích văn hóa"));
                    long idBienDao = dmDao.insert(new DanhMuc("Nghỉ dưỡng biển"));
                    long idAmThuc = dmDao.insert(new DanhMuc("Ẩm thực"));

                    List<DiaDiem> samplePlaces = new ArrayList<>();

// 1. Tràng An
                    samplePlaces.add(new DiaDiem((int) idDiTich, "Quần thể danh thắng Tràng An",
                            "Xã Trường Yên, Huyện Hoa Lư, Tỉnh Ninh Bình", 20.2506, 105.9745,
                            "Di sản Văn hóa và Thiên nhiên Thế giới được UNESCO công nhận kép với hệ thống hang động đá vôi kỳ vĩ.",
                            "img_trang_an", 250000));

// 2. Mù Cang Chải
                    samplePlaces.add(new DiaDiem((int) idThienNhien, "Ruộng bậc thang Mù Cang Chải",
                            "Huyện Mù Cang Chải, Tỉnh Yên Bái", 21.8492, 104.0864,
                            "Kỳ quan ruộng bậc thang vàng óng trên những sườn đồi Tây Bắc hùng vĩ.",
                            "img_ruong_bac_thang", 0));

// 3. Hội An (Đã đổi từ img_photo1 -> img_hoi_an)
                    samplePlaces.add(new DiaDiem((int) idDiTich, "Phố cổ Hội An",
                            "Phường Minh An, Thành phố Hội An, Tỉnh Quảng Nam", 15.8801, 108.3380,
                            "Đô thị cổ bên sông Hoài với kiến trúc nhà cổ rêu phong, đèn lồng rực rỡ về đêm.",
                            "img_hoi_an", 80000));

// 4. Đà Lạt (Đã đổi từ img_photo2 -> img_da_lat)
                    samplePlaces.add(new DiaDiem((int) idThienNhien, "Đồi Đa Phú",
                            "Thành phố Đà Lạt, Tỉnh Lâm Đồng", 11.9404, 108.4583,
                            "Là địa điểm du lịch nổi tiếng tại Đà Lạt, được yêu thích bởi khung cảnh đồi thông xanh mát, không khí trong lành và cảnh bình minh tuyệt đẹp. Đây là nơi lý tưởng để săn mây, ngắm cảnh và chụp ảnh thiên nhiên.",
                            "img_da_lat", 0));

// 5. Phú Quốc (Đã đổi từ img_photo1 -> img_phu_quoc)
                    samplePlaces.add(new DiaDiem((int) idBienDao, "Bãi Sao Phú Quốc",
                            "Phường An Thới, Thành phố Phú Quốc, Tỉnh Kiên Giang", 10.0564, 104.0353,
                            "Bãi cát trắng mịn như kem cùng làn nước biển xanh ngọc bích trong vắt.",
                            "img_phu_quoc", 0));

// 6. Vịnh Hạ Long (Đã đổi từ img_trang_an -> img_ha_long)
                    samplePlaces.add(new DiaDiem((int) idBienDao, "Vịnh Hạ Long",
                            "Thành phố Hạ Long, Tỉnh Quảng Ninh", 20.9101, 107.1839,
                            "Kỳ quan thiên nhiên thế giới với hàng nghìn đảo đá vôi lớn nhỏ trên mặt vịnh xanh.",
                            "img_ha_long", 290000));

// 7. Chợ Bến Thành (Đã đổi từ img_photo2 -> img_cho_ben_thanh)
                    samplePlaces.add(new DiaDiem((int) idAmThuc, "Chợ Bến Thành",
                            "Quận 1, Thành phố Hồ Chí Minh", 10.7725, 106.6980,
                            "Biểu tượng văn hóa và thiên đường ẩm thực đường phố đặc sắc của Sài Gòn.",
                            "img_cho_ben_thanh", 0));

// 8. Fansipan (Đã đổi từ img_ruong_bac_thang -> img_fansipan)
                    samplePlaces.add(new DiaDiem((int) idThienNhien, "Đỉnh Fansipan",
                            "Thị xã Sa Pa, Tỉnh Lào Cai", 22.3033, 103.7750,
                            "Nóc nhà Đông Dương ở độ cao 3.143m giữa biển mây Hoàng Liên Sơn.",
                            "img_fansipan", 800000));

                    ddDao.insertAll(samplePlaces);
                }
                seedState.edit().putBoolean("seeded",true).apply();
            });
        }
    };
}
