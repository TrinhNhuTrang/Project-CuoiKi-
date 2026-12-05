package com.viethanh.backend;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class BackendHttpTest {
    private static final JsonMapper JSON = new JsonMapper();
    private final HttpClient client = HttpClient.newHttpClient();

    @TempDir Path data;

    @Test
    void catalogueAccountsAndTripSnapshotWorkOverHttpAndSurviveRestart() throws Exception {
        String payload = """
                {"version":1,
                 "categories":[{"idDanhMuc":1,"tenDanhMuc":"Thiên nhiên"}],
                 "places":[{"idDiadiem":10,"idDanhMuc":1,"tenDiaDiem":"Đồi chè","diaChi":"Đà Lạt",
                            "viDo":0,"kinhDo":0,"giaVe":-1}],
                 "trips":[{"tenChuyenDi":"Cuối tuần","diaChi":"Đà Lạt","ngayBatDau":100,
                           "ngayKetThuc":200,"chiPhiDuKien":0}],
                 "favorites":[{"idDiadiem":10}],
                 "reviews":[{"idDiadiem":10,"soSao":5,"noiDung":"Cảnh đẹp","ngayDanhGia":100}],
                 "visited":["10"],"images":{},
                 "profile":{"hoTen":"Người dùng","soDienThoai":"","avatarUri":null}}
                """;
        try (var server = start()) {
            assertEquals("UP", json(request(server, "GET", "/api/health", null, null), 200).path("status").asString());
            JsonNode places = json(request(server, "GET", "/api/dia-diem?tinhId=4&loaiId=2&tuKhoa=trang+an", null, null), 200);
            assertEquals(1, places.size());
            assertEquals("Quần thể danh thắng Tràng An", places.path(0).path("tenDiaDiem").asString());
            assertEquals(404, request(server, "GET", "/api/dia-diem/999", null, null).statusCode());
            assertEquals(401, request(server, "GET", "/api/account/backup/status", null, null).statusCode());
            assertEquals(400, request(server, "POST", "/api/account/login", null, "{").statusCode());

            String owner = register(server, "owner@example.test");
            String other = register(server, "other@example.test");
            String update = JSON.writeValueAsString(Map.of("revision", 0, "payload", payload));
            assertEquals(1, json(request(server, "PUT", "/api/account/backup", owner, update), 200).path("revision").asInt());
            assertEquals(409, request(server, "PUT", "/api/account/backup", owner, update).statusCode());
            JsonNode status = json(request(server, "GET", "/api/account/backup/status", owner, null), 200);
            assertEquals(1, status.path("revision").asInt());
            assertFalse(status.has("payload"));
            assertEquals("", json(request(server, "GET", "/api/account/backup", other, null), 200).path("payload").asString());
        }
        try (var server = start()) {
            String credentials = JSON.writeValueAsString(Map.of("email", "owner@example.test", "password", "Password123"));
            String token = json(request(server, "POST", "/api/account/login", null, credentials), 200).path("token").asString();
            JsonNode backup = json(request(server, "GET", "/api/account/backup", token, null), 200);
            assertEquals(1, backup.path("revision").asInt());
            assertEquals(JSON.readTree(payload), JSON.readTree(backup.path("payload").asString()));
        }
    }

    @Test
    void chatRequiresAServerSessionWhenConfiguredAndEnforcesQuota() throws Exception {
        String payload = "{\"message\":\"Gợi ý chuyến đi\",\"history\":[],\"context\":{},\"catalogue\":[]}";
        try (var server = start(true)) {
            assertEquals("AI_AUTH_REQUIRED", json(request(server, "POST", "/api/ai/chat", null, payload), 401)
                    .path("code").asString());
            String token = register(server, "chat@example.test");
            for (int i = 0; i < 12; i++) {
                assertEquals("NO_MATCH", json(request(server, "POST", "/api/ai/chat", token, payload), 200)
                        .path("status").asString());
            }
            var limited = request(server, "POST", "/api/ai/chat", token, payload);
            assertEquals("AI_RATE_LIMIT", json(limited, 429).path("code").asString());
            assertTrue(Integer.parseInt(limited.headers().firstValue("Retry-After").orElse("0")) > 0);
        }
    }

    private ServletWebServerApplicationContext start() {
        return start(false);
    }

    private ServletWebServerApplicationContext start(boolean auth) {
        return (ServletWebServerApplicationContext) new SpringApplicationBuilder(VietHanhApplication.class).run(
                "--server.address=127.0.0.1", "--server.port=0", "--spring.main.banner-mode=off",
                "--viethanh.ai.api-key=", "--viethanh.ai.require-auth=" + auth,
                "--spring.datasource.url=jdbc:h2:file:" + data.resolve("test-backend"));
    }

    private String register(ServletWebServerApplicationContext server, String email) throws Exception {
        String body = JSON.writeValueAsString(Map.of("email", email, "password", "Password123", "name", "Người dùng"));
        return json(request(server, "POST", "/api/account/register", null, body), 200).path("token").asString();
    }

    private HttpResponse<String> request(ServletWebServerApplicationContext server, String method, String path,
                                         String token, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getWebServer().getPort() + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) request.header("Content-Type", "application/json");
        if (token != null) request.header("Authorization", "Bearer " + token);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonNode json(HttpResponse<String> response, int status) {
        assertEquals(status, response.statusCode(), response.body());
        return JSON.readTree(response.body());
    }
}
