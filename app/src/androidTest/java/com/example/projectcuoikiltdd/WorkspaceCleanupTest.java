package com.example.projectcuoikiltdd;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.utils.UserSession;
import org.junit.*;
import org.junit.runner.RunWith;
@RunWith(AndroidJUnit4.class)
public class WorkspaceCleanupTest {
    @Test public void removeOnlyNewCrashedFixtures(){
        var args=InstrumentationRegistry.getArguments();Assume.assumeTrue(args.containsKey("protectedUsers")&&args.containsKey("protectedCategories"));
        var users=new java.util.HashSet<>(java.util.Arrays.asList(args.getString("protectedUsers").split(",")));
        var categories=new java.util.HashSet<>(java.util.Arrays.asList(args.getString("protectedCategories").split(",")));
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();var db=AppDatabase.getDatabase(context);
        var removed=new java.util.ArrayList<Integer>();
        try(var cursor=db.getOpenHelper().getReadableDatabase().query("SELECT idNguoiDung,email,hoTen FROM NguoiDung")){
            while(cursor.moveToNext()){
                int id=cursor.getInt(0);String email=cursor.getString(1),name=cursor.getString(2);
                if(!users.contains(String.valueOf(id))&&"Tài khoản kiểm thử".equals(name)&&email.matches("auth-[0-9a-f-]+@example\\.test"))removed.add(id);
            }
        }
        for(int id:removed){var account=db.nguoiDungDao().findNow(id);if(account!=null)db.nguoiDungDao().delete(account);if(UserSession.getInstance(context).getCurrentUserId(context)==id)UserSession.getInstance(context).logout();}
        var extra=new java.util.ArrayList<Integer>();
        try(var cursor=db.getOpenHelper().getReadableDatabase().query("SELECT idDanhMuc,tenDanhMuc FROM DanhMuc")){
            while(cursor.moveToNext())if(!categories.contains(String.valueOf(cursor.getInt(0)))&&cursor.getString(1).matches("Thiên nhiên kiểm thử [0-9a-f-]{36}"))extra.add(cursor.getInt(0));
        }
        for(int id:extra){var category=db.danhMucDao().getById(id);if(category!=null)db.danhMucDao().delete(category);}
    }
}
