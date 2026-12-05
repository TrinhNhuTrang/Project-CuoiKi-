package com.example.projectcuoikiltdd;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class CloudClient {
    public static final int MAX_BACKUP_BYTES = 8_000_000;
    // The backup is a JSON string in the response and its quotes and escapes add bytes.
    private static final int MAX_RESPONSE_BYTES = 2 * MAX_BACKUP_BYTES + 1024;
    private static final int MAX_ERROR_BYTES = 64 * 1024;

    private CloudClient() {}

    public static JSONObject login(String email, String password) throws IOException, JSONException {
        return request("POST", "/api/account/login", new JSONObject().put("email", email).put("password", password), null);
    }

    public static JSONArray catalogue() throws IOException {
        Object response = exchange("GET", "/api/dia-diem", null, null);
        if (response instanceof JSONArray) return (JSONArray) response;
        throw invalidResponse();
    }

    public static JSONObject request(String method, String path, JSONObject body, String token) throws IOException {
        Object response = exchange(method, path, body, token);
        if (response instanceof JSONObject) return (JSONObject) response;
        throw invalidResponse();
    }

    private static Object exchange(String method, String path, JSONObject body, String token) throws IOException {
        String baseUrl = com.example.projectcuoikiltdd.utils.LocalBackendAccess.baseUrl();
        HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        try {
            connection.setRequestMethod(method);
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("Accept", "application/json");
            if (token != null && !token.isEmpty()) connection.setRequestProperty("Authorization", "Bearer " + token);
            if (body != null) {
                byte[] encoded = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(encoded.length);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(encoded);
                }
            }
            int status = connection.getResponseCode();
            boolean success = status >= 200 && status < 300;
            String content = read(success ? connection.getInputStream() : connection.getErrorStream(),
                    success ? MAX_RESPONSE_BYTES : MAX_ERROR_BYTES);
            if (!success) {
                String fallback = "Máy chủ chưa xử lý được yêu cầu (" + status + ")";
                String message = fallback;
                try {
                    message = new JSONObject(content).optString("message", fallback);
                } catch (JSONException ignored) {
                    // Upstream proxies may return an HTML error page.
                }
                throw new IOException(message);
            }
            try {
                return new JSONTokener(content).nextValue();
            } catch (JSONException invalid) {
                throw invalidResponse();
            }
        } finally {
            connection.disconnect();
        }
    }

    private static String read(InputStream stream, int limit) throws IOException {
        if (stream == null) return "";
        try (InputStream in = stream; ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) {
                if (bytes.size() + count > limit) throw new IOException("Dữ liệu từ máy chủ vượt giới hạn");
                bytes.write(buffer, 0, count);
            }
            return bytes.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static IOException invalidResponse() {
        return new IOException("Máy chủ trả dữ liệu không hợp lệ");
    }

    public static void requestReset(String email) throws IOException, JSONException {
        request("POST", "/api/account/forgot", new JSONObject().put("email", email), null);
    }

    public static void reset(String email, String code, String password) throws IOException, JSONException {
        request("POST", "/api/account/reset",
                new JSONObject().put("email", email).put("code", code).put("password", password), null);
    }
}
