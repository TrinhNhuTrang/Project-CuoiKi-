package com.example.projectcuoikiltdd.data.repository;
import android.app.Application;
import androidx.lifecycle.LiveData;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.DanhGia;
import com.example.projectcuoikiltdd.utils.*;
import java.util.List;
public class DanhGiaRepository {
    public interface Result{void completed(String error);}
    private final AppDatabase db;private final Application app;
    public DanhGiaRepository(Application app){this.app=app;db=AppDatabase.getDatabase(app);}
    public LiveData<List<DanhGia>> getByDiaDiem(int id){return db.danhGiaDao().getByDiaDiem(id);}
    public LiveData<Double> getDiemTrungBinh(int id){return db.danhGiaDao().getDiemTrungBinh(id);}
    public LiveData<Integer> getSoLuongDanhGia(int id){return db.danhGiaDao().getSoLuongDanhGia(id);}
    public void save(DanhGia review,boolean update,Result result){mutate(review,update?1:0,result);}
    public void delete(DanhGia review,Result result){mutate(review,2,result);}
    private void mutate(DanhGia review,int mode,Result result){
        int owner=UserSession.getInstance(app).getCurrentUserId(app);
        AppDatabase.databaseWriteExecutor.execute(()->{
            try{
                db.runInTransaction(()->{
                    if(owner<=0||review.getIdNguoiDung()!=owner)throw new IllegalArgumentException("Bạn chỉ có thể sửa đánh giá của mình.");
                    if(db.diaDiemDao().findNow(review.getIdDiadiem())==null)throw new IllegalArgumentException("Địa điểm không còn tồn tại.");
                    if(mode!=0){DanhGia saved=db.danhGiaDao().findNow(review.getIdDanhGia());if(saved==null||saved.getIdNguoiDung()!=owner)throw new IllegalArgumentException("Đánh giá không còn tồn tại.");}
                    if(mode==2)db.danhGiaDao().delete(review);
                    else{
                        if(!Double.isFinite(review.getSoSao())||review.getSoSao()<1||review.getSoSao()>5||review.getNoiDung()==null||review.getNoiDung().trim().isEmpty()||review.getNoiDung().length()>10000)throw new IllegalArgumentException("Kiểm tra số sao và nội dung (tối đa 10.000 ký tự).");
                        if(PhotoStore.decode(review.getHinhAnh()).size()>5)throw new IllegalArgumentException("Chỉ chọn tối đa 5 ảnh.");
                        if(mode==1)db.danhGiaDao().update(review);else review.setIdDanhGia((int)db.danhGiaDao().insert(review));
                    }
                });result.completed(null);
            }catch(IllegalArgumentException e){result.completed(e.getMessage());}
            catch(RuntimeException e){result.completed("Chưa lưu được đánh giá. Dữ liệu nhập vẫn được giữ lại, hãy thử lại.");}
        });
    }
}
