package com.viethanh.backend;

import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class HealthController {
    private final JdbcTemplate database;

    HealthController(JdbcTemplate database) {
        this.database = database;
    }

    @GetMapping("/api/health")
    Map<String, String> health() {
        database.queryForObject("SELECT 1", Integer.class);
        return Map.of("service", "viethanh-backend", "status", "UP");
    }
}
