package com.viethanh.backend.diadiem;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class DiaDiemRepository {
    private static final String SELECT_DIA_DIEM = """
            SELECT d.id, d.ten, d.dia_chi, d.tinh_id, t.ten AS ten_tinh,
                   d.loai_id, l.ten AS ten_loai, d.mo_ta,
                   d.vi_do, d.kinh_do, d.hinh_anh, d.gia_ve
            FROM dia_diem d
            JOIN tinh t ON t.id = d.tinh_id
            JOIN loai_dia_diem l ON l.id = d.loai_id
            """;

    private final JdbcClient jdbc;

    public DiaDiemRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<DiaDiem> tim(int tinhId, int loaiId, String tuKhoa) {
        List<DiaDiem> matches = jdbc.sql(SELECT_DIA_DIEM + """
                        WHERE (:tinhId = 0 OR d.tinh_id = :tinhId)
                          AND (:loaiId = 0 OR d.loai_id = :loaiId)
                        ORDER BY d.id
                        """)
                .param("tinhId", tinhId)
                .param("loaiId", loaiId)
                .query(DiaDiemRepository::docDiaDiem)
                .list();
        String keyword = searchText(tuKhoa);
        if (keyword.isEmpty()) return matches;
        return matches.stream().filter(place -> searchText(place.tenDiaDiem()).contains(keyword)
                || searchText(place.diaChi()).contains(keyword)).toList();
    }

    private static String searchText(String value) {
        return Normalizer.normalize(value.strip().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ', 'd');
    }

    public Optional<DiaDiem> timTheoId(int id) {
        return jdbc.sql(SELECT_DIA_DIEM + "WHERE d.id = :id")
                .param("id", id)
                .query(DiaDiemRepository::docDiaDiem)
                .optional();
    }

    public List<BoLoc.LuaChon> layTinh() {
        return jdbc.sql("SELECT id, ten FROM tinh ORDER BY id")
                .query(BoLoc.LuaChon.class)
                .list();
    }

    public List<BoLoc.LuaChon> layLoaiDiaDiem() {
        return jdbc.sql("SELECT id, ten FROM loai_dia_diem ORDER BY id")
                .query(BoLoc.LuaChon.class)
                .list();
    }

    private static DiaDiem docDiaDiem(ResultSet row, int rowNum) throws SQLException {
        return new DiaDiem(
                row.getInt("id"),
                row.getString("ten"),
                row.getString("dia_chi"),
                row.getInt("tinh_id"),
                row.getString("ten_tinh"),
                row.getInt("loai_id"),
                row.getString("ten_loai"),
                row.getString("mo_ta"),
                row.getObject("vi_do", Double.class),
                row.getObject("kinh_do", Double.class),
                row.getString("hinh_anh"),
                row.getBigDecimal("gia_ve"));
    }
}
