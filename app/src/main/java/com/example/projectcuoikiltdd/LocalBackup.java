package com.example.projectcuoikiltdd;
import android.content.Context;
import android.database.Cursor;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.*;
import com.example.projectcuoikiltdd.utils.PhotoStore;
import org.json.*;
import java.util.*;
import java.io.*;
public final class LocalBackup {
    private static JSONArray rows(AppDatabase db,String sql,Object...args)throws Exception{
        JSONArray list=new JSONArray();
        try(Cursor c=db.getOpenHelper().getReadableDatabase().query(new androidx.sqlite.db.SimpleSQLiteQuery(sql,args))){
            while(c.moveToNext()){JSONObject row=new JSONObject();for(int i=0;i<c.getColumnCount();i++){Object value=c.isNull(i)?JSONObject.NULL:c.getType(i)==Cursor.FIELD_TYPE_INTEGER?c.getLong(i):c.getType(i)==Cursor.FIELD_TYPE_FLOAT?c.getDouble(i):c.getString(i);row.put(c.getColumnName(i),value);}list.put(row);}
        }return list;
    }
    public static JSONObject export(Context context,AppDatabase db,int owner)throws Exception{
        JSONObject out=new JSONObject().put("version",1).put("categories",rows(db,"SELECT * FROM DanhMuc")).put("places",rows(db,"SELECT * FROM DiaDiem"))
            .put("trips",rows(db,"SELECT * FROM ChuyenDi WHERE idNguoiDung=?",owner)).put("favorites",rows(db,"SELECT * FROM YeuThich WHERE idNguoiDung=?",owner)).put("reviews",rows(db,"SELECT * FROM DanhGia WHERE idNguoiDung=?",owner));
        JSONObject images=new JSONObject();
        JSONArray reviews=out.getJSONArray("reviews");
        for(int i=0;i<reviews.length();i++)for(String path:PhotoStore.decode(reviews.getJSONObject(i).optString("hinhAnh"))){
            addImage(context, images, path);
        }
        NguoiDung user = db.nguoiDungDao().findNow(owner);
        if (user == null || owner <= 0) throw new IOException("Tài khoản trên thiết bị không còn tồn tại");
        String avatar = user.getAvatarUri();
        addImage(context, images, avatar);
        out.put("profile", new JSONObject().put("hoTen", user.getHoTen())
                .put("soDienThoai", user.getSoDienThoai() == null ? "" : user.getSoDienThoai())
                .put("avatarUri", avatar != null && images.has(avatar) ? avatar : JSONObject.NULL));
        out.put("images",images);out.put("visited",new JSONArray(context.getSharedPreferences("visited_"+owner,0).getStringSet("ids",Collections.emptySet())));return out;
    }

    private static void addImage(Context context, JSONObject images, String path) throws Exception {
        if (path == null || images.has(path)) return;
        android.net.Uri uri = android.net.Uri.parse(path);
        if (!"file".equals(uri.getScheme()) || uri.getPath() == null) return;
        File file = new File(uri.getPath());
        String photos = new File(context.getFilesDir(), "photos").getCanonicalPath() + File.separator;
        if (!file.getCanonicalPath().startsWith(photos) || !file.isFile()) return;
        if (file.length() > 2_000_000) throw new IOException("Mỗi ảnh trong bản sao tối đa 2 MB");
        try (FileInputStream in = new FileInputStream(file); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                if (bytes.size() + read > 2_000_000) throw new IOException("Mỗi ảnh trong bản sao tối đa 2 MB");
                bytes.write(buffer, 0, read);
            }
            images.put(path, android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP));
        }
    }
    public static void restore(Context context,AppDatabase db,int owner,JSONObject data)throws Exception{
        if(owner<=0||data.optInt("version")!=1)throw new IOException("Bản sao không đúng định dạng");
        for(String key:new String[]{"categories","places","trips","favorites","reviews"})if(data.getJSONArray(key).length()>5000)throw new IOException("Bản sao có quá nhiều mục");
        Map<String,String> importedImages=new HashMap<>();List<File> created=new ArrayList<>();
        try{
            JSONObject images=data.optJSONObject("images");File dir=new File(context.getFilesDir(),"photos");dir.mkdirs();
            if(images!=null){Iterator<String> keys=images.keys();while(keys.hasNext()){String key=keys.next();byte[] bytes=android.util.Base64.decode(images.getString(key),android.util.Base64.DEFAULT);if(bytes.length>2_000_000)throw new IOException("Ảnh quá lớn");
                android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();options.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
                if(options.outWidth<1||options.outHeight<1||options.outWidth>8000||options.outHeight>8000)throw new IOException("Ảnh sao lưu không hợp lệ");
                File file=new File(dir,UUID.randomUUID()+".jpg");try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);}created.add(file);importedImages.put(key,android.net.Uri.fromFile(file).toString());
            }}
            Set<String> visited=new HashSet<>();
            db.runInTransaction(()->{
                try{
                    Map<Integer,Integer> categories=new HashMap<>(),places=new HashMap<>();
                    var sql=db.getOpenHelper().getWritableDatabase();
                    JSONArray cats=data.getJSONArray("categories");
                    for(int i=0;i<cats.length();i++){JSONObject c=cats.getJSONObject(i);String name=required(c,"tenDanhMuc",200);
                        Integer id=db.danhMucDao().findIdByName(name);
                        if(id==null)id=(int)db.danhMucDao().insert(new DanhMuc(name));categories.put(c.getInt("idDanhMuc"),id);
                    }
                    JSONArray ps=data.getJSONArray("places");
                    for(int i=0;i<ps.length();i++){JSONObject p=ps.getJSONObject(i);String name=required(p,"tenDiaDiem",500),address=required(p,"diaChi",1000);
                        Integer id=db.diaDiemDao().findIdByNameAndAddress(name,address);
                        if(id==null){Integer category=categories.get(p.getInt("idDanhMuc"));double lat=p.getDouble("viDo"),lon=p.getDouble("kinhDo"),price=p.getDouble("giaVe");
                            if(category==null||!Double.isFinite(lat)||Math.abs(lat)>90||!Double.isFinite(lon)||Math.abs(lon)>180||!Double.isFinite(price)||(price<0&&price!=DiaDiem.UNKNOWN_TICKET_PRICE))throw new IOException("Địa điểm sao lưu không hợp lệ");
                            id=(int)db.diaDiemDao().insert(new DiaDiem(category,name,address,lat,lon,p.optString("moTa"),p.optString("hinhAnh"),price));
                        }places.put(p.getInt("idDiadiem"),id);
                    }
                    // Replace only the authenticated local owner's personal records, atomically.
                    sql.execSQL("DELETE FROM ChuyenDi WHERE idNguoiDung=?",new Object[]{owner});
                    sql.execSQL("DELETE FROM YeuThich WHERE idNguoiDung=?",new Object[]{owner});
                    sql.execSQL("DELETE FROM DanhGia WHERE idNguoiDung=?",new Object[]{owner});
                    JSONArray trips=data.getJSONArray("trips");
                    for(int i=0;i<trips.length();i++){JSONObject t=trips.getJSONObject(i);long start=t.getLong("ngayBatDau"),end=t.getLong("ngayKetThuc");double cost=t.getDouble("chiPhiDuKien");
                        if(end<start||!Double.isFinite(cost)||cost<0)throw new IOException("Lịch trình sao lưu không hợp lệ");
                        ChuyenDi trip=new ChuyenDi(owner,required(t,"tenChuyenDi",500),required(t,"diaChi",1000),start,end,cost,t.optString("ghiChu",""));
                        String token = UUID.randomUUID().toString();
                        if (!t.isNull("lichTrinhJson")) {
                            trip.setLichTrinhJson(restoreDraft(t.getString("lichTrinhJson"), places, token));
                        }
                        trip.setMaBanNhap(token);db.chuyenDiDao().insert(trip);
                    }
                    JSONArray favorites=data.getJSONArray("favorites");
                    for(int i=0;i<favorites.length();i++){Integer place=places.get(favorites.getJSONObject(i).getInt("idDiadiem"));if(place!=null)db.yeuThichDao().addOnce(owner,place);}
                    JSONArray reviews=data.getJSONArray("reviews");
                    for(int i=0;i<reviews.length();i++){JSONObject r=reviews.getJSONObject(i);Integer place=places.get(r.getInt("idDiadiem"));double stars=r.getDouble("soSao");if(place==null||stars<1||stars>5||!Double.isFinite(stars))throw new IOException("Đánh giá sao lưu không hợp lệ");
                        ArrayList<String> paths=new ArrayList<>();for(String old:PhotoStore.decode(r.optString("hinhAnh")))if(importedImages.containsKey(old))paths.add(importedImages.get(old));

                        DanhGia review=new DanhGia(owner,place,stars,required(r,"noiDung",10000),PhotoStore.encode(paths),r.getLong("ngayDanhGia"));
                        review.setScenery(optionalScore(r,"scenery"));review.setService(optionalScore(r,"service"));review.setCleanliness(optionalScore(r,"cleanliness"));review.setValue(optionalScore(r,"value"));
                        db.danhGiaDao().insert(review);
                    }
                    JSONArray oldVisited=data.optJSONArray("visited");if(oldVisited!=null)for(int i=0;i<oldVisited.length();i++){Integer place=places.get(oldVisited.optInt(i));if(place!=null)visited.add(String.valueOf(place));}
                    JSONObject profile = data.optJSONObject("profile");
                    if (profile != null) {
                        NguoiDung user = db.nguoiDungDao().findNow(owner);
                        if (user == null) throw new IOException("Tài khoản trên thiết bị không còn tồn tại");
                        if (user.getFirebaseUid() == null) {
                            user.setHoTen(required(profile, "hoTen", 200));
                            user.setSoDienThoai(profile.getString("soDienThoai"));
                        }
                        if (profile.isNull("avatarUri")) {
                            user.setAvatarUri(null);
                        } else {
                            String avatar = importedImages.get(profile.getString("avatarUri"));
                            if (avatar == null) throw new IOException("Thiếu ảnh đại diện trong bản sao");
                            user.setAvatarUri(avatar);
                        }
                        db.nguoiDungDao().update(user);
                    }
                }catch(Exception e){throw new IllegalArgumentException("Bản sao lỗi. Dữ liệu trên thiết bị vẫn được giữ nguyên.",e);}
            });
            context.getSharedPreferences("visited_"+owner,0).edit().putStringSet("ids",visited).apply();
        }catch(Exception e){for(File file:created)file.delete();throw e;}
    }

    private static String restoreDraft(String snapshot, Map<Integer, Integer> catalogue, String token)
            throws IOException, JSONException {
        JSONObject draft = new JSONObject(snapshot);
        JSONArray entries = draft.getJSONArray("places");
        Set<Integer> used = new HashSet<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            if (!entry.optBoolean("local")) used.add(entry.getInt("id"));
        }
        Map<Integer, Integer> remapped = new HashMap<>();
        int snapshotId = -1;
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.getJSONObject(i);
            int oldId = entry.getInt("id");
            int id = oldId;
            if (entry.optBoolean("local")) {
                Integer localId = catalogue.get(oldId);
                if (localId != null && used.add(localId)) {
                    id = localId;
                } else {
                    // The stop still has its own place snapshot. Keep it inside the trip.
                    while (!used.add(snapshotId)) snapshotId--;
                    id = snapshotId--;
                    entry.put("local", false);
                }
                entry.put("id", id);
            }
            if (remapped.put(oldId, id) != null) throw new IOException("Lịch trình có địa điểm trùng ID");
        }
        JSONArray days = draft.getJSONArray("days");
        for (int i = 0; i < days.length(); i++) {
            JSONArray stops = days.getJSONObject(i).getJSONArray("stops");
            for (int j = 0; j < stops.length(); j++) {
                JSONObject stop = stops.getJSONObject(j);
                Integer id = remapped.get(stop.getInt("placeId"));
                if (id == null) throw new IOException("Lịch trình thiếu điểm dừng");
                stop.put("placeId", id);
            }
        }
        draft.put("tripId", 0).put("token", token);
        String restored = draft.toString();
        TripDraft.fromJson(restored);
        return restored;
    }

    private static Double optionalScore(JSONObject row,String key)throws Exception{if(!row.has(key)||row.isNull(key))return null;double v=row.getDouble(key);if(!Double.isFinite(v)||v<1||v>5)throw new IOException("Điểm tiêu chí không hợp lệ");return v;}
    private static String required(JSONObject j,String key,int max)throws Exception{String value=j.getString(key).trim();if(value.isEmpty()||value.length()>max)throw new IOException("Trường dữ liệu không hợp lệ");return value;}
}
