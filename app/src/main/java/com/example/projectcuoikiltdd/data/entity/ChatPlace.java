package com.example.projectcuoikiltdd.data.entity;

import org.json.JSONException;
import org.json.JSONObject;

/** A place in a saved itinerary or an assistant response. */
public final class ChatPlace implements java.io.Serializable {
    private static final long serialVersionUID = 1L;
    public final int id;
    public final String name;
    public final String address;
    public final String description;
    public final Double latitude;
    public final Double longitude;
    public final Double ticketPrice;
    public final boolean local;

    public ChatPlace(DiaDiem place) {
        id = place.getIdDiadiem();
        local = true;
        name = place.getTenDiaDiem();
        address = place.getDiaChi();
        description = place.getMoTa() == null ? "" : place.getMoTa();
        latitude = place.hasCoordinates() ? place.getViDo() : null;
        longitude = place.hasCoordinates() ? place.getKinhDo() : null;
        ticketPrice = place.getGiaVe() < 0 ? null : place.getGiaVe();
    }

    public ChatPlace(JSONObject json) throws JSONException {
        id = json.getInt("id");
        local = json.optBoolean("local", false);
        name = json.getString("tenDiaDiem");
        address = json.getString("diaChi");
        description = json.getString("moTa");
        latitude = json.isNull("viDo") ? null : json.getDouble("viDo");
        longitude = json.isNull("kinhDo") ? null : json.getDouble("kinhDo");
        ticketPrice = json.isNull("giaVe") ? null : json.getDouble("giaVe");
    }

    public JSONObject toJson() throws JSONException {
        return new JSONObject().put("id", id).put("local", local).put("tenDiaDiem", name).put("diaChi", address)
                .put("moTa", description).put("viDo", latitude == null ? JSONObject.NULL : latitude)
                .put("kinhDo", longitude == null ? JSONObject.NULL : longitude)
                .put("giaVe", ticketPrice == null ? JSONObject.NULL : ticketPrice);
    }
}
