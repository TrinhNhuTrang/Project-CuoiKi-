package com.viethanh.backend.ai;

import java.util.List;
import com.viethanh.backend.diadiem.DiaDiem;

public record ChatResponse(String status, String reply, List<DiaDiem> places, Itinerary itinerary, String source, TripSetup tripSetup) {
    public ChatResponse(String status, String reply, List<DiaDiem> places, Itinerary itinerary) {
        this(status, reply, places, itinerary, "BACKEND", null);
    }
    public ChatResponse(String status, String reply, List<DiaDiem> places, Itinerary itinerary, String source) {
        this(status, reply, places, itinerary, source, null);
    }
}
