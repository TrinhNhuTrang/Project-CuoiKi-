package com.viethanh.backend.account;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import org.springframework.http.HttpStatus;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Validates the versioned interchange format used by Android's Room backup. */
final class BackupSnapshot {
    private static final int MAX_BYTES = 8_000_000;
    private static final int MAX_ROWS = 5000;
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(tools.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private BackupSnapshot() {}

    static void validate(String payload) {
        if (payload.length() > MAX_BYTES || payload.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw AccountService.error(HttpStatus.PAYLOAD_TOO_LARGE, "Bản sao tối đa 8 MB");
        }
        JsonNode root;
        try {
            root = JSON.readTree(payload);
        } catch (JacksonException invalid) {
            throw invalidSnapshot();
        }
        if (root == null || !root.isObject() || !root.path("version").isIntegralNumber()
                || !root.path("version").canConvertToInt()
                || root.path("version").asInt() != 1) {
            throw invalidSnapshot();
        }
        Set<Integer> categories = new HashSet<>();
        for (JsonNode row : rows(root, "categories")) {
            require(categories.add(id(row, "idDanhMuc")) && hasText(row, "tenDanhMuc"));
        }
        Set<Integer> places = new HashSet<>();
        for (JsonNode row : rows(root, "places")) {
            require(places.add(id(row, "idDiadiem")) && categories.contains(id(row, "idDanhMuc"))
                    && hasText(row, "tenDiaDiem") && hasText(row, "diaChi"));
            require(inRange(row.path("viDo"), -90, 90) && inRange(row.path("kinhDo"), -180, 180)
                    && (inRange(row.path("giaVe"), 0, Double.MAX_VALUE) || inRange(row.path("giaVe"), -1, -1)));
        }
        for (JsonNode row : rows(root, "trips")) {
            JsonNode start = row.path("ngayBatDau"), end = row.path("ngayKetThuc");
            require(hasText(row, "tenChuyenDi") && hasText(row, "diaChi")
                    && start.isIntegralNumber() && end.isIntegralNumber()
                    && start.canConvertToLong() && end.canConvertToLong() && end.asLong() >= start.asLong()
                    && inRange(row.path("chiPhiDuKien"), 0, Double.MAX_VALUE));
        }
        for (JsonNode row : rows(root, "favorites")) {
            require(places.contains(id(row, "idDiadiem")));
        }
        for (JsonNode row : rows(root, "reviews")) {
            require(places.contains(id(row, "idDiadiem")) && inRange(row.path("soSao"), 1, 5)
                    && hasText(row, "noiDung") && row.path("ngayDanhGia").isIntegralNumber()
                    && row.path("ngayDanhGia").canConvertToLong());
        }
        if (root.has("visited")) require(root.path("visited").isArray() && root.path("visited").size() <= MAX_ROWS);
        if (root.has("profile")) {
            JsonNode profile = root.path("profile");
            JsonNode avatar = profile.path("avatarUri");
            require(profile.isObject() && hasText(profile, "hoTen")
                    && profile.path("soDienThoai").isString()
                    && (avatar.isNull() || (avatar.isString() && root.path("images").path(avatar.asString()).isString())));
        }
        if (root.has("images")) require(root.path("images").isObject());
    }

    private static JsonNode rows(JsonNode root, String key) {
        JsonNode array = root.path(key);
        require(array.isArray() && array.size() <= MAX_ROWS);
        return array;
    }

    private static int id(JsonNode row, String field) {
        JsonNode value = row.path(field);
        require(value.isIntegralNumber() && value.canConvertToInt() && value.asInt() > 0);
        return value.asInt();
    }

    private static boolean hasText(JsonNode row, String field) {
        JsonNode value = row.path(field);
        return value.isString() && !value.asString().isBlank();
    }

    private static boolean inRange(JsonNode value, double min, double max) {
        return value.isNumber() && value.asDouble() >= min && value.asDouble() <= max;
    }

    private static void require(boolean condition) {
        if (!condition) throw invalidSnapshot();
    }

    private static RuntimeException invalidSnapshot() {
        return AccountService.error(HttpStatus.BAD_REQUEST, "Bản sao Việt Hành không đúng định dạng");
    }
}
