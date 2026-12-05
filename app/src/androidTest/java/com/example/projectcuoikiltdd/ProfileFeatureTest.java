package com.example.projectcuoikiltdd;
import static org.junit.Assert.*;
import android.app.Activity;
import android.content.*;
import android.view.*;
import android.widget.*;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.projectcuoikiltdd.activity.DetailActivity;
import com.example.projectcuoikiltdd.activity.FeatureActivity;
import com.example.projectcuoikiltdd.activity.ReviewActivity;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.NguoiDung;
import com.example.projectcuoikiltdd.utils.*;
import org.junit.*;
import org.junit.runner.RunWith;
import java.util.UUID;
@RunWith(AndroidJUnit4.class)
public class ProfileFeatureTest {
    Context c;AppDatabase db;NguoiDung user,original;boolean remembered;ActivityScenario<FeatureActivity> screen;
    @Before public void setup(){
        c=InstrumentationRegistry.getInstrumentation().getTargetContext();db=AppDatabase.getDatabase(c);var session=UserSession.getInstance(c);
        original=db.nguoiDungDao().findNow(session.getCurrentUserId(c));remembered=c.getSharedPreferences("user_session",0).contains("user_id");
        user=new NguoiDung("Hồ sơ kiểm tra","profile-"+UUID.randomUUID()+"@example.test","Original123","");
        user.setIdNguoiDung((int)db.nguoiDungDao().insert(user));session.saveUser(c,user,false);
    }
    @After public void cleanup(){
        if(screen!=null)screen.close();db.nguoiDungDao().delete(user);if(original!=null)UserSession.getInstance(c).saveUser(c,original,remembered);else UserSession.getInstance(c).logout();
    }
    private View find(View root,String text,boolean hint){
        if(root instanceof TextView){CharSequence v=hint?((TextView)root).getHint():((TextView)root).getText();if(v!=null&&text.equals(UiText.original(c,v.toString())))return root;}
        if(root instanceof ViewGroup){var g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){var result=find(g.getChildAt(i),text,hint);if(result!=null)return result;}}return null;
    }
    private EditText field(Activity a,String hint){var result=find(a.findViewById(android.R.id.content),hint,true);assertNotNull(hint,result);return (EditText)result;}
    private void tap(Activity a,String label){var v=find(a.findViewById(android.R.id.content),label,false);assertNotNull(label,v);v.performClick();}
    private void await(Runnable assertion)throws Exception{long end=android.os.SystemClock.elapsedRealtime()+15000;while(true){try{assertion.run();return;}catch(AssertionError failure){if(android.os.SystemClock.elapsedRealtime()>end)throw failure;Thread.sleep(60);}}}
    private void open(String page)throws Exception{screen=ActivityScenario.launch(FeatureActivity.open(c,page));if(page.equals("account"))await(()->screen.onActivity(a->assertNotNull(find(a.findViewById(android.R.id.content),"Họ tên",true))));}
    @Test public void profileChangesCommitToRoomAndRefreshSession()throws Exception{
        open("account");screen.onActivity(a->{field(a,"Họ tên").setText("Tên đã thay đổi");field(a,"Số điện thoại").setText("0912345678");tap(a,"Lưu hồ sơ");});
        await(()->assertEquals("Tên đã thay đổi",db.nguoiDungDao().findNow(user.getIdNguoiDung()).getHoTen()));
        await(()->assertEquals("Tên đã thay đổi",UserSession.getInstance(c).getUserName()));
        assertEquals("0912345678",db.nguoiDungDao().findNow(user.getIdNguoiDung()).getSoDienThoai());
    }
    @Test public void changePasswordRequiresCurrentPasswordAndStoresHash()throws Exception{
        open("account");screen.onActivity(a->{tap(a,"Đổi mật khẩu");field(a,"Mật khẩu hiện tại").setText("Original123");field(a,"Mật khẩu mới").setText("NewPassword456");field(a,"Nhập lại mật khẩu mới").setText("NewPassword456");tap(a,"Đổi mật khẩu");});
        await(()->assertNotNull(db.nguoiDungDao().login(user.getEmail(),"NewPassword456")));
        assertNull(db.nguoiDungDao().login(user.getEmail(),"Original123"));
        assertTrue(db.nguoiDungDao().findNow(user.getIdNguoiDung()).getMatKhau().startsWith("pbkdf2$"));
    }
    @Test public void recoveryCodeResetsPasswordAndCannotBeReused()throws Exception{
        String code=UUID.randomUUID().toString();user.setRecoveryHash(Passwords.hash(code));db.nguoiDungDao().update(user);open("recover");
        screen.onActivity(a->{field(a,"Email").setText(user.getEmail());field(a,"Mã khôi phục").setText(code);field(a,"Mật khẩu mới").setText("Recovered456");field(a,"Nhập lại mật khẩu mới").setText("Recovered456");tap(a,"Đặt lại bằng mã khôi phục");});
        await(()->assertNotNull(db.nguoiDungDao().login(user.getEmail(),"Recovered456")));
        assertNull(db.nguoiDungDao().findNow(user.getIdNguoiDung()).getRecoveryHash());
        assertNull(db.nguoiDungDao().login(user.getEmail(),"Original123"));
    }

    @Test public void editingReviewPreservesPhotoAndCriterionScores()throws Exception{
        var category=new com.example.projectcuoikiltdd.data.entity.DanhMuc("Ảnh kiểm thử "+UUID.randomUUID());category.setIdDanhMuc((int)db.danhMucDao().insert(category));
        var place=new com.example.projectcuoikiltdd.data.entity.DiaDiem(category.getIdDanhMuc(),"Nơi kiểm tra ảnh","Ninh Bình",20.2,105.9,"Mô tả","img_trang_an",0);place.setIdDiadiem((int)db.diaDiemDao().insert(place));
        var file=new java.io.File(c.getFilesDir(),"photos/review-"+UUID.randomUUID()+".jpg");file.getParentFile().mkdirs();var bitmap=android.graphics.Bitmap.createBitmap(30,30,android.graphics.Bitmap.Config.ARGB_8888);bitmap.eraseColor(0xff22aa55);try(var out=new java.io.FileOutputStream(file)){bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,out);}bitmap.recycle();
        var review=new com.example.projectcuoikiltdd.data.entity.DanhGia(user.getIdNguoiDung(),place.getIdDiadiem(),5,"Trải nghiệm có ảnh",PhotoStore.encode(java.util.List.of(android.net.Uri.fromFile(file).toString())),System.currentTimeMillis());review.setScenery(4.0);review.setService(5.0);review.setIdDanhGia((int)db.danhGiaDao().insert(review));
        try(ActivityScenario<ReviewActivity> page=ActivityScenario.launch(new Intent(c,ReviewActivity.class).putExtra(DetailActivity.EXTRA_PLACE_ID,place.getIdDiadiem()).putExtra("editReview",review.getIdDanhGia()))){
            await(()->page.onActivity(a->assertEquals("Trải nghiệm có ảnh",((EditText)a.findViewById(R.id.edtReview)).getText().toString())));
            page.onActivity(a->{assertEquals(1,((ViewGroup)a.findViewById(R.id.reviewSelectedPhotos)).getChildCount());((EditText)a.findViewById(R.id.edtReview)).setText("Nhận xét đã cập nhật");a.findViewById(R.id.btnSubmit).performClick();});
            await(()->assertEquals("Nhận xét đã cập nhật",db.danhGiaDao().findNow(review.getIdDanhGia()).getNoiDung()));
            assertEquals(1,PhotoStore.decode(db.danhGiaDao().findNow(review.getIdDanhGia()).getHinhAnh()).size());assertEquals(4.0,db.danhGiaDao().findNow(review.getIdDanhGia()).getScenery(),0);
            android.graphics.Bitmap proof=InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
            if(proof!=null){try(var out=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"review-proof.png"))){proof.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}proof.recycle();}
        }finally{db.diaDiemDao().delete(place);db.danhMucDao().delete(category);file.delete();}
    }
    @Test public void englishAndCurrencyPreferencesAffectActualViews()throws Exception{
        var preferences=c.getSharedPreferences("preferences",0);String language=preferences.getString("language","vi"),currency=preferences.getString("currency","VND"),rate=preferences.getString("usdRate","25000");
        try{
            preferences.edit().putString("language","en").putString("currency","USD").putString("usdRate","25000").commit();
            open("settings");screen.onActivity(a->assertEquals("Manage places and categories",((TextView)find(a.findViewById(android.R.id.content),"Quản lý địa điểm và danh mục",false)).getText().toString()));
            assertEquals("≈ US$ 10.00",Money.format(c,250000));
        }finally{preferences.edit().putString("language",language).putString("currency",currency).putString("usdRate",rate).commit();}
    }
}
