package com.viethanh.backend.ai;

/** Information the user has supplied before opening the trip creation form. */
public record TripSetup(String destination, Integer durationDays, String startDate, String endDate) {}
