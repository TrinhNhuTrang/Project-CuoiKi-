package com.example.projectcuoikiltdd.activity;

import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import com.example.projectcuoikiltdd.adapter.DanhGiaAdapter;
import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.entity.DanhGia;
import com.example.projectcuoikiltdd.viewmodel.DanhGiaViewModel;
import com.example.projectcuoikiltdd.viewmodel.DiaDiemViewModel;
import java.util.List;
import java.util.Locale;

public class ReviewActivity extends LocalizedActivity {

    private final java.util.ArrayList<String> photos=new java.util.ArrayList<>();
    private java.util.List<DanhGia> allReviews=java.util.Collections.emptyList();
    private boolean photoOnly;private int starsFilter=0;
    private final android.widget.RatingBar[] criteria=new android.widget.RatingBar[4];
    private final androidx.activity.result.ActivityResultLauncher<androidx.activity.result.PickVisualMediaRequest> picker=
        registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(5),uris->{
            if(uris.isEmpty())return;
            this.btnSubmit.setEnabled(false);
            int remaining=5-photos.size();
            com.example.projectcuoikiltdd.data.database.AppDatabase.databaseWriteExecutor.execute(()->{
                java.util.ArrayList<String> imported=new java.util.ArrayList<>();String error=null;
                try{for(android.net.Uri uri:uris){if(imported.size()>=remaining)break;imported.add(com.example.projectcuoikiltdd.utils.PhotoStore.importPhoto(this,uri));}}
                catch(Exception e){error=e.getMessage();}
                String failure=error;runOnUiThread(()->{if(isDestroyed())return;photos.addAll(imported);renderPhotos();this.btnSubmit.setEnabled(true);if(failure!=null)Toast.makeText(this,failure,Toast.LENGTH_LONG).show();});
            });
        });
    private int currentUserId;

    private TextView[] stars;
    private int rating = 0;
    private int placeId = -1;
    private DanhGia editingReview = null;

    private EditText edtReview;
    private TextView btnSubmit;
    private DanhGiaViewModel danhGiaViewModel;
    private DanhGiaAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_review);

        if(savedInstanceState!=null){rating=savedInstanceState.getInt("rating",0);placeId=savedInstanceState.getInt("placeId",-1);}
        currentUserId = com.example.projectcuoikiltdd.utils.UserSession.getInstance(this).getCurrentUserId(this);

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        placeId = getIntent().getIntExtra(DetailActivity.EXTRA_PLACE_ID, 1);

        edtReview = findViewById(R.id.edtReview);
        btnSubmit = findViewById(R.id.btnSubmit);

        stars = new TextView[]{
                findViewById(R.id.star1), findViewById(R.id.star2),
                findViewById(R.id.star3), findViewById(R.id.star4),
                findViewById(R.id.star5)
        };

        for (int i = 0; i < stars.length; i++) {
            final int value = i + 1;
            stars[i].setOnClickListener(v -> {
                rating = value;
                updateStars();
            });
        }

        updateStars();
        danhGiaViewModel = new ViewModelProvider(this).get(DanhGiaViewModel.class);

        danhGiaViewModel.busy().observe(this,busy->btnSubmit.setEnabled(!Boolean.TRUE.equals(busy)));
        danhGiaViewModel.outcome().observe(this,result->{
            if(result==null||!result.take())return;
            if(result.error!=null){new AlertDialog.Builder(this).setTitle("Chưa hoàn tất").setMessage(result.error).setPositiveButton("Đóng",null).show();return;}
            resetForm();Toast.makeText(this,result.deletion?"Đã xóa đánh giá":"Đã lưu đánh giá",Toast.LENGTH_SHORT).show();
        });
        DiaDiemViewModel diaDiemViewModel = new ViewModelProvider(this).get(DiaDiemViewModel.class);

        // Hiển thị thông tin địa điểm đang đánh giá
        diaDiemViewModel.getById(placeId).observe(this, diaDiem -> {
            if (diaDiem != null) {
                ((TextView) findViewById(R.id.reviewPlaceBadge)).setText("🌿 ĐÁNH GIÁ ĐIỂM ĐẾN");
                ((TextView) findViewById(R.id.reviewPlaceName)).setText(diaDiem.getTenDiaDiem());
                ((TextView) findViewById(R.id.reviewPlaceAddress)).setText("📍 " + diaDiem.getDiaChi());
            }
        });

        // Danh sách đánh giá cộng đồng + Sửa / Xóa đánh giá của mình
        RecyclerView rvReviews = findViewById(R.id.communityReviews);
        adapter = new DanhGiaAdapter(currentUserId, new DanhGiaAdapter.OnReviewActionListener() {
            @Override
            public void onEdit(DanhGia danhGia) {
                editingReview = danhGia;
                photos.clear();photos.addAll(com.example.projectcuoikiltdd.utils.PhotoStore.decode(danhGia.getHinhAnh()));renderPhotos();setCriteria(danhGia);
                rating = (int) Math.round(danhGia.getSoSao());
                updateStars();
                edtReview.setText(danhGia.getNoiDung());
                edtReview.requestFocus();
                btnSubmit.setText("💾 Cập nhật đánh giá");
            }

            @Override
            public void onDelete(DanhGia danhGia) {
                new AlertDialog.Builder(ReviewActivity.this)
                        .setTitle("Xóa đánh giá")
                        .setMessage("Bạn có chắc chắn muốn xóa đánh giá này không?")
                        .setPositiveButton("Xóa", (dialog, which) -> {
                            danhGiaViewModel.delete(danhGia);

                        })
                        .setNegativeButton("Hủy", null)
                        .show();
            }
        });
        rvReviews.setAdapter(adapter);

        // Lắng nghe thay đổi danh sách đánh giá để tính điểm trung bình & phân bổ sao
        danhGiaViewModel.getByDiaDiem(placeId).observe(this, list -> {
            allReviews=list==null?java.util.Collections.emptyList():list;

            filterReviews();
            int requested=getIntent().getIntExtra("editReview",0);
            if(requested>0&&editingReview==null){for(DanhGia review:allReviews)if(review.getIdDanhGia()==requested&&review.getIdNguoiDung()==currentUserId){editingReview=review;rating=(int)Math.round(review.getSoSao());edtReview.setText(review.getNoiDung());photos.clear();photos.addAll(com.example.projectcuoikiltdd.utils.PhotoStore.decode(review.getHinhAnh()));renderPhotos();updateStars();btnSubmit.setText("Cập nhật đánh giá");getIntent().removeExtra("editReview");break;}}
            updateStatistics(list);
            if(editingReview!=null)setCriteria(editingReview);
        });


        if(savedInstanceState!=null){java.util.ArrayList<String> restored=savedInstanceState.getStringArrayList("photos");if(restored!=null)photos.addAll(restored);}
        findText((android.view.ViewGroup)findViewById(android.R.id.content),"Thêm ảnh",()->picker.launch(
            new androidx.activity.result.PickVisualMediaRequest.Builder().setMediaType(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build()));
        android.widget.CheckBox filter=new android.widget.CheckBox(this);filter.setText("Chỉ xem đánh giá có ảnh");
        ((android.view.ViewGroup)rvReviews.getParent()).addView(filter,((android.view.ViewGroup)rvReviews.getParent()).indexOfChild(rvReviews));
        filter.setOnCheckedChangeListener((b,on)->{photoOnly=on;filterReviews();});renderPhotos();

        android.widget.Spinner starFilter=new android.widget.Spinner(this);starFilter.setAdapter(new android.widget.ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Tất cả số sao","1 sao","2 sao","3 sao","4 sao","5 sao"}));
        ((android.view.ViewGroup)rvReviews.getParent()).addView(starFilter,((android.view.ViewGroup)rvReviews.getParent()).indexOfChild(rvReviews));

        findViewById(R.id.reviewFilterAll).setOnClickListener(v->{filter.setChecked(false);starFilter.setSelection(0);starsFilter=0;filterReviews();});
        findViewById(R.id.reviewFilterPhotos).setOnClickListener(v->filter.setChecked(!filter.isChecked()));
        findViewById(R.id.reviewFilterFive).setOnClickListener(v->starFilter.setSelection(starsFilter==5?0:5));
        findViewById(R.id.reviewShare).setOnClickListener(v->startActivity(android.content.Intent.createChooser(new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT,((TextView)findViewById(R.id.reviewPlaceName)).getText()+"\n"+((TextView)findViewById(R.id.reviewAverage)).getText()+"/5\n"+((TextView)findViewById(R.id.reviewTotal)).getText()),"Chia sẻ đánh giá")));
        starFilter.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> p,android.view.View v,int position,long id){starsFilter=position;filterReviews();}public void onNothingSelected(android.widget.AdapterView<?> p){}});
        android.widget.LinearLayout criterionBox=new android.widget.LinearLayout(this);criterionBox.setOrientation(android.widget.LinearLayout.VERTICAL);
        String[] labels={"Cảnh quan (không bắt buộc)","Dịch vụ (không bắt buộc)","Vệ sinh (không bắt buộc)","Giá trị (không bắt buộc)"};
        for(int i=0;i<4;i++){TextView label=new TextView(this);label.setText(labels[i]);criterionBox.addView(label);criteria[i]=new android.widget.RatingBar(this,null,android.R.attr.ratingBarStyleSmall);criteria[i].setIsIndicator(false);criteria[i].setNumStars(5);criteria[i].setStepSize(1);criterionBox.addView(criteria[i],new android.widget.LinearLayout.LayoutParams(-2,-2));}
        android.view.ViewGroup form=(android.view.ViewGroup)btnSubmit.getParent();form.addView(criterionBox,form.indexOfChild(btnSubmit));
        // Nút Gửi / Cập nhật đánh giá
        btnSubmit.setOnClickListener(v -> submitReview());
    }

    private void submitReview() {
        if (!com.example.projectcuoikiltdd.utils.UserSession.getInstance(this).isLoggedIn()) {
            Toast.makeText(this, "Vui lòng đăng nhập để gửi đánh giá", Toast.LENGTH_SHORT).show();
            startActivity(new android.content.Intent(this, LoginActivity.class)); return;
        }
        // Kiểm tra số sao hợp lệ (1 - 5 sao)
        if (rating < 1 || rating > 5) {
            Toast.makeText(this, "Vui lòng chọn số sao đánh giá (từ 1 đến 5 sao)", Toast.LENGTH_SHORT).show();
            return;
        }

        String content = edtReview.getText().toString().trim();
        if (TextUtils.isEmpty(content)) {
            edtReview.setError("Vui lòng nhập nội dung nhận xét");
            edtReview.requestFocus();
            return;
        }

        if (editingReview != null) {
            editingReview.setHinhAnh(com.example.projectcuoikiltdd.utils.PhotoStore.encode(photos));
            editingReview.setSoSao(rating);
            editingReview.setNoiDung(content);
            editingReview.setNgayDanhGia(System.currentTimeMillis());
            applyCriteria(editingReview);
            danhGiaViewModel.update(editingReview);

        } else {
            DanhGia newReview = new DanhGia(
                    currentUserId,
                    placeId,
                    rating,
                    content,
                    com.example.projectcuoikiltdd.utils.PhotoStore.encode(photos),
                    System.currentTimeMillis()
            );
            applyCriteria(newReview);
            danhGiaViewModel.insert(newReview);

        }

    }

    private void resetForm() {
        for(var bar:criteria)if(bar!=null)bar.setRating(0);
        photos.clear();renderPhotos();
        editingReview = null;
        rating = 0;
        updateStars();
        edtReview.setText("");
        edtReview.clearFocus();
        btnSubmit.setText("➤ Gửi đánh giá");
    }



    private void setCriteria(DanhGia r){Double[] values={r.getScenery(),r.getService(),r.getCleanliness(),r.getValue()};for(int i=0;i<4;i++)if(criteria[i]!=null)criteria[i].setRating(values[i]==null?0:values[i].floatValue());}
    private void applyCriteria(DanhGia r){r.setScenery(score(0));r.setService(score(1));r.setCleanliness(score(2));r.setValue(score(3));}
    private Double score(int i){return criteria[i]==null||criteria[i].getRating()==0?null:(double)criteria[i].getRating();}
    private void filterReviews(){
        ((TextView)findViewById(R.id.reviewFilterAll)).setText("Tất cả ("+allReviews.size()+")");
        long photoCount=allReviews.stream().filter(r->!com.example.projectcuoikiltdd.utils.PhotoStore.decode(r.getHinhAnh()).isEmpty()).count();
        ((TextView)findViewById(R.id.reviewFilterPhotos)).setText("Có ảnh ("+photoCount+")");
        ((TextView)findViewById(R.id.reviewFilterFive)).setText("5 sao ("+allReviews.stream().filter(r->Math.round(r.getSoSao())==5).count()+")");java.util.ArrayList<DanhGia> result=new java.util.ArrayList<>();for(DanhGia r:allReviews)if((!photoOnly||!com.example.projectcuoikiltdd.utils.PhotoStore.decode(r.getHinhAnh()).isEmpty())&&(starsFilter==0||Math.round(r.getSoSao())==starsFilter))result.add(r);adapter.setData(result);}
    private void renderPhotos(){
        android.view.ViewGroup row=findViewById(R.id.reviewSelectedPhotos);row.removeAllViews();
        for(String path:new java.util.ArrayList<>(photos)){
            android.widget.ImageView image=new android.widget.ImageView(this);int size=(int)(76*getResources().getDisplayMetrics().density);row.addView(image,new android.view.ViewGroup.LayoutParams(size,size));
            image.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);image.setContentDescription("Ảnh đã chọn; giữ để bỏ ảnh");com.example.projectcuoikiltdd.utils.PhotoStore.show(image,path);
            image.setOnClickListener(v->com.example.projectcuoikiltdd.utils.PhotoStore.open(this,path));
            image.setOnLongClickListener(v->{photos.remove(path);renderPhotos();return true;});
        }
        ((TextView)findViewById(R.id.reviewSelectedCount)).setText(photos.size()+"/5 ảnh • Giữ ảnh để bỏ");
    }
    private void findText(android.view.ViewGroup root,String text,Runnable action){
        for(int i=0;i<root.getChildCount();i++){android.view.View v=root.getChildAt(i);if(v instanceof TextView&&text.equals(com.example.projectcuoikiltdd.utils.UiText.original(this,((TextView)v).getText().toString())))v.setOnClickListener(w->action.run());if(v instanceof android.view.ViewGroup)findText((android.view.ViewGroup)v,text,action);}
    }
    @Override protected void onSaveInstanceState(Bundle state){
state.putStringArrayList("photos",photos);state.putInt("rating",rating);state.putInt("placeId",placeId);if(editingReview!=null)getIntent().putExtra("editReview",editingReview.getIdDanhGia());super.onSaveInstanceState(state);}
    private void updateStars() {
        for (int i = 0; i < stars.length; i++) {
            stars[i].setTextColor(i < rating ? Color.parseColor("#F5A623") : Color.parseColor("#C8D6C8"));
        }
    }

    private void updateStatistics(List<DanhGia> list) {

        int[] targets={R.id.reviewSceneryScore,R.id.reviewServiceScore,R.id.reviewCleanlinessScore,R.id.reviewValueScore};
        for(int i=0;i<4;i++){double sum=0;int count=0;if(list!=null)for(DanhGia review:list){Double[] values={review.getScenery(),review.getService(),review.getCleanliness(),review.getValue()};if(values[i]!=null){sum+=values[i];count++;}}((TextView)findViewById(targets[i])).setText(count==0?"—":String.format(Locale.US,"%.1f",sum/count));}
        TextView tvAvg = findViewById(R.id.reviewAverage);
        TextView tvAvgStars = findViewById(R.id.reviewAverageStars);
        TextView tvTotal = findViewById(R.id.reviewTotal);
        TextView tvCommunityTotal = findViewById(R.id.reviewCommunityTotal);

        if (list == null || list.isEmpty()) {
            tvAvg.setText("0.0");
            tvAvgStars.setText("☆☆☆☆☆");
            tvTotal.setText("0 nhận xét");
            tvCommunityTotal.setText("0 bài viết");
            setStarBar(R.id.reviewFiveProgress, R.id.reviewFiveShare, 0);
            setStarBar(R.id.reviewFourProgress, R.id.reviewFourShare, 0);
            setStarBar(R.id.reviewThreeProgress, R.id.reviewThreeShare, 0);
            setStarBar(R.id.reviewTwoProgress, R.id.reviewTwoShare, 0);
            setStarBar(R.id.reviewOneProgress, R.id.reviewOneShare, 0);
            return;
        }

        int total = list.size();
        double sum = 0;
        int[] counts = new int[6]; // index 1..5

        for (DanhGia dg : list) {
            sum += dg.getSoSao();
            int s = (int) Math.round(dg.getSoSao());
            if (s >= 1 && s <= 5) {
                counts[s]++;
            }
        }

        double avg = sum / total;
        tvAvg.setText(String.format(Locale.US, "%.1f", avg));
        tvAvgStars.setText(DanhGiaAdapter.buildStarString((int) Math.round(avg)));
        tvTotal.setText(total + " nhận xét");
        tvCommunityTotal.setText(total + " bài viết");

        setStarBar(R.id.reviewFiveProgress, R.id.reviewFiveShare, (counts[5] * 100) / total);
        setStarBar(R.id.reviewFourProgress, R.id.reviewFourShare, (counts[4] * 100) / total);
        setStarBar(R.id.reviewThreeProgress, R.id.reviewThreeShare, (counts[3] * 100) / total);
        setStarBar(R.id.reviewTwoProgress, R.id.reviewTwoShare, (counts[2] * 100) / total);
        setStarBar(R.id.reviewOneProgress, R.id.reviewOneShare, (counts[1] * 100) / total);
    }

    private void setStarBar(int progressId, int labelId, int percent) {
        ProgressBar pb = findViewById(progressId);
        TextView tv = findViewById(labelId);
        if (pb != null) pb.setProgress(percent);
        if (tv != null) tv.setText(percent + "%");
    }
}
