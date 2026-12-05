package com.example.projectcuoikiltdd.activity;

import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;

import com.example.projectcuoikiltdd.R;
import com.example.projectcuoikiltdd.data.entity.DiaDiem;
import com.example.projectcuoikiltdd.databinding.ActivityMapsBinding;
import com.example.projectcuoikiltdd.viewmodel.DiaDiemViewModel;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MarkerOptions;

public class MapsActivity extends LocalizedActivity implements OnMapReadyCallback {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        ActivityMapsBinding binding = ActivityMapsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Obtain the SupportMapFragment and get notified when the map is ready to be used.
        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager()
                .findFragmentById(R.id.map);
        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }
    }


    private GoogleMap map;
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(request==42&&results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)enableLocation();}
    private void enableLocation(){
        if(checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED&&checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION,android.Manifest.permission.ACCESS_FINE_LOCATION},42);return;}
        if(map!=null)try{map.setMyLocationEnabled(true);map.getUiSettings().setMyLocationButtonEnabled(true);}catch(SecurityException ignored){}
    }
    @Override
    public void onMapReady(GoogleMap googleMap) {

        map=googleMap;
        enableLocation();
        googleMap.getUiSettings().setMapToolbarEnabled(false);
        android.widget.Button back=new android.widget.Button(this);back.setText("‹ Quay lại");addContentView(back,new android.view.ViewGroup.LayoutParams(-2,-2));back.setOnClickListener(v->finish());
        LatLng hcm = new LatLng(10.7769, 106.7009);
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(hcm, 13));

        // Lắng nghe dữ liệu địa điểm du lịch từ SQLite (Room Database) và tự động cắm Marker
        DiaDiemViewModel diaDiemViewModel = new ViewModelProvider(this).get(DiaDiemViewModel.class);
        diaDiemViewModel.getAll().observe(this, listDiaDiem -> {
            googleMap.clear();
            if (listDiaDiem != null && !listDiaDiem.isEmpty()) {
                var bounds=new com.google.android.gms.maps.model.LatLngBounds.Builder();int count=0;
                int owner=com.example.projectcuoikiltdd.utils.UserSession.getInstance(this).getCurrentUserId(this);
                var visited=getSharedPreferences("visited_"+owner,MODE_PRIVATE).getStringSet("ids",java.util.Collections.emptySet());
                for (DiaDiem diaDiem : listDiaDiem) {
                    if (!diaDiem.hasCoordinates()) continue;
                    if(getIntent().getBooleanExtra("visitedOnly",false)&&!visited.contains(String.valueOf(diaDiem.getIdDiadiem())))continue;
                    LatLng point = new LatLng(diaDiem.getViDo(), diaDiem.getKinhDo());
                    bounds.include(point);count++;
                    googleMap.addMarker(new MarkerOptions()
                            .position(point)
                            .title(diaDiem.getTenDiaDiem())
                            .snippet(diaDiem.getDiaChi() + " · " + (diaDiem.getGiaVe() < 0 ? "Chưa có giá vé"
                                    : com.example.projectcuoikiltdd.utils.Money.format(this, diaDiem.getGiaVe()))));
                }
                if(count>0){final var area=bounds.build();findViewById(R.id.map).post(()->googleMap.moveCamera(CameraUpdateFactory.newLatLngBounds(area,80)));}
                else if(getIntent().getBooleanExtra("visitedOnly",false))android.widget.Toast.makeText(this,"Chưa đánh dấu địa điểm đã đến",android.widget.Toast.LENGTH_LONG).show();
            }
        });
    }
}
