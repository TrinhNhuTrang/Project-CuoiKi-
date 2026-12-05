package com.example.projectcuoikiltdd.data.entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ChatMessage {
    public final String role;
    public final String content;
    public final List<ChatPlace> places;
    public final long sentAt;
    public final String draftResponse;
    public final String tripSetup;
    public final String itineraryToken = java.util.UUID.randomUUID().toString();

    public ChatMessage(String role, String content, List<ChatPlace> places) {
        this(role, content, places, null);
    }

    public ChatMessage(String role, String content, List<ChatPlace> places, String draftResponse) {
        this(role, content, places, draftResponse, null);
    }

    public ChatMessage(String role, String content, List<ChatPlace> places, String draftResponse, String tripSetup) {
        this.role = role;
        this.content = content;
        this.sentAt = System.currentTimeMillis();
        this.draftResponse = draftResponse;
        this.tripSetup = tripSetup;
        this.places = Collections.unmodifiableList(new ArrayList<>(places));
    }
}
