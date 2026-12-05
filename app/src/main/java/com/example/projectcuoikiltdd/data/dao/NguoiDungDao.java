package com.example.projectcuoikiltdd.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.example.projectcuoikiltdd.data.entity.NguoiDung;

import java.util.List;

@Dao
public interface NguoiDungDao {
    @Insert
    long insert(NguoiDung nguoiDung);

    @Update
    void update(NguoiDung nguoiDung);

    @Delete
    void delete(NguoiDung nguoiDung);


    default NguoiDung login(String email, String matKhau) {
        NguoiDung user = getByEmail(email);
        return user != null && user.getIdNguoiDung() > 0 && user.getFirebaseUid() == null
                && com.example.projectcuoikiltdd.utils.Passwords.verify(matKhau, user.getMatKhau()) ? user : null;
    }
    @Query("SELECT * FROM NguoiDung WHERE idNguoiDung = :id LIMIT 1")
    NguoiDung findNow(int id);


    @Query("SELECT * FROM NguoiDung WHERE email = :email COLLATE NOCASE LIMIT 1")
    NguoiDung getByEmail(String email);
    @Query("SELECT * FROM NguoiDung WHERE firebaseUid = :uid LIMIT 1")
    NguoiDung getByFirebaseUid(String uid);

    @Query("UPDATE NguoiDung SET hoTen = :name, soDienThoai = :phone WHERE idNguoiDung = :owner")
    int updateProfile(int owner, String name, String phone);

    @Query("SELECT * FROM NguoiDung WHERE idNguoiDung = :id LIMIT 1")
    LiveData<NguoiDung> getById(int id);

    @Query("SELECT * FROM NguoiDung ORDER BY idNguoiDung DESC")
    LiveData<List<NguoiDung>> getAll();
}
