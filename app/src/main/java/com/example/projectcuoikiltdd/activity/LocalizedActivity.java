package com.example.projectcuoikiltdd.activity;
public class LocalizedActivity extends androidx.appcompat.app.AppCompatActivity {
    private static boolean localNetworkRequested;
    private boolean localNetworkRequestPending;
    private Runnable afterLocalNetworkGrant;
    private final androidx.activity.result.ActivityResultLauncher<String> localNetworkPermission =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(), granted -> {
                localNetworkRequestPending = false;
                Runnable action = afterLocalNetworkGrant;
                afterLocalNetworkGrant = null;
                if (granted) {
                    if (action != null) action.run();
                } else {
                    android.widget.Toast.makeText(this, "Cần cho phép quyền mạng cục bộ để kết nối máy tính chạy Việt Hành.", android.widget.Toast.LENGTH_LONG).show();
                }
            });

    @Override protected void onPostResume() {
        super.onPostResume();
        if (!localNetworkRequested && com.example.projectcuoikiltdd.utils.LocalBackendAccess.missingPermission(this)) {
            requestLocalNetwork(null);
        }
    }

    protected void withBackendAccess(Runnable action) {
        if (com.example.projectcuoikiltdd.utils.LocalBackendAccess.missingPermission(this)) requestLocalNetwork(action);
        else action.run();
    }

    private void requestLocalNetwork(Runnable action) {
        if (action != null) afterLocalNetworkGrant = action;
        if (localNetworkRequestPending) return;
        localNetworkRequested = true;
        localNetworkRequestPending = true;
        localNetworkPermission.launch(com.example.projectcuoikiltdd.utils.LocalBackendAccess.PERMISSION);
    }
    @Override protected void attachBaseContext(android.content.Context base){
        super.attachBaseContext(com.example.projectcuoikiltdd.utils.UiText.localizedContext(base));
    }
    @Override public void onContentChanged(){
        super.onContentChanged();
        android.view.View root=findViewById(android.R.id.content);
        if(root!=null)root.getViewTreeObserver().addOnGlobalLayoutListener(()->com.example.projectcuoikiltdd.utils.UiText.translate(this,root));
    }
}
