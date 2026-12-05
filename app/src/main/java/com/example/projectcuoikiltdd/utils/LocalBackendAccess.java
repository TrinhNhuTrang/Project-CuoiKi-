package com.example.projectcuoikiltdd.utils;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import com.example.projectcuoikiltdd.BuildConfig;
import java.net.URI;

/** Android 17 requires runtime consent to reach the development computer on the LAN. */
public final class LocalBackendAccess {
    public static final String PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK";
    private LocalBackendAccess() {}

    public static String baseUrl() throws java.io.IOException {
        if (BuildConfig.API_BASE_URL.isEmpty()) {
            throw new java.io.IOException("Bản phát hành chưa được cấu hình địa chỉ máy chủ Việt Hành.");
        }
        return BuildConfig.API_BASE_URL;
    }

    public static boolean missingPermission(Context context) {
        if (!BuildConfig.DEBUG || Build.VERSION.SDK_INT < 37 || context.getApplicationInfo().targetSdkVersion < 37) return false;
        String host = URI.create(BuildConfig.API_BASE_URL).getHost();
        if (host == null) return false;
        boolean local = host.startsWith("10.") || host.startsWith("192.168.")
                || host.startsWith("169.254.") || host.matches("172\\.(1[6-9]|2[0-9]|3[01])\\..*")
                || host.endsWith(".local") || (!host.contains(".") && !host.contains(":"))
                || host.toLowerCase(java.util.Locale.ROOT).matches("\\[?(?:f[cd][0-9a-f]{2}|fe80):.*");
        // Loopback does not need LAN access (also used by the on-device HTTP test fixture).
        if (host.equals("localhost") || host.startsWith("127.") || host.equals("[::1]") || host.equals("::1")) local = false;
        return local && context.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED;
    }
}
