package com.example.projectcuoikiltdd;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
/** Read-only app-private provider. Accounts and credentials are never exposed. */
public class TravelProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){return "vnd.android.cursor.dir/vnd.viethanh."+table(uri);}
    private String table(Uri uri){
        if(!"com.example.projectcuoikiltdd.travel".equals(uri.getAuthority())||uri.getPathSegments().size()!=1)throw new IllegalArgumentException("URI không hợp lệ");
        switch(uri.getLastPathSegment()){case "places":return "DiaDiem";case "trips":return "ChuyenDi";case "reviews":return "DanhGia";case "favorites":return "YeuThich";default:throw new IllegalArgumentException("URI không hợp lệ");}
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        String table=table(uri);int owner=com.example.projectcuoikiltdd.utils.UserSession.getInstance(getContext()).getCurrentUserId(getContext());
        String sql="SELECT * FROM "+table+(table.equals("DiaDiem")?"":" WHERE idNguoiDung=?");
        Cursor cursor=AppDatabase.getDatabase(getContext()).getOpenHelper().getReadableDatabase().query(new androidx.sqlite.db.SimpleSQLiteQuery(sql,table.equals("DiaDiem")?new Object[]{}:new Object[]{owner}));
        cursor.setNotificationUri(getContext().getContentResolver(),uri);return cursor;
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException("Read only");}
    @Override public int update(Uri uri,ContentValues values,String where,String[] args){throw new UnsupportedOperationException("Read only");}
    @Override public int delete(Uri uri,String where,String[] args){throw new UnsupportedOperationException("Read only");}
}
