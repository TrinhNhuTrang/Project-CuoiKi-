package com.example.projectcuoikiltdd.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import com.example.projectcuoikiltdd.data.entity.DiaDiem;
import java.util.List;

@Dao
public interface DiaDiemDao {
    @Query("SELECT * FROM DiaDiem ORDER BY idDiadiem LIMIT 201")
    List<DiaDiem> getAllNow();

    @Query("SELECT * FROM DiaDiem WHERE idDiadiem = :id LIMIT 1")
    DiaDiem findNow(int id);

    @Query("SELECT * FROM DiaDiem WHERE tenDiaDiem = :name COLLATE NOCASE ORDER BY idDiadiem LIMIT 2")
    List<DiaDiem> findExactName(String name);

    @Query("SELECT idDiadiem FROM DiaDiem WHERE tenDiaDiem = :name AND diaChi = :address ORDER BY idDiadiem LIMIT 1")
    Integer findIdByNameAndAddress(String name, String address);
    @Insert
    long insert(DiaDiem diaDiem);

    @Insert
    void insertAll(List<DiaDiem> list);

    @Update
    void update(DiaDiem diaDiem);

    @Delete
    void delete(DiaDiem diaDiem);

    @Query("SELECT * FROM DiaDiem ORDER BY idDiadiem DESC")
    LiveData<List<DiaDiem>> getAll();

    @Query("SELECT * FROM DiaDiem WHERE idDanhMuc = :idDanhMuc ORDER BY idDiadiem DESC")
    LiveData<List<DiaDiem>> getByDanhMuc(int idDanhMuc);

    @Query("SELECT * FROM DiaDiem WHERE tenDiaDiem LIKE '%' || :keyword || '%' OR diaChi LIKE '%' || :keyword || '%' ORDER BY tenDiaDiem ASC")
    LiveData<List<DiaDiem>> search(String keyword);

    @Query("SELECT * FROM DiaDiem WHERE idDiadiem = :id LIMIT 1")
    LiveData<DiaDiem> getById(int id);

    @Query("SELECT COUNT(*) FROM DiaDiem")
    int getCount();
}
