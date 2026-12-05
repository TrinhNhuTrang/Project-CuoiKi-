package com.example.projectcuoikiltdd.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import androidx.room.Transaction;

import com.example.projectcuoikiltdd.data.entity.ChuyenDi;

import java.util.List;

@Dao
public interface ChuyenDiDao {
    @Query("SELECT * FROM ChuyenDi WHERE idNguoiDung=:owner ORDER BY ngayBatDau")
    java.util.List<ChuyenDi> getOwnerNow(int owner);
    @Query("SELECT * FROM ChuyenDi WHERE maBanNhap = :token LIMIT 1")
    ChuyenDi findByDraft(String token);

    @Query("SELECT * FROM ChuyenDi WHERE idChuyenDi = :id LIMIT 1")
    ChuyenDi findNow(int id);

    @Query("INSERT OR IGNORE INTO NguoiDung (idNguoiDung, hoTen, email, matKhau, soDienThoai) VALUES (0, 'Trên thiết bị này', 'local-device@viethanh.invalid', NULL, '')")
    void ensureLocalOwner();

    @Query("INSERT OR IGNORE INTO NguoiDung (idNguoiDung, hoTen, email, matKhau, soDienThoai) VALUES (1, 'Người dùng Việt Hành', 'user@viethanh.com', NULL, '')")
    void ensureDefaultOwner();

    @Transaction
    default long saveLocal(ChuyenDi trip) {
        if (trip.getIdChuyenDi() > 0) {
            ChuyenDi existing = findNow(trip.getIdChuyenDi());
            if (existing == null || existing.getIdNguoiDung() != trip.getIdNguoiDung())
                throw new IllegalArgumentException("Không thể cập nhật chuyến đi này.");
            update(trip);
            return trip.getIdChuyenDi();
        }
        ChuyenDi previous = findByDraft(trip.getMaBanNhap());
        if (previous != null) {
            if (previous.getIdNguoiDung() != trip.getIdNguoiDung()) throw new IllegalArgumentException("Lịch trình thuộc người dùng khác.");
            return previous.getIdChuyenDi();
        }
        if (trip.getIdNguoiDung() == 0) ensureLocalOwner();
        else if (trip.getIdNguoiDung() == 1) ensureDefaultOwner();
        return insert(trip);
    }
    @Insert
    long insert(ChuyenDi chuyenDi);

    @Update
    void update(ChuyenDi chuyenDi);

    @Delete
    void delete(ChuyenDi chuyenDi);

    @Query("SELECT * FROM ChuyenDi WHERE idNguoiDung = :idNguoiDung ORDER BY ngayBatDau DESC")
    LiveData<List<ChuyenDi>> getByNguoiDung(int idNguoiDung);

    @Query("SELECT * FROM ChuyenDi WHERE idChuyenDi = :id LIMIT 1")
    LiveData<ChuyenDi> getById(int id);
}
