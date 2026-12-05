package com.example.projectcuoikiltdd.data.repository;

import com.example.projectcuoikiltdd.BuildConfig;
import com.example.projectcuoikiltdd.data.entity.ChatMessage;
import com.example.projectcuoikiltdd.data.entity.ChatPlace;
import com.example.projectcuoikiltdd.data.entity.TripDraft;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class ChatRepository {
    private static final int AI_DAYS_PER_REQUEST = 7;
    private final com.example.projectcuoikiltdd.data.database.AppDatabase database;
    private final android.content.Context appContext;

    public ChatRepository() { database = null; appContext = null; }

    public ChatRepository(android.content.Context context) {
        appContext = context.getApplicationContext();
        database = com.example.projectcuoikiltdd.data.database.AppDatabase.getDatabase(context);
    }

    private JSONObject localPlace(com.example.projectcuoikiltdd.data.entity.DiaDiem place) throws JSONException {
        String[] address = place.getDiaChi().split(",");
        var category = database.danhMucDao().getById(place.getIdDanhMuc());
        return new ChatPlace(place).toJson().put("tinhId", 0)
                .put("tenTinh", address[address.length - 1].trim())
                .put("loaiId", place.getIdDanhMuc()).put("tenLoai", category == null ? "" : category.getTenDanhMuc());
    }

    private JSONObject chatExchange(JSONObject payload) throws IOException, JSONException {
        if (database != null) {
            JSONArray catalogue = new JSONArray();
            for (var place : database.diaDiemDao().getAllNow()) {
                JSONObject item = localPlace(place);
                item.remove("local");
                catalogue.put(item);
            }
            payload.put("catalogue", catalogue);
        }
        JSONObject response = exchange("/api/ai/chat", payload);
        if ("ROOM".equals(response.optString("source"))) {
            JSONArray places = response.getJSONArray("places");
            for (int index = 0; index < places.length(); index++) places.getJSONObject(index).put("local", true);
        }
        return response;
    }
    public static class ApiException extends IOException {
        public final boolean retryable;
        public final int retryAfterSeconds;

        public ApiException(String message, boolean retryable) {
            this(message, retryable, 0);
        }

        public ApiException(String message, boolean retryable, int retryAfterSeconds) {
            super(message);
            this.retryable = retryable;
            this.retryAfterSeconds = retryAfterSeconds;
        }
    }

    public JSONObject request(String message, List<ChatMessage> history, Integer selectedId) throws JSONException {
        JSONArray turns = new JSONArray();
        for (int index = Math.max(0, history.size() - 10); index < history.size(); index++) {
            ChatMessage turn = history.get(index);
            turns.put(new JSONObject().put("role", turn.role).put("content", turn.content));
        }
        JSONObject context = new JSONObject();
        if (selectedId != null) {
            context.put("selectedPlaceId", selectedId);
        }
        return new JSONObject().put("message", message).put("history", turns).put("context", context);
    }

    public ChatMessage send(JSONObject payload) throws IOException, JSONException {
        JSONObject json = chatExchange(payload);
        String status = json.getString("status");
        if (!status.equals("ANSWER") && !status.equals("NEEDS_INPUT") && !status.equals("NO_MATCH")) {
            throw new ApiException("Phản hồi chưa hợp lệ. Vui lòng thử lại.", true);
        }
        List<ChatPlace> places = new ArrayList<>();
        JSONArray items = json.getJSONArray("places");
        for (int index = 0; index < items.length(); index++) {
            places.add(new ChatPlace(items.getJSONObject(index)));
        }
        return new ChatMessage("assistant", json.getString("reply"), places,
                json.isNull("itinerary") ? null : json.toString(),
                json.isNull("tripSetup") ? null : json.getJSONObject("tripSetup").toString());
    }

    public TripDraft generateTrip(TripDraft trip) throws IOException, JSONException, InterruptedException {
        TripDraft itinerary = trip.copyDetails();
        itinerary.ai = true;
        long dayMillis = java.util.concurrent.TimeUnit.DAYS.toMillis(1);
        long end = TripDraft.timestamp(trip.endDate);
        for (long start = TripDraft.timestamp(trip.startDate); start <= end; ) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            long segmentEnd = Math.min(end, start + (AI_DAYS_PER_REQUEST - 1) * dayMillis);
            TripDraft segment = trip.copyDetails();
            segment.ai = true;
            segment.startDate = TripDraft.isoDate(start);
            segment.endDate = TripDraft.isoDate(segmentEnd);
            segment.applyResponse(requestTripSegment(segment));
            itinerary.days.addAll(segment.days);
            for (ChatPlace place : segment.places) {
                if (itinerary.places.stream().noneMatch(existing -> existing.id == place.id)) itinerary.places.add(place);
            }
            start = segmentEnd + dayMillis;
        }
        return itinerary;
    }

    private JSONObject requestTripSegment(TripDraft draft) throws IOException, JSONException {
        JSONObject payload = request("Gợi ý lịch trình tham quan tại " + draft.destination
                + " từ " + draft.startDate + " đến " + draft.endDate, java.util.Collections.emptyList(), null);
        payload.getJSONObject("context").put("destination", draft.destination)
                .put("startDate", draft.startDate).put("endDate", draft.endDate);
        return chatExchange(payload);
    }

    public ChatPlace detail(int id) throws IOException, JSONException {
        return new ChatPlace(exchange("/api/dia-diem/" + id, null));
    }

    public ChatPlace detail(ChatPlace place) throws IOException, JSONException {
        if (place.id < 0) return place;
        if (!place.local || database == null) return detail(place.id);
        var current = database.diaDiemDao().findNow(place.id);
        if (current == null) throw new ApiException("Địa điểm đã mất. Hãy chọn lại địa điểm.", false);
        return new ChatPlace(current);
    }

    private JSONObject exchange(String path, JSONObject payload) throws IOException, JSONException {
        if (appContext != null && com.example.projectcuoikiltdd.utils.LocalBackendAccess.missingPermission(appContext)) {
            throw new ApiException("Chưa được cấp quyền mạng cục bộ. Cho phép quyền Thiết bị ở gần trong Cài đặt ứng dụng rồi nhấn Thử lại.", true);
        }
        HttpURLConnection connection = (HttpURLConnection) new URL(
                com.example.projectcuoikiltdd.utils.LocalBackendAccess.baseUrl() + path).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        // Backend has a 35-second total deadline for Gemini; leave room for transport.
        connection.setReadTimeout(45000);
        connection.setRequestProperty("Accept", "application/json");
        boolean connected = false;
        try {
            if (payload != null && appContext != null) {
                int owner = com.example.projectcuoikiltdd.utils.UserSession.getInstance(appContext).getCurrentUserId(appContext);
                if (owner > 0) {
                    String token = com.example.projectcuoikiltdd.utils.CloudSession.token(appContext, owner);
                    if (!token.isEmpty()) connection.setRequestProperty("Authorization", "Bearer " + token);
                }
            }
            if (payload != null) {
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                connection.setDoOutput(true);
            }
            connection.connect();
            connected = true;
            if (payload != null) {
                try (var output = connection.getOutputStream()) {
                    output.write(payload.toString().getBytes(StandardCharsets.UTF_8));
                }
            }
            int status = connection.getResponseCode();
            InputStream stream = status < 400 ? connection.getInputStream() : connection.getErrorStream();
            String body = read(stream);
            if (status >= 400) {
                if (status == 404) {
                    throw new ApiException("Địa điểm đã mất. Hãy quay lại chat và chọn địa điểm khác.", false);
                }
                JSONObject error;
                try {
                    error = new JSONObject(body);
                } catch (JSONException exception) {
                    throw new ApiException("Dịch vụ chưa sẵn sàng. Vui lòng thử lại.", true);
                }
                int retrySeconds = 0;
                if (status == 429) {
                    try {
                        retrySeconds = Math.min(3600, Math.max(1,
                                Integer.parseInt(connection.getHeaderField("Retry-After"))));
                    } catch (NumberFormatException exception) {
                        retrySeconds = 30;
                    }
                }
                throw new ApiException(error.optString("message", "Chưa thể xử lý yêu cầu."),
                        error.optBoolean("retryable", status >= 500 || status == 429), retrySeconds);
            }
            return new JSONObject(body);
        } catch (java.net.ConnectException | java.net.NoRouteToHostException | java.net.UnknownHostException exception) {
            throw new ApiException(backendUnavailableMessage(), true);
        } catch (SocketTimeoutException exception) {
            if (!connected) throw new ApiException(backendUnavailableMessage(), true);
            throw new ApiException("Chưa nhận được phản hồi từ máy chủ Việt Hành. "
                    + "Kiểm tra kết nối backend và thử lại.", true);
        } finally {
            connection.disconnect();
        }
    }

    private String backendUnavailableMessage() {
        return BuildConfig.DEBUG
                ? "Chưa kết nối được máy chủ Việt Hành. Hãy khởi động backend trên máy tính rồi nhấn Thử lại."
                : "Chưa kết nối được máy chủ Việt Hành. Vui lòng kiểm tra mạng và thử lại.";
    }

    private String read(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }
        try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }
}
