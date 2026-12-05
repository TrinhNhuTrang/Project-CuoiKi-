package com.example.projectcuoikiltdd.data.entity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.Serializable;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;

public final class TripDraft implements Serializable {
    private static final long serialVersionUID = 1L;
    public static final String[] PERIODS = {"MORNING", "AFTERNOON", "EVENING"};
    public String token = UUID.randomUUID().toString();
    public int tripId;
    public String name;
    public String destination;
    public String startDate;
    public String endDate;
    public String note = "";
    public double budget;
    public boolean ai;
    public final List<Day> days = new ArrayList<>();
    public final List<ChatPlace> places = new ArrayList<>();

    public static final class Day implements Serializable {
        private static final long serialVersionUID = 1L;
        public String date;
        public final List<Stop> stops = new ArrayList<>();
        public Day(String date) { this.date = date; }
    }

    public static final class Stop implements Serializable {
        private static final long serialVersionUID = 1L;
        public int placeId;
        public String period;
        public String note;
        public Stop(int placeId, String period, String note) {
            this.placeId = placeId;
            this.period = period;
            this.note = note;
        }
    }

    public void createEmptyDays() {
        days.clear();
        Calendar date = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        date.setTimeInMillis(timestamp(startDate));
        long end = timestamp(endDate);
        while (date.getTimeInMillis() <= end) {
            days.add(new Day(isoDate(date)));
            date.add(Calendar.DAY_OF_MONTH, 1);
        }
    }

    public TripDraft copyDetails() {
        TripDraft copy = new TripDraft();
        copy.token = token;
        copy.tripId = tripId;
        copy.name = name;
        copy.destination = destination;
        copy.startDate = startDate;
        copy.endDate = endDate;
        copy.note = note;
        copy.budget = budget;
        copy.ai = ai;
        return copy;
    }

    public void applyResponse(JSONObject response) throws JSONException {
        if (!"ANSWER".equals(response.getString("status")) || response.isNull("itinerary")) {
            throw new IllegalArgumentException(response.optString("reply", "Chưa có lịch trình phù hợp."));
        }
        JSONObject plan = response.getJSONObject("itinerary");
        if (!startDate.equals(plan.getString("startDate")) || !endDate.equals(plan.getString("endDate"))) {
            throw new IllegalArgumentException("Ngày trong lịch trình chưa khớp yêu cầu.");
        }
        days.clear();
        places.clear();
        JSONArray items = response.getJSONArray("places");
        for (int index = 0; index < items.length(); index++) places.add(new ChatPlace(items.getJSONObject(index)));
        JSONArray planDays = plan.getJSONArray("days");
        for (int index = 0; index < planDays.length(); index++) {
            JSONObject entry = planDays.getJSONObject(index);
            Day day = new Day(entry.getString("date"));
            JSONArray stops = entry.getJSONArray("stops");
            for (int stopIndex = 0; stopIndex < stops.length(); stopIndex++) {
                JSONObject stop = stops.getJSONObject(stopIndex);
                day.stops.add(new Stop(stop.getInt("placeId"), stop.getString("period"), stop.getString("note")));
            }
            days.add(day);
        }
        validate();
    }

    /** Assign the chosen calendar dates to the exact suggestion shown in chat. */
    public void applySuggestion(JSONObject response) throws JSONException {
        JSONObject plan = response.getJSONObject("itinerary");
        JSONArray suggestedDays = plan.getJSONArray("days");
        if (!plan.isNull("startDate") || !plan.isNull("endDate") || suggestedDays.length() != days.size()
                || !destination.equals(plan.getString("destination"))) {
            throw new IllegalArgumentException("Gợi ý chưa khớp điểm đến hoặc số ngày đã chọn.");
        }
        for (int index = 0; index < suggestedDays.length(); index++) {
            JSONObject day = suggestedDays.getJSONObject(index);
            if (!day.isNull("date")) throw new IllegalArgumentException("Ngày gợi ý chưa hợp lệ.");
            day.put("date", days.get(index).date);
        }
        plan.put("startDate", startDate).put("endDate", endDate);
        ai = true;
        applyResponse(response);
    }

    public ChatPlace place(int id) {
        for (ChatPlace place : places) if (place.id == id) return place;
        throw new IllegalArgumentException("Địa điểm trong lịch trình chưa hợp lệ.");
    }

    public void validate() {
        if (name == null || name.trim().isEmpty() || name.length() > 200 || destination == null
                || destination.trim().isEmpty() || destination.length() > 200 || token == null || token.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng nhập tên chuyến đi và điểm đến, tối đa 200 ký tự.");
        }
        long start = timestamp(startDate);
        long end = timestamp(endDate);
        long count = (end - start) / 86400000L + 1;
        if (end < start || days.size() != count) {
            throw new IllegalArgumentException("Các ngày trong lịch trình phải liên tiếp và khớp ngày đã chọn.");
        }
        if (!Double.isFinite(budget) || budget < 0 || note.length() > 2000) {
            throw new IllegalArgumentException("Ngân sách phải từ 0 trở lên và ghi chú tối đa 2000 ký tự.");
        }
        for (int index = 0; index < days.size(); index++) {
            Day day = days.get(index);
            if (timestamp(day.date) != start + index * 86400000L || day.stops.size() > 3 || (ai && day.stops.isEmpty())) {
                throw new IllegalArgumentException("Mỗi ngày AI cần từ 1 đến 3 địa điểm. Hãy bổ sung ngày còn trống.");
            }
            Set<String> periods = new HashSet<>();
            Set<Integer> placesForDay = new HashSet<>();
            for (Stop stop : day.stops) {
                place(stop.placeId);
                if (!placesForDay.add(stop.placeId) || !periods.add(stop.period) || periodIndex(stop.period) < 0
                        || stop.note == null || stop.note.trim().isEmpty() || stop.note.length() > 500) {
                    throw new IllegalArgumentException("Mỗi ngày cần dùng địa điểm và buổi riêng cho từng điểm dừng. Ghi chú tối đa 500 ký tự.");
                }
            }
        }
    }

    public JSONObject toJson() throws JSONException {
        JSONArray planDays = new JSONArray();
        for (Day day : days) {
            JSONArray stops = new JSONArray();
            for (Stop stop : day.stops) stops.put(new JSONObject().put("placeId", stop.placeId)
                    .put("period", stop.period).put("note", stop.note));
            planDays.put(new JSONObject().put("date", day.date).put("stops", stops));
        }
        JSONArray sourcePlaces = new JSONArray();
        for (ChatPlace place : places) sourcePlaces.put(place.toJson());
        return new JSONObject().put("token", token).put("tripId", tripId).put("name", name).put("destination", destination)
                .put("startDate", startDate).put("endDate", endDate).put("note", note).put("budget", budget)
                .put("ai", ai).put("days", planDays).put("places", sourcePlaces);
    }

    public static TripDraft fromJson(String value) throws JSONException {
        JSONObject data = new JSONObject(value);
        TripDraft draft = new TripDraft();
        draft.token = data.getString("token");
        draft.tripId = data.optInt("tripId", 0);
        draft.name = data.getString("name");
        draft.destination = data.getString("destination");
        draft.startDate = data.getString("startDate");
        draft.endDate = data.getString("endDate");
        draft.note = data.optString("note", "");
        draft.budget = data.optDouble("budget", 0);
        draft.ai = data.optBoolean("ai", false);
        JSONObject response = new JSONObject().put("status", "ANSWER").put("places", data.getJSONArray("places"))
                .put("itinerary", new JSONObject().put("startDate", draft.startDate).put("endDate", draft.endDate)
                        .put("days", data.getJSONArray("days")));
        draft.applyResponse(response);
        return draft;
    }

    public static TripDraft fromChat(String value) throws JSONException {
        JSONObject response = new JSONObject(value);
        JSONObject plan = response.getJSONObject("itinerary");
        TripDraft draft = new TripDraft();
        draft.destination = plan.getString("destination");
        draft.name = "Chuyến đi " + draft.destination;
        draft.startDate = plan.getString("startDate");
        draft.endDate = plan.getString("endDate");
        draft.ai = true;
        draft.applyResponse(response);
        return draft;
    }

    public static String isoDate(long timestamp) {
        Calendar date = Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        date.setTimeInMillis(timestamp);
        return isoDate(date);
    }

    public static int periodIndex(String period) {
        for (int index = 0; index < PERIODS.length; index++) if (PERIODS[index].equals(period)) return index;
        return -1;
    }

    public static double parseBudget(String value) {
        String digits = value.trim().replaceAll("[.,\\s]", "");
        if (digits.isEmpty()) return 0;
        if (!digits.matches("\\d+")) throw new IllegalArgumentException("Ngân sách cần là số tiền VNĐ từ 0 trở lên.");
        double amount = Double.parseDouble(digits);
        if (!Double.isFinite(amount)) throw new IllegalArgumentException("Ngân sách chưa hợp lệ.");
        return amount;
    }

    public static String isoDate(Calendar date) {
        return String.format(Locale.US, "%04d-%02d-%02d", date.get(Calendar.YEAR),
                date.get(Calendar.MONTH) + 1, date.get(Calendar.DAY_OF_MONTH));
    }

    public static long timestamp(String date) {
        try {
            if (date == null || !date.matches("\\d{4}-\\d{2}-\\d{2}")) throw new ParseException("date", 0);
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            format.setLenient(false);
            format.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
            return format.parse(date).getTime();
        } catch (ParseException exception) {
            throw new IllegalArgumentException("Ngày chưa hợp lệ.");
        }
    }
}
