package com.example.projectcuoikiltdd;

import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.DanhMuc;
import com.example.projectcuoikiltdd.data.entity.DiaDiem;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class ServerCatalogue {
    private ServerCatalogue() {}

    public static int merge(AppDatabase db, JSONArray response) throws JSONException {
        List<DiaDiem> places = new ArrayList<>();
        List<String> categories = new ArrayList<>();
        for (int i = 0; i < response.length(); i++) {
            JSONObject item = response.getJSONObject(i);
            String name = item.getString("tenDiaDiem").trim();
            String address = item.getString("diaChi").trim();
            String category = item.getString("tenLoai").trim();
            double latitude = 0;
            double longitude = 0;
            if (!item.isNull("viDo") && !item.isNull("kinhDo")) {
                latitude = item.getDouble("viDo");
                longitude = item.getDouble("kinhDo");
            }
            double price = item.isNull("giaVe") ? DiaDiem.UNKNOWN_TICKET_PRICE : item.getDouble("giaVe");
            if (name.isEmpty() || address.isEmpty() || category.isEmpty() || !Double.isFinite(latitude)
                    || !Double.isFinite(longitude) || Math.abs(latitude) > 90 || Math.abs(longitude) > 180
                    || !Double.isFinite(price) || (price < 0 && !item.isNull("giaVe"))) {
                throw new JSONException("Danh mục máy chủ có địa điểm không hợp lệ");
            }
            String image = item.isNull("hinhAnh") ? "" : item.getString("hinhAnh");
            places.add(new DiaDiem(0, name, address, latitude, longitude, item.getString("moTa"), image, price));
            categories.add(category);
        }
        return db.runInTransaction(() -> {
            int added = 0;
            for (int i = 0; i < places.size(); i++) {
                DiaDiem place = places.get(i);
                if (db.diaDiemDao().findIdByNameAndAddress(place.getTenDiaDiem(), place.getDiaChi()) != null) continue;
                String category = categories.get(i);
                Integer id = db.danhMucDao().findIdByName(category);
                if (id == null) id = (int) db.danhMucDao().insert(new DanhMuc(category));
                place.setIdDanhMuc(id);
                db.diaDiemDao().insert(place);
                added++;
            }
            return added;
        });
    }
}
