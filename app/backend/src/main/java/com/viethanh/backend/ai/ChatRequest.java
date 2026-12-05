package com.viethanh.backend.ai;

import java.util.List;

public record ChatRequest(String message, List<Turn> history, Context context,
                          List<com.viethanh.backend.diadiem.DiaDiem> catalogue) {
    public ChatRequest(String message, List<Turn> history, Context context) {
        this(message, history, context, null);
    }
    public record Turn(String role, String content) {}
    public record Context(Integer selectedPlaceId, String destination, String startDate, String endDate) {}
}
