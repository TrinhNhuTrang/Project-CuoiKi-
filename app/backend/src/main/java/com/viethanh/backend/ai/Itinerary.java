package com.viethanh.backend.ai;

import java.util.List;

public record Itinerary(String destination, String startDate, String endDate, List<Day> days) {
    public record Day(String date, List<Stop> stops) {}
    public record Stop(int placeId, String period, String note) {}
}
