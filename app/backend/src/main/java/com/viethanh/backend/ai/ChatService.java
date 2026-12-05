package com.viethanh.backend.ai;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.HashSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import com.viethanh.backend.diadiem.DiaDiem;
import com.viethanh.backend.diadiem.DiaDiemRepository;

@Service
public class ChatService {
    static final int MAX_AI_DAYS_PER_REQUEST = 7;
    private static final Pattern DURATION = Pattern.compile("\\b(\\d{1,3}|mot|hai|ba|bon|nam|sau|bay)\\s*(?:ngay\\b|n(?=\\s*\\d+\\s*d\\b))");
    private static final Pattern MONEY_CLAIM = Pattern.compile(
            "\\d[\\d.,]*\\s*(?:vnd|d(?:ong)?\\b|nghin|ngan|trieu|usd|eur|k\\b)|mien phi|[₫$€]",
            Pattern.CASE_INSENSITIVE);
    private final DiaDiemRepository places;
    private final GeminiClient gemini;

    public ChatService(DiaDiemRepository places, GeminiClient gemini) {
        this.places = places;
        this.gemini = gemini;
    }

    public ChatResponse chat(ChatRequest request) {
        validate(request);
        List<DiaDiem> catalogue = request.catalogue() == null ? places.tim(0, 0, "") : validateCatalogue(request.catalogue());
        ChatResponse result = chatWithCatalogue(request, catalogue);
        TripSetup setup = result.tripSetup();
        if (setup == null && result.itinerary() == null && normalize(request.message()).contains("lich trinh")) {
            setup = tripSetup(request, catalogue);
        }
        return new ChatResponse(result.status(), result.reply(), result.places(), result.itinerary(),
                request.catalogue() == null ? "BACKEND" : "ROOM", setup);
    }

    private List<DiaDiem> validateCatalogue(List<DiaDiem> catalogue) {
        if (catalogue.size() > 200) throw new IllegalArgumentException("Mỗi yêu cầu AI hỗ trợ tối đa 200 địa điểm.");
        Set<Integer> ids = new HashSet<>();
        for (DiaDiem place : catalogue) {
            if (place == null || place.id() <= 0 || !ids.add(place.id())) throw new IllegalArgumentException("ID địa điểm chưa hợp lệ.");
            validateText(place.tenDiaDiem(), 200, "Tên địa điểm");
            validateText(place.diaChi(), 500, "Địa chỉ");
            if (place.moTa() == null || place.moTa().length() > 4000 || place.tenTinh() == null
                    || place.tenTinh().length() > 200 || place.tenLoai() == null || place.tenLoai().length() > 200
                    || (place.giaVe() != null && (place.giaVe().signum() < 0 || place.giaVe().compareTo(new java.math.BigDecimal("1000000000000")) > 0))
                    || (place.viDo() != null && (!Double.isFinite(place.viDo()) || Math.abs(place.viDo()) > 90))
                    || (place.kinhDo() != null && (!Double.isFinite(place.kinhDo()) || Math.abs(place.kinhDo()) > 180))) {
                throw new IllegalArgumentException("Thông tin địa điểm chưa hợp lệ.");
            }
        }
        return List.copyOf(catalogue);
    }

    private ChatResponse chatWithCatalogue(ChatRequest request, List<DiaDiem> catalogue) {
        if (catalogue.isEmpty()) return response("NO_MATCH", "Ứng dụng chưa có dữ liệu địa điểm để gợi ý.", List.of());
        var context = request.context();
        boolean wantsItinerary = normalize(request.message()).contains("lich trinh");
        if (wantsItinerary && (context == null || context.startDate() == null || context.endDate() == null)) {
            TripSetup setup = tripSetup(request, catalogue);
            if (setup.durationDays() != null && setup.durationDays() > MAX_AI_DAYS_PER_REQUEST) {
                return new ChatResponse("NEEDS_INPUT", "Nhấn Tạo lịch trình để chọn ngày cho chuyến "
                        + setup.durationDays() + " ngày. Ứng dụng sẽ tạo gợi ý theo từng phần.", List.of(), null, "BACKEND", setup);
            }
        }
        if (context != null && context.selectedPlaceId() != null) {
            if (catalogue.stream().noneMatch(place -> place.id() == context.selectedPlaceId())) {
                throw new IllegalArgumentException("Địa điểm đã mất. Hãy chọn lại địa điểm.");
            }
        }
        if (ambiguousPlaceReference(request, catalogue)) {
            return response("NEEDS_INPUT", "Bạn muốn hỏi địa điểm nào trong các gợi ý trước đó? "
                    + "Hãy chọn thẻ địa điểm hoặc nhập tên địa điểm nhé.", List.of());
        }
        if (wantsItinerary && context != null
                && context.destination() != null && context.startDate() != null && context.endDate() != null) {
            String destination = normalize(context.destination());
            List<DiaDiem> exactPlaces = catalogue.stream()
                    .filter(place -> normalize(place.tenDiaDiem()).equals(destination)).toList();
            if (!exactPlaces.isEmpty()) catalogue = exactPlaces;
            if (catalogue.stream().noneMatch(place -> matchesDestination(place, context.destination()))) {
                return response("NO_MATCH", "Dữ liệu Việt Hành hiện chưa có địa điểm phù hợp với điểm đến này.", List.of());
            }
        }
        GeminiClient.Answer answer = gemini.answer(request, catalogue);
        List<DiaDiem> currentCatalogue = catalogue;
        Set<Integer> offeredIds = catalogue.stream().map(DiaDiem::id).collect(Collectors.toSet());
        List<DiaDiem> matches = answer.placeIds().stream().map(id -> {
            if (!offeredIds.contains(id)) {
                throw AiException.invalidResponse();
            }
            return request.catalogue() == null ? places.timTheoId(id).orElseThrow(AiException::invalidResponse)
                    : currentCatalogue.stream().filter(place -> place.id() == id).findFirst().orElseThrow(AiException::invalidResponse);
        }).toList();

        // Monetary facts come exclusively from current database rows, never generated prose.
        if ("TICKET_PRICE".equals(answer.topic()) && "ANSWER".equals(answer.status())) {
            if (matches.isEmpty()) {
                return response("NEEDS_INPUT", "Bạn muốn hỏi giá vé của địa điểm nào?", List.of());
            }
            String prices = matches.stream().map(place -> {
                if (place.giaVe() == null) {
                    return "Chưa có dữ liệu giá vé cho " + place.tenDiaDiem() + ".";
                }
                if (place.giaVe().signum() == 0) {
                    return place.tenDiaDiem() + " hiện miễn phí theo dữ liệu Việt Hành.";
                }
                return "Giá vé " + place.tenDiaDiem() + " là " + place.giaVe().toPlainString() + " VNĐ.";
            }).collect(Collectors.joining("\n"));
            return response("ANSWER", prices, matches);
        }
        if ("MISSING_DATA".equals(answer.topic()) && "ANSWER".equals(answer.status())) {
            return response("ANSWER", "Dữ liệu Việt Hành hiện chưa có thông tin thời tiết, giờ mở cửa, "
                    + "thời gian di chuyển hoặc tổng chi phí cho chuyến đi.", matches);
        }
        if ("ITINERARY".equals(answer.topic())) {
            if (!"ANSWER".equals(answer.status())) {
                TripSetup setup = tripSetup(request, catalogue);
                return new ChatResponse(answer.status(), answer.reply(), List.of(), null, "BACKEND", setup);
            }
            Itinerary plan = validateItinerary(answer.itinerary(), request, catalogue, matches);
            String reply = plan.startDate() == null
                    ? "Mình gợi ý lịch trình " + plan.days().size() + " ngày dưới đây. Xem từng ngày rồi nhấn Tạo lịch trình nếu bạn muốn dùng gợi ý này nhé."
                    : "Đây là lịch trình mình gợi ý. Nhấn Tạo lịch trình để lưu chuyến đi.";
            return new ChatResponse("ANSWER", reply, matches, plan);
        }
        if (MONEY_CLAIM.matcher(normalize(answer.reply())).find()) {
            throw AiException.invalidResponse();
        }
        return response(answer.status(), answer.reply(), matches);
    }

    private boolean matchesDestination(DiaDiem place, String destination) {
        if (normalize(destination).equals(normalize(place.tenDiaDiem()))) return true;
        String normalized = normalize(destination).replaceAll("\\b(tinh|thanh pho|thi xa|huyen|quan|phuong|xa)\\s+", "");
        for (String part : place.diaChi().split(",")) {
            String area = normalize(part).replaceAll("^(tinh|thanh pho|thi xa|huyen|quan|phuong|xa)\\s+", "");
            if (!area.isBlank() && (normalized.contains(area) || area.equals(normalized))) return true;
        }
        String province = normalize(place.tenTinh()).replaceAll("^(tinh|thanh pho)\\s+", "");
        return !province.isBlank() && normalized.contains(province);
    }

    private TripSetup tripSetup(ChatRequest request, List<DiaDiem> catalogue) {
        var context = request.context();
        String destination = context == null ? null : context.destination();
        List<String> userMessages = new java.util.ArrayList<>();
        userMessages.add(request.message());
        if (request.history() != null) {
            for (int index = request.history().size() - 1; index >= 0; index--) {
                var turn = request.history().get(index);
                if ("user".equals(turn.role())) userMessages.add(turn.content());
            }
        }
        Integer days = null;
        for (String message : userMessages) {
            var match = DURATION.matcher(normalize(message));
            if (match.find()) {
                int count = switch (match.group(1)) {
                    case "mot" -> 1; case "hai" -> 2; case "ba" -> 3; case "bon" -> 4;
                    case "nam" -> 5; case "sau" -> 6; case "bay" -> 7;
                    default -> Integer.parseInt(match.group(1));
                };
                if (count >= 1) days = count;
                break;
            }
        }
        if (destination == null) {
            List<String> areas = catalogue.stream().flatMap(place -> java.util.stream.Stream.concat(
                            java.util.stream.Stream.of(place.tenDiaDiem()), java.util.Arrays.stream(place.diaChi().split(","))))
                    .map(part -> part.trim().replaceFirst("(?iu)^(tỉnh|thành phố|thị xã|huyện|quận|phường|xã)\\s+", ""))
                    .filter(part -> normalize(part).length() >= 3).distinct()
                    .sorted(java.util.Comparator.comparingInt(String::length).reversed()).toList();
            for (String message : userMessages) {
                String text = " " + normalize(message).replaceAll("[^a-z0-9]+", " ").trim() + " ";
                destination = areas.stream().filter(area -> text.contains(" " + normalize(area) + " ")).findFirst().orElse(null);
                if (destination != null) break;
            }
        }
        return new TripSetup(destination, days, context == null ? null : context.startDate(), context == null ? null : context.endDate());
    }

    private boolean ambiguousPlaceReference(ChatRequest request, List<DiaDiem> catalogue) {
        if (request.context() != null && request.context().selectedPlaceId() != null) return false;
        String message = normalize(request.message());
        if (!Pattern.compile("\\b(o do|o day|o day do|noi do|cho do|tai do)\\b").matcher(message).find()
                || catalogue.stream().anyMatch(place -> message.contains(normalize(place.tenDiaDiem())))) return false;
        if (request.history() == null) return false;
        for (int index = request.history().size() - 1; index >= 0; index--) {
            var turn = request.history().get(index);
            if ("assistant".equals(turn.role())) {
                String previous = normalize(turn.content());
                return catalogue.stream().filter(place -> previous.contains(normalize(place.tenDiaDiem()))).count() > 1;
            }
        }
        return false;
    }

    private Itinerary validateItinerary(Itinerary plan, ChatRequest request, List<DiaDiem> catalogue, List<DiaDiem> matches) {
        try {
            var context = request.context();
            TripSetup setup = tripSetup(request, catalogue);
            if (plan == null || plan.destination() == null || plan.destination().isBlank() || plan.destination().length() > 200) {
                throw AiException.invalidResponse();
            }
            LocalDate start = parseDate(plan.startDate());
            LocalDate end = parseDate(plan.endDate());
            boolean undated = start == null && end == null;
            if (!undated && (start == null || end == null)) throw AiException.invalidResponse();
            if (!undated && (context == null || (context.startDate() == null && context.endDate() == null))) {
                Pattern dateMention = Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b|\\b\\d{1,2}/\\d{1,2}(?:/\\d{4})?\\b");
                boolean supplied = dateMention.matcher(request.message()).find()
                        || (request.history() != null && request.history().stream().anyMatch(turn ->
                            "user".equals(turn.role()) && dateMention.matcher(turn.content()).find()));
                if (!supplied) throw AiException.invalidResponse();
            }
            if (plan.days() == null) throw AiException.invalidResponse();
            long count = undated ? plan.days().size() : ChronoUnit.DAYS.between(start, end) + 1;
            if (count < 1 || count > MAX_AI_DAYS_PER_REQUEST || plan.days().size() != count) {
                throw AiException.invalidResponse();
            }
            if (setup.durationDays() != null && setup.durationDays() != count) throw AiException.invalidResponse();
            if (context != null && ((context.startDate() != null && !context.startDate().equals(plan.startDate()))
                    || (context.endDate() != null && !context.endDate().equals(plan.endDate())))) {
                throw AiException.invalidResponse();
            }
            if (matches.isEmpty()) throw AiException.invalidResponse();
            String destination = setup.destination() != null ? setup.destination() : matches.stream()
                    .map(place -> place.tenTinh().isBlank() ? place.diaChi().substring(place.diaChi().lastIndexOf(',') + 1).trim() : place.tenTinh())
                    .map(area -> area.replaceFirst("(?iu)^(tỉnh|thành phố)\\s+", "")).distinct().collect(Collectors.joining(", "));
            if (destination.isBlank() || destination.length() > 200 || matches.stream().anyMatch(place -> !matchesDestination(place, destination))
                    || (setup.destination() != null && matches.stream().anyMatch(place -> !matchesDestination(place, plan.destination())))) {
                throw AiException.invalidResponse();
            }
            Set<Integer> allowed = matches.stream().map(DiaDiem::id).collect(Collectors.toSet());
            Set<Integer> usedPlaces = new HashSet<>();
            List<String> periods = List.of("MORNING", "AFTERNOON", "EVENING");
            for (int index = 0; index < plan.days().size(); index++) {
                var day = plan.days().get(index);
                if (day == null || (undated ? day.date() != null : !start.plusDays(index).toString().equals(day.date())) || day.stops() == null
                        || day.stops().isEmpty() || day.stops().size() > 3) throw AiException.invalidResponse();
                int previous = -1;
                Set<Integer> placesForDay = new HashSet<>();
                for (var stop : day.stops()) {
                    if (stop == null || !allowed.contains(stop.placeId()) || !placesForDay.add(stop.placeId())
                            || stop.period() == null || stop.note() == null || stop.note().isBlank() || stop.note().length() > 500
                            || MONEY_CLAIM.matcher(normalize(stop.note())).find()) throw AiException.invalidResponse();
                    int period = periods.indexOf(stop.period());
                    if (period <= previous) throw AiException.invalidResponse();
                    previous = period;
                    usedPlaces.add(stop.placeId());
                }
            }
            if (!usedPlaces.equals(allowed)) throw AiException.invalidResponse();
            return new Itinerary(destination, plan.startDate(), plan.endDate(), plan.days());
        } catch (IllegalArgumentException exception) {
            throw AiException.invalidResponse();
        }
    }

    private void validate(ChatRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Vui lòng gửi nội dung yêu cầu.");
        }
        validateText(request.message(), 2000, "Tin nhắn");
        if (request.history() != null) {
            if (request.history().size() > 10) {
                throw new IllegalArgumentException("Lịch sử tối đa 10 tin nhắn.");
            }
            for (var turn : request.history()) {
                if (turn == null || !("user".equals(turn.role()) || "assistant".equals(turn.role()))) {
                    throw new IllegalArgumentException("Vai trò trong lịch sử phải là user hoặc assistant.");
                }
                validateText(turn.content(), 2000, "Tin nhắn lịch sử");
            }
        }
        var context = request.context();
        if (context == null) {
            return;
        }
        if (context.selectedPlaceId() != null && context.selectedPlaceId() <= 0) {
            throw new IllegalArgumentException("Mã địa điểm phải lớn hơn 0.");
        }
        if (context.destination() != null) {
            validateText(context.destination(), 200, "Điểm đến");
        }
        LocalDate start = parseDate(context.startDate());
        LocalDate end = parseDate(context.endDate());
        if (start != null && end != null) {
            long days = ChronoUnit.DAYS.between(start, end) + 1;
            if (days < 1 || days > MAX_AI_DAYS_PER_REQUEST) {
                throw new IllegalArgumentException("Khoảng ngày phải theo thứ tự và nằm trong 1 đến 7 ngày.");
            }
        }
    }

    private LocalDate parseDate(String value) {
        if (value == null) {
            return null;
        }
        try {
            if (!value.matches("\\d{4}-\\d{2}-\\d{2}")) {
                throw new DateTimeParseException("Invalid date", value, 0);
            }
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Ngày phải hợp lệ theo định dạng YYYY-MM-DD.");
        }
    }

    private void validateText(String value, int maximum, String field) {
        if (value == null || value.strip().isEmpty()
                || value.strip().codePointCount(0, value.strip().length()) > maximum) {
            throw new IllegalArgumentException(field + " phải có từ 1 đến " + maximum + " ký tự.");
        }
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replace('đ', 'd').strip();
    }

    private ChatResponse response(String status, String reply, List<DiaDiem> matches) {
        return new ChatResponse(status, reply, matches, null);
    }
}
