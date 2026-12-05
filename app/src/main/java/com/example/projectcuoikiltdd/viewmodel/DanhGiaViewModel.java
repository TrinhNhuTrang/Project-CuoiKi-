package com.example.projectcuoikiltdd.viewmodel;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import com.example.projectcuoikiltdd.data.entity.DanhGia;
import com.example.projectcuoikiltdd.data.repository.DanhGiaRepository;
import java.util.List;

public class DanhGiaViewModel extends AndroidViewModel {

    private final DanhGiaRepository repository;
    public static class Outcome {
        public final String error;public final boolean deletion;private boolean consumed;
        Outcome(String error,boolean deletion){this.error=error;this.deletion=deletion;}
        public boolean take(){if(consumed)return false;consumed=true;return true;}
    }
    private final androidx.lifecycle.MutableLiveData<Outcome> outcome=new androidx.lifecycle.MutableLiveData<>();
    private final androidx.lifecycle.MutableLiveData<Boolean> busy=new androidx.lifecycle.MutableLiveData<>(false);
    public LiveData<Outcome> outcome(){return outcome;}
    public LiveData<Boolean> busy(){return busy;}
    private void result(String error,boolean deletion){busy.postValue(false);outcome.postValue(new Outcome(error,deletion));}


    public DanhGiaViewModel(@NonNull Application application) {
        super(application);
        repository = new DanhGiaRepository(application);
    }

    public LiveData<List<DanhGia>> getByDiaDiem(int idDiaDiem) {
        return repository.getByDiaDiem(idDiaDiem);
    }

    public LiveData<Double> getDiemTrungBinh(int idDiaDiem) {
        return repository.getDiemTrungBinh(idDiaDiem);
    }

    public LiveData<Integer> getSoLuongDanhGia(int idDiaDiem) {
        return repository.getSoLuongDanhGia(idDiaDiem);
    }

    public void insert(DanhGia danhGia) {
        busy.setValue(true);repository.save(danhGia,false,error->result(error,false));
    }

    public void update(DanhGia danhGia) {
        busy.setValue(true);repository.save(danhGia,true,error->result(error,false));
    }

    public void delete(DanhGia danhGia) {
        busy.setValue(true);repository.delete(danhGia,error->result(error,true));
    }
}
