package com.viethanh.backend.ai;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
class AiRequestGate {
    private static final long WINDOW = TimeUnit.MINUTES.toNanos(1);
    private static final int REQUESTS_PER_CLIENT = 12;
    private static final int REQUESTS_TOTAL = 60;
    private final ArrayDeque<Long> total = new ArrayDeque<>();
    private final Map<String, ArrayDeque<Long>> clients = new HashMap<>();

    synchronized void allow(String client) {
        long now = System.nanoTime();
        long expired = now - WINDOW;
        discardExpired(total, expired);
        clients.values().removeIf(times -> {
            discardExpired(times, expired);
            return times.isEmpty();
        });
        ArrayDeque<Long> recent = clients.get(client);
        long wait = Math.max(waitFor(total, REQUESTS_TOTAL, now),
                recent == null ? 0 : waitFor(recent, REQUESTS_PER_CLIENT, now));
        if (wait > 0) {
            int seconds = (int) TimeUnit.NANOSECONDS.toSeconds(wait - 1) + 1;
            throw new AiException(HttpStatus.TOO_MANY_REQUESTS, "AI_RATE_LIMIT",
                    "Đã đạt giới hạn yêu cầu AI. Vui lòng thử lại sau.", true, seconds);
        }
        total.addLast(now);
        clients.computeIfAbsent(client, ignored -> new ArrayDeque<>()).addLast(now);
    }

    private static void discardExpired(ArrayDeque<Long> times, long expired) {
        while (!times.isEmpty() && times.getFirst() <= expired) times.removeFirst();
    }

    private static long waitFor(ArrayDeque<Long> times, int limit, long now) {
        return times.size() < limit ? 0 : WINDOW - (now - times.getFirst());
    }
}
