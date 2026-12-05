package com.example.projectcuoikiltdd.activity;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.example.projectcuoikiltdd.data.database.AppDatabase;
import com.example.projectcuoikiltdd.data.entity.*;
import java.util.*;
final class LocalManagement {
    private final FeatureActivity a;private final AppDatabase db;private List<DanhMuc> categories=new ArrayList<>();
    LocalManagement(FeatureActivity a,AppDatabase db,LinearLayout ignored){this.a=a;this.db=db;}
    void show(){
        a.page("Quản lý dữ liệu trên thiết bị");
        a.label("Sửa dữ liệu dùng chung trên thiết bị. Việc xóa địa điểm cũng xóa các đánh giá và yêu thích liên quan.");
        a.action("Thêm danh mục",()->category(null));a.action("Thêm địa điểm",()->place(null));
        LinearLayout categoryList=new LinearLayout(a),placeList=new LinearLayout(a);categoryList.setOrientation(LinearLayout.VERTICAL);placeList.setOrientation(LinearLayout.VERTICAL);a.container().addView(categoryList);a.container().addView(placeList);
        db.danhMucDao().getAll().observe(a,rows->{categories=rows==null?new ArrayList<>():rows;categoryList.removeAllViews();for(DanhMuc c:categories){Button b=new Button(a);b.setText("Danh mục: "+c.getTenDanhMuc());categoryList.addView(b);b.setOnClickListener(v->new AlertDialog.Builder(a).setItems(new String[]{"Sửa","Xóa"},(d,w)->{if(w==0)category(c);else confirm(()->db.danhMucDao().delete(c));}).show());}});
        db.diaDiemDao().getAll().observe(a,rows->{placeList.removeAllViews();if(rows!=null)for(DiaDiem p:rows){Button b=new Button(a);b.setText(p.getTenDiaDiem());placeList.addView(b);b.setOnClickListener(v->new AlertDialog.Builder(a).setItems(new String[]{"Xem","Sửa","Xóa"},(d,w)->{if(w==0)a.startActivity(new android.content.Intent(a,DetailActivity.class).putExtra(DetailActivity.EXTRA_PLACE_ID,p.getIdDiadiem()));else if(w==1)place(p);else confirm(()->db.diaDiemDao().delete(p));}).show());}});
    }
    private void confirm(Runnable action){new AlertDialog.Builder(a).setTitle("Xóa dữ liệu").setMessage("Dữ liệu liên quan sẽ bị xóa. Bạn có chắc chắn?").setPositiveButton("Xóa",(d,w)->save(action,()->{})).setNegativeButton("Hủy",null).show();}
    private void save(Runnable job,Runnable done){AppDatabase.databaseWriteExecutor.execute(()->{try{job.run();a.runOnUiThread(()->{Toast.makeText(a,"Đã lưu",Toast.LENGTH_SHORT).show();done.run();});}catch(Exception e){a.runOnUiThread(()->Toast.makeText(a,"Không lưu được dữ liệu. Kiểm tra danh mục và thử lại.",Toast.LENGTH_LONG).show());}});}
    private void category(DanhMuc item){
        EditText name=new EditText(a);name.setHint("Tên danh mục");if(item!=null)name.setText(item.getTenDanhMuc());
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle(item==null?"Thêm danh mục":"Sửa danh mục").setView(name).setPositiveButton("Lưu",null).setNegativeButton("Hủy",null).create();
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{String value=name.getText().toString().trim();if(value.isEmpty()){name.setError("Nhập tên");return;}save(()->{if(item==null)db.danhMucDao().insert(new DanhMuc(value));else{item.setTenDanhMuc(value);db.danhMucDao().update(item);}},dialog::dismiss);}));dialog.show();
    }
    private EditText input(LinearLayout box,String hint,String value){EditText e=new EditText(a);e.setHint(hint);e.setText(value);box.addView(e);return e;}
    private void place(DiaDiem item){
        if(categories.isEmpty()){Toast.makeText(a,"Hãy thêm danh mục trước",Toast.LENGTH_LONG).show();return;}
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);ScrollView scroll=new ScrollView(a);scroll.addView(box);
        EditText name=input(box,"Tên địa điểm",item==null?"":item.getTenDiaDiem()),address=input(box,"Địa chỉ",item==null?"":item.getDiaChi()),lat=input(box,"Vĩ độ",item==null||!item.hasCoordinates()?"":String.valueOf(item.getViDo())),lon=input(box,"Kinh độ",item==null||!item.hasCoordinates()?"":String.valueOf(item.getKinhDo())),price=input(box,"Giá vé (VND)",item==null?"0":item.getGiaVe()<0?"":String.valueOf(item.getGiaVe())),description=input(box,"Mô tả",item==null?"":item.getMoTa());
        Spinner category=new Spinner(a);List<DanhMuc> choices=new ArrayList<>(categories);String[] labels=choices.stream().map(DanhMuc::getTenDanhMuc).toArray(String[]::new);category.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_spinner_dropdown_item,labels));box.addView(category);if(item!=null)for(int i=0;i<choices.size();i++)if(choices.get(i).getIdDanhMuc()==item.getIdDanhMuc())category.setSelection(i);
        EditText image=input(box,"Tên ảnh tài nguyên (để trống dùng ảnh mặc định)",item==null?"":item.getHinhAnh());
        AlertDialog dialog=new AlertDialog.Builder(a).setTitle(item==null?"Thêm địa điểm":"Sửa địa điểm").setView(scroll).setPositiveButton("Lưu",null).setNegativeButton("Hủy",null).create();
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{try{
            String n=name.getText().toString().trim(),addr=address.getText().toString().trim();
            String latitude=lat.getText().toString().trim(),longitude=lon.getText().toString().trim(),fare=price.getText().toString().trim();
            if(latitude.isEmpty()!=longitude.isEmpty())throw new IllegalArgumentException();
            double x=latitude.isEmpty()?0:Double.parseDouble(latitude),y=longitude.isEmpty()?0:Double.parseDouble(longitude);
            double p=fare.isEmpty()?DiaDiem.UNKNOWN_TICKET_PRICE:Double.parseDouble(fare);
            if(n.isEmpty()||addr.isEmpty()||!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(p)||Math.abs(x)>90||Math.abs(y)>180||(!fare.isEmpty()&&p<0))throw new IllegalArgumentException();
            DiaDiem value=new DiaDiem(choices.get(category.getSelectedItemPosition()).getIdDanhMuc(),n,addr,x,y,description.getText().toString().trim(),image.getText().toString().trim(),p);
            if(item!=null)value.setIdDiadiem(item.getIdDiadiem());
            save(()->{if(item==null)db.diaDiemDao().insert(value);else db.diaDiemDao().update(value);},dialog::dismiss);
        }catch(Exception invalid){Toast.makeText(a,"Nhập đủ tên, địa chỉ; kiểm tra tọa độ và giá vé.",Toast.LENGTH_LONG).show();}}));dialog.show();
    }
}
