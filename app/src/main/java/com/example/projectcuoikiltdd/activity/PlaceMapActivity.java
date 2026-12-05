package com.example.projectcuoikiltdd.activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.core.content.IntentCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.projectcuoikiltdd.R;
import com.google.android.gms.maps.GoogleMapOptions;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.CameraPosition;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MarkerOptions;

public class PlaceMapActivity extends LocalizedActivity {
    private static final String EXTRA_LOCATION = "map_location";
    private static final float INITIAL_ZOOM = 16f;

    static Intent intentFor(Context context, LatLng location, String name, String address) {
        return new Intent(context, PlaceMapActivity.class)
                .putExtra(EXTRA_LOCATION, location)
                .putExtra(DetailActivity.EXTRA_PLACE_NAME, name)
                .putExtra(DetailActivity.EXTRA_PLACE_ADDRESS, address);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LatLng location = IntentCompat.getParcelableExtra(getIntent(), EXTRA_LOCATION, LatLng.class);
        if (location == null) {
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_place_map);
        View root = findViewById(R.id.placeMapScreen);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            var safeArea = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safeArea.left, safeArea.top, safeArea.right, safeArea.bottom);
            return insets;
        });
        findViewById(R.id.placeMapBack).setOnClickListener(view -> finish());

        String name = getIntent().getStringExtra(DetailActivity.EXTRA_PLACE_NAME);
        String address = getIntent().getStringExtra(DetailActivity.EXTRA_PLACE_ADDRESS);
        TextView title = findViewById(R.id.placeMapName);
        title.setText(TextUtils.isEmpty(name) ? getString(R.string.map_section_title) : name);
        TextView subtitle = findViewById(R.id.placeMapAddress);
        subtitle.setText(address);
        subtitle.setVisibility(TextUtils.isEmpty(address) ? View.GONE : View.VISIBLE);

        var fragments = getSupportFragmentManager();
        var map = (SupportMapFragment) fragments.findFragmentById(R.id.placeMapContainer);
        if (map == null) {
            var options = new GoogleMapOptions()
                    .camera(CameraPosition.fromLatLngZoom(location, INITIAL_ZOOM))
                    .zoomControlsEnabled(true)
                    .zoomGesturesEnabled(true)
                    .mapToolbarEnabled(false);
            map = SupportMapFragment.newInstance(options);
            fragments.beginTransaction()
                    .setReorderingAllowed(true)
                    .add(R.id.placeMapContainer, map)
                    .commit();
        }
        map.getMapAsync(googleMap -> googleMap.addMarker(new MarkerOptions()
                .position(location)
                .title(name)
                .snippet(address)));
    }
}
