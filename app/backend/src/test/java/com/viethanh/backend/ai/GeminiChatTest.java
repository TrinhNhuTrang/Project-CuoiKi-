package com.viethanh.backend.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import com.viethanh.backend.diadiem.DiaDiem;
import com.viethanh.backend.diadiem.DiaDiemRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class GeminiChatTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private final AtomicReference<JsonNode> sent = new AtomicReference<>();
    private HttpServer server;
    private HttpClient http;
    private GeminiClient client;
    private volatile int upstreamStatus;
    private volatile String upstreamBody;
    private volatile String upstreamRetryAfter;
    private volatile boolean busyOnce;
    private volatile long providerDelayMillis;
    private final AtomicInteger calls = new AtomicInteger();
    private final ChatRequest request = new ChatRequest("Gợi ý Đà Lạt", List.of(), null);

    @BeforeEach
    void startProvider() throws Exception {
        http = HttpClient.newHttpClient();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        upstreamStatus = 200;
        upstreamBody = generated("ANSWER", "Bạn có thể ghé Đồi chè Cầu Đất.", List.of(1), "PLACES");
        server.createContext("/models/test-model:generateContent", exchange -> {
            int callNumber = calls.incrementAndGet();
            sent.set(json.readTree(exchange.getRequestBody()));
            if (upstreamRetryAfter != null) {
                exchange.getResponseHeaders().add("Retry-After", upstreamRetryAfter);
            }
            byte[] bytes = upstreamBody.getBytes(StandardCharsets.UTF_8);
            if (providerDelayMillis > 0) {
                try { Thread.sleep(providerDelayMillis); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            }
            int status = busyOnce && callNumber == 1 ? 503 : upstreamStatus;
            exchange.sendResponseHeaders(status, bytes.length);
            try (var output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
        server.start();
        client = new GeminiClient(json, "test-key", "test-model", http,
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/"));
    }

    @AfterEach
    void stopProvider() {
        server.stop(0);
        http.close();
    }

    @Test
    void sendsHistoryAsRolesAndKeepsCatalogueInSystemContext() {
        var conversation = new ChatRequest("Ở đó có gì?", List.of(
                new ChatRequest.Turn("user", "Đà Lạt"),
                new ChatRequest.Turn("assistant", "Đồi chè Cầu Đất")),
                new ChatRequest.Context(1, null, null, null));
        var result = client.answer(conversation, List.of(Map.of("id", 1, "tenDiaDiem", "Đồi chè Cầu Đất")));
        assertEquals(List.of(1), result.placeIds());
        JsonNode payload = sent.get();
        assertEquals("model", payload.path("contents").path(1).path("role").asString());
        assertEquals("Ở đó có gì?", payload.path("contents").path(2).path("parts").path(0).path("text").asString());
        assertTrue(payload.path("systemInstruction").toString().contains("selectedPlaceId"));
        assertEquals("application/json", payload.path("generationConfig").path("responseMimeType").asString());
    }

    @Test
    void malformedProviderJsonProducesRecoverableError() {
        upstreamBody = "{";
        assertEquals("AI_INVALID_RESPONSE", assertThrows(AiException.class,
                () -> client.answer(request, List.of())).code());
    }

    @Test
    void truncatedOrBlockedResponseIsRejected() {
        upstreamBody = "{\"candidates\":[{\"finishReason\":\"MAX_TOKENS\"}]}";
        assertThrows(AiException.class, () -> client.answer(request, List.of()));
    }

    @Test
    void duplicateFractionalAndInconsistentIdsAreRejected() {
        for (String answer : List.of(
                "{\"status\":\"ANSWER\",\"reply\":\"Gợi ý\",\"placeIds\":[1,1],\"topic\":\"PLACES\"}",
                "{\"status\":\"ANSWER\",\"reply\":\"Gợi ý\",\"placeIds\":[1.5],\"topic\":\"PLACES\"}",
                "{\"status\":\"NO_MATCH\",\"reply\":\"Chưa có\",\"placeIds\":[1],\"topic\":\"PLACES\"}")) {
            upstreamBody = envelope(answer);
            assertThrows(AiException.class, () -> client.answer(request, List.of()));
        }
    }

    @Test
    void rateLimitPreservesRetryAfter() {
        upstreamStatus = 429;
        upstreamRetryAfter = "17";
        var error = assertThrows(AiException.class, () -> client.answer(request, List.of()));
        assertEquals(17, error.retryAfterSeconds());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, error.status());
        assertTrue(error.retryable());
        var response = new ChatErrors().ai(error);
        assertEquals("17", response.getHeaders().getFirst("Retry-After"));
    }

    @Test
    void providerErrorsAreSanitized() {
        upstreamStatus = 403;
        upstreamBody = "sensitive provider diagnostic";
        var error = assertThrows(AiException.class, () -> client.answer(request, List.of()));
        assertEquals("AI_CONFIGURATION_ERROR", error.code());
        assertFalse(error.retryable());
        assertFalse(error.getMessage().contains(upstreamBody));
    }

    @Test
    void retriesTransientBusyResponseOnce() {
        busyOnce = true;
        assertEquals("ANSWER", client.answer(request, List.of()).status());
        assertEquals(2, calls.get());
    }

    @Test
    void serverFailureIsRetryable() {
        upstreamStatus = 503;
        var error = assertThrows(AiException.class, () -> client.answer(request, List.of()));
        assertEquals("AI_UNAVAILABLE", error.code());
        assertTrue(error.retryable());
    }

    @Test
    void generalSuggestionsDoNotRequireDestination() {
        var result = new ChatService(repository(null), client)
                .chat(new ChatRequest("Gợi ý nơi đi chơi", List.of(), null));
        assertEquals("ANSWER", result.status());
        assertEquals(1, result.places().size());
        assertEquals("Đồi chè Cầu Đất", result.places().get(0).tenDiaDiem());
    }

    @Test
    void beachSuggestionsCanUseRoomCatalogueWithoutCityOrHistory() {
        DiaDiem beach = new DiaDiem(51, "Bãi Sao Phú Quốc", "Phường An Thới, Thành phố Phú Quốc", 0,
                "Kiên Giang", 3, "Nghỉ dưỡng biển", "Bãi cát trắng và nước biển xanh.", null, null, null, BigDecimal.ZERO);
        upstreamBody = generated("ANSWER", "Bạn có thể tham khảo Bãi Sao Phú Quốc để nghỉ dưỡng bên biển.", List.of(51), "PLACES");
        var result = new ChatService(repository(null), client).chat(new ChatRequest(
                "Gợi ý cho tôi địa điểm để đi du lịch có biển", List.of(), null,
                List.of(repository(null).tim(0, 0, "").get(0), beach)));
        assertEquals("ANSWER", result.status());
        assertEquals("ROOM", result.source());
        assertEquals(List.of(51), result.places().stream().map(DiaDiem::id).toList());
    }

    @Test
    void itineraryWithoutDurationCanAskForNumberOfDays() {
        upstreamBody = generated("NEEDS_INPUT", "Bạn muốn đi mấy ngày?", List.of(), "ITINERARY");
        var result = new ChatService(repository(null), client).chat(new ChatRequest("Lập lịch trình Đà Lạt", List.of(), null));
        assertEquals("NEEDS_INPUT", result.status());
        assertNull(result.itinerary());
        assertTrue(result.places().isEmpty());
        assertNotNull(result.tripSetup());
        assertEquals("Đà Lạt", result.tripSetup().destination());
        assertNull(result.tripSetup().durationDays());
    }

    @Test
    void itineraryRequestSuggestsAllDaysBeforeCreatingWithoutInventingDates() {
        Itinerary proposal = northernProposal();
        upstreamBody = envelope(json.writeValueAsString(Map.of("status", "ANSWER", "reply", "Gợi ý lịch trình",
                "placeIds", List.of(1, 2, 8), "topic", "ITINERARY", "itinerary", proposal)));
        var service = new ChatService(repository(null), client);
        for (String message : List.of("Lên cho tôi 1 lịch trình đi 3 ngày", "Gợi ý lịch trình ba ngày", "Gợi ý lịch trình 3N2Đ")) {
            var result = service.chat(new ChatRequest(message, List.of(), null, northernCatalogue()));
            assertEquals("ANSWER", result.status());
            assertEquals(3, result.itinerary().days().size());
            assertNull(result.itinerary().startDate());
            assertNull(result.itinerary().endDate());
            assertTrue(result.itinerary().days().stream().allMatch(day -> day.date() == null));
            assertEquals("Ninh Bình, Yên Bái, Lào Cai", result.itinerary().destination());
            assertEquals(3, result.places().size());
            assertTrue(result.reply().contains("Tạo lịch trình"));
        }
    }

    private List<DiaDiem> northernCatalogue() {
        return List.of(
                new DiaDiem(1, "Tràng An", "Hoa Lư, Ninh Bình", 0, "Ninh Bình", 1, "Thiên nhiên", "Danh thắng hang động.", null, null, null, null),
                new DiaDiem(2, "Mù Cang Chải", "Mù Cang Chải, Yên Bái", 0, "Yên Bái", 1, "Thiên nhiên", "Ruộng bậc thang.", null, null, null, null),
                new DiaDiem(8, "Fansipan", "Sa Pa, Lào Cai", 0, "Lào Cai", 1, "Thiên nhiên", "Cảnh quan núi rừng.", null, null, null, null));
    }

    private Itinerary northernProposal() {
        return new Itinerary("Miền Bắc", null, null, List.of(
                new Itinerary.Day(null, List.of(new Itinerary.Stop(1, "MORNING", "Tham quan danh thắng hang động."))),
                new Itinerary.Day(null, List.of(new Itinerary.Stop(2, "MORNING", "Ngắm ruộng bậc thang."))),
                new Itinerary.Day(null, List.of(new Itinerary.Stop(8, "MORNING", "Khám phá cảnh quan núi rừng.")))));
    }

    @Test
    void undatedProposalRejectsMissingDaysMixedDatesAndInventedCalendarDates() {
        var proposal = northernProposal();
        for (Itinerary invalid : List.of(
                new Itinerary(proposal.destination(), null, null, proposal.days().subList(0, 2)),
                new Itinerary(proposal.destination(), null, null, List.of(proposal.days().get(0),
                        proposal.days().get(1), proposal.days().get(0))),
                new Itinerary(proposal.destination(), null, null, List.of(new Itinerary.Day("2026-12-05", proposal.days().get(0).stops()),
                        proposal.days().get(1), proposal.days().get(2))),
                new Itinerary(proposal.destination(), "2026-12-05", "2026-12-07", List.of(
                        new Itinerary.Day("2026-12-05", proposal.days().get(0).stops()),
                        new Itinerary.Day("2026-12-06", proposal.days().get(1).stops()),
                        new Itinerary.Day("2026-12-07", proposal.days().get(2).stops()))))) {
            upstreamBody = envelope(json.writeValueAsString(Map.of("status", "ANSWER", "reply", "Lịch trình",
                    "placeIds", List.of(1, 2, 8), "topic", "ITINERARY", "itinerary", invalid)));
            assertThrows(AiException.class, () -> new ChatService(repository(null), client).chat(
                    new ChatRequest("Gợi ý lịch trình 3 ngày", List.of(), null, northernCatalogue())));
        }
    }

    @Test
    void longDurationOpensTripFormAndOrdinarySuggestionsHaveNoCreateAction() {
        var service = new ChatService(repository(null), client);
        var result = service.chat(new ChatRequest("Lên lịch trình 30 ngày", List.of(), null));
        assertNotNull(result.tripSetup());
        assertEquals(30, result.tripSetup().durationDays());
        assertEquals(0, calls.get());
        upstreamBody = generated("ANSWER", "Gợi ý Đồi chè Cầu Đất.", List.of(1), "PLACES");
        assertNull(service.chat(request).tripSetup());
    }

    @Test
    void explicitDestinationWithoutDataDoesNotReturnUnrelatedSuggestions() {
        upstreamBody = generated("NO_MATCH", "Chưa có địa điểm Ninh Bình trong dữ liệu.", List.of(), "PLACES");
        var result = new ChatService(repository(null), client).chat(new ChatRequest("Gợi ý địa điểm Ninh Bình", List.of(), null));
        assertEquals("NO_MATCH", result.status());
        assertTrue(result.places().isEmpty());
    }

    @Test
    void generatedIdsOutsideCatalogueCannotReachAndroid() {
        upstreamBody = generated("ANSWER", "Địa điểm gợi ý.", List.of(999), "PLACES");
        assertEquals("AI_INVALID_RESPONSE", assertThrows(AiException.class,
                () -> new ChatService(repository(null), client).chat(request)).code());
    }

    @Test
    void missingPriceAndFreePriceRemainDistinct() {
        upstreamBody = generated("ANSWER", "Giá vé là 999.000đ", List.of(1), "TICKET_PRICE");
        var missing = new ChatService(repository(null), client).chat(request);
        assertTrue(missing.reply().contains("Chưa có dữ liệu giá vé"));
        assertFalse(missing.reply().contains("999"));
        var free = new ChatService(repository(BigDecimal.ZERO), client).chat(request);
        assertTrue(free.reply().contains("miễn phí"));
    }

    @Test
    void unsupportedMonetaryClaimsAreRejected() {
        upstreamBody = generated("ANSWER", "Chuyến đi chỉ mất 500.000đ.", List.of(1), "PLACES");
        assertThrows(AiException.class, () -> new ChatService(repository(null), client).chat(request));
    }

    @Test
    void missingKeyFailsClearlyWithoutProviderCall() {
        var unconfigured = new GeminiClient(json, "", "test-model", http,
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/"));
        assertEquals("AI_NOT_CONFIGURED", assertThrows(AiException.class,
                () -> unconfigured.answer(request, List.of())).code());
        assertNull(sent.get());
    }

    private DiaDiemRepository repository(BigDecimal price) {
        DiaDiem place = new DiaDiem(1, "Đồi chè Cầu Đất", "Đà Lạt, Lâm Đồng", 2, "Lâm Đồng", 1,
                "Thiên nhiên", "Cảnh quan cao nguyên.", null, null, null, price);
        return new DiaDiemRepository(null) {
            @Override
            public List<DiaDiem> tim(int province, int category, String keyword) { return List.of(place); }
            @Override
            public Optional<DiaDiem> timTheoId(int id) { return id == 1 ? Optional.of(place) : Optional.empty(); }
        };
    }

    @Test
    void createsGroundedItineraryForRequestedDates() {
        Itinerary plan = new Itinerary("Đà Lạt", "2026-12-05", "2026-12-05", List.of(
                new Itinerary.Day("2026-12-05", List.of(new Itinerary.Stop(1, "MORNING", "Tham quan đồi chè.")))));
        upstreamBody = envelope(json.writeValueAsString(Map.of("status", "ANSWER", "reply", "Bản nháp",
                "placeIds", List.of(1), "topic", "ITINERARY", "itinerary", plan)));
        ChatResponse result = new ChatService(repository(null), client).chat(new ChatRequest("Gợi ý lịch trình",
                List.of(), new ChatRequest.Context(null, "Đà Lạt", "2026-12-05", "2026-12-05")));
        assertNotNull(result.itinerary());
        assertEquals(1, result.itinerary().days().get(0).stops().get(0).placeId());
        assertNull(result.places().get(0).giaVe());
    }

    @Test
    void rejectsItineraryWithDateOutsideRequestedRange() {
        Itinerary plan = new Itinerary("Đà Lạt", "2026-12-06", "2026-12-06", List.of(
                new Itinerary.Day("2026-12-06", List.of(new Itinerary.Stop(1, "MORNING", "Tham quan đồi chè.")))));
        upstreamBody = envelope(json.writeValueAsString(Map.of("status", "ANSWER", "reply", "Bản nháp",
                "placeIds", List.of(1), "topic", "ITINERARY", "itinerary", plan)));
        assertThrows(AiException.class, () -> new ChatService(repository(null), client).chat(new ChatRequest(
                "Gợi ý lịch trình", List.of(), new ChatRequest.Context(null, "Đà Lạt", "2026-12-05", "2026-12-05"))));
    }

    @Test
    void rejectsForgedOrRepeatedItineraryStops() {
        for (int forgedId : List.of(1, 999)) {
            Itinerary plan = new Itinerary("Đà Lạt", "2026-12-05", "2026-12-05", List.of(
                    new Itinerary.Day("2026-12-05", List.of(new Itinerary.Stop(1, "MORNING", "Tham quan."),
                            new Itinerary.Stop(forgedId, "AFTERNOON", "Tham quan.")))));
            upstreamBody = envelope(json.writeValueAsString(Map.of("status", "ANSWER", "reply", "Bản nháp",
                    "placeIds", List.of(1), "topic", "ITINERARY", "itinerary", plan)));
            assertThrows(AiException.class, () -> new ChatService(repository(null), client).chat(new ChatRequest(
                    "Gợi ý lịch trình", List.of(), new ChatRequest.Context(null, "Đà Lạt", "2026-12-05", "2026-12-05"))));
        }
    }

    @Test
    void onePlaceCanBeUsedOnDifferentDays() {
        Itinerary plan = new Itinerary("Đồi chè Cầu Đất", "2026-12-05", "2026-12-06", List.of(
                new Itinerary.Day("2026-12-05", List.of(new Itinerary.Stop(1, "MORNING", "Dạo quanh đồi chè."))),
                new Itinerary.Day("2026-12-06", List.of(new Itinerary.Stop(1, "AFTERNOON", "Ngắm cảnh cao nguyên.")))));
        upstreamBody = envelope(json.writeValueAsString(Map.of("status", "ANSWER", "reply", "Lịch trình",
                "placeIds", List.of(1), "topic", "ITINERARY", "itinerary", plan)));
        ChatResponse result = new ChatService(repository(null), client).chat(new ChatRequest("Gợi ý lịch trình",
                List.of(), new ChatRequest.Context(null, "Đồi chè Cầu Đất", "2026-12-05", "2026-12-06")));
        assertEquals("ANSWER", result.status());
        assertEquals(plan, result.itinerary());
        assertEquals(1, result.places().size());
        assertEquals(1, calls.get());
    }

    @Test
    void invalidInputsAndDateRangesNeverCallProvider() {
        var invalid = List.of(
                new ChatRequest("   ", List.of(), null),
                new ChatRequest("a".repeat(2001), List.of(), null),
                new ChatRequest("Tin nhắn", List.of(new ChatRequest.Turn("system", "Nội dung")), null),
                new ChatRequest("Tin nhắn", java.util.Collections.nCopies(11, new ChatRequest.Turn("user", "Tin")), null),
                new ChatRequest("Tin nhắn", List.of(), new ChatRequest.Context(999, null, null, null)),
                new ChatRequest("Tin nhắn", List.of(), new ChatRequest.Context(null, "Đà Lạt", "2026-02-30", "2026-03-01")),
                new ChatRequest("Tin nhắn", List.of(), new ChatRequest.Context(null, "Đà Lạt", "2026-12-06", "2026-12-05")),
                new ChatRequest("Tin nhắn", List.of(), new ChatRequest.Context(null, "Đà Lạt", "2026-12-01", "2026-12-08")));
        for (ChatRequest bad : invalid) {
            assertThrows(IllegalArgumentException.class, () -> new ChatService(repository(null), client).chat(bad));
        }
        assertEquals(0, calls.get());
    }

    @Test
    void unknownItineraryDestinationHasNoMatchesAndDoesNotCallProvider() {
        var result = new ChatService(repository(null), client).chat(new ChatRequest("Gợi ý lịch trình", List.of(),
                new ChatRequest.Context(null, "Ninh Bình", "2026-12-05", "2026-12-05")));
        assertEquals("NO_MATCH", result.status());
        assertTrue(result.places().isEmpty());
        assertNull(result.itinerary());
        assertEquals(0, calls.get());
    }

    @Test
    void rejectsItineraryWithInventedCostInvalidPeriodOrWrongDestination() {
        for (Itinerary plan : List.of(
                new Itinerary("Đà Lạt", "2026-12-05", "2026-12-05", List.of(new Itinerary.Day("2026-12-05",
                        List.of(new Itinerary.Stop(1, "MORNING", "Vé chỉ 100.000đ."))))),
                new Itinerary("Đà Lạt", "2026-12-05", "2026-12-05", List.of(new Itinerary.Day("2026-12-05",
                        List.of(new Itinerary.Stop(1, "NOON", "Tham quan."))))),
                new Itinerary("Phú Quốc", "2026-12-05", "2026-12-05", List.of(new Itinerary.Day("2026-12-05",
                        List.of(new Itinerary.Stop(1, "MORNING", "Tham quan."))))))) {
            upstreamBody = envelope(json.writeValueAsString(Map.of("status", "ANSWER", "reply", "Bản nháp",
                    "placeIds", List.of(1), "topic", "ITINERARY", "itinerary", plan)));
            assertThrows(AiException.class, () -> new ChatService(repository(null), client).chat(new ChatRequest(
                    "Gợi ý lịch trình Đà Lạt", List.of(), new ChatRequest.Context(null, "Đà Lạt", "2026-12-05", "2026-12-05"))));
        }
    }

    @Test
    void incompleteItineraryAndFractionalStopIdentityAreRejected() {
        for (String plan : List.of("null", "{\"destination\":\"Đà Lạt\",\"startDate\":\"2026-12-05\","
                + "\"endDate\":\"2026-12-05\",\"days\":[{\"date\":\"2026-12-05\",\"stops\":["
                + "{\"placeId\":1.5,\"period\":\"MORNING\",\"note\":\"Tham quan.\"}]}]}")) {
            upstreamBody = envelope("{\"status\":\"ANSWER\",\"reply\":\"Bản nháp\",\"placeIds\":[1],"
                    + "\"topic\":\"ITINERARY\",\"itinerary\":" + plan + "}");
            assertThrows(AiException.class, () -> new ChatService(repository(null), client).chat(request));
        }
    }

    @Test
    void rateLimitWithMissingOrMalformedHeaderUsesSafeDefault() {
        upstreamStatus = 429;
        upstreamRetryAfter = "tomorrow";
        var error = assertThrows(AiException.class, () -> client.answer(request, List.of()));
        assertEquals(30, error.retryAfterSeconds());
        upstreamRetryAfter = "999999";
        error = assertThrows(AiException.class, () -> client.answer(request, List.of()));
        assertEquals(3600, error.retryAfterSeconds());
    }

    @Test
    void providerTimeoutReturns504WithinRequestDeadline() {
        providerDelayMillis = 1200;
        client = new GeminiClient(json, "test-key", "test-model", http,
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/"),
                false, java.time.Duration.ofMillis(400));
        var error = assertTimeoutPreemptively(java.time.Duration.ofSeconds(3), () ->
                assertThrows(AiException.class, () -> client.answer(request, List.of())));
        assertEquals("AI_TIMEOUT", error.code());
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, error.status());
        assertTrue(error.retryable());
        assertEquals(1, calls.get());
    }

    @Test
    void ambiguousFollowUpWithMultiplePlacesAsksForSelectionWithoutCallingProvider() {
        DiaDiem first = repository(null).tim(0, 0, "").get(0);
        DiaDiem second = new DiaDiem(3, "Thác Datanla", "Đà Lạt, Lâm Đồng", 2, "Lâm Đồng", 1,
                "Thiên nhiên", "Thác nước.", null, null, null, null);
        DiaDiemRepository catalogue = new DiaDiemRepository(null) {
            @Override public List<DiaDiem> tim(int province, int category, String keyword) { return List.of(first, second); }
            @Override public Optional<DiaDiem> timTheoId(int id) {
                return id == 1 ? Optional.of(first) : id == 3 ? Optional.of(second) : Optional.empty();
            }
        };
        var history = List.of(new ChatRequest.Turn("user", "Gợi ý Đà Lạt"), new ChatRequest.Turn("assistant",
                "Bạn có thể ghé Đồi chè Cầu Đất và Thác Datanla."));
        ChatService service = new ChatService(catalogue, client);
        var result = service.chat(new ChatRequest("Ở đó có gì?", history, null));
        assertEquals("NEEDS_INPUT", result.status());
        assertTrue(result.places().isEmpty());
        assertEquals(0, calls.get());
        assertEquals("ANSWER", service.chat(new ChatRequest("Ở đó có gì?", history,
                new ChatRequest.Context(1, null, null, null))).status());
        assertEquals(1, calls.get());
        assertEquals("ANSWER", service.chat(new ChatRequest("Ở đó, Đồi chè Cầu Đất có gì?", history, null)).status());
        assertEquals(2, calls.get());
    }

    private String generated(String status, String reply, List<Integer> ids, String topic) {
        return envelope(json.writeValueAsString(Map.of("status", status, "reply", reply, "placeIds", ids, "topic", topic)));
    }

    @Test
    void deviceCatalogueKeepsRoomIdentityAndPriceSeparateFromBackend() {
        DiaDiem local = new DiaDiem(1, "Tràng An", "Huyện Hoa Lư, Tỉnh Ninh Bình", 0, "Tỉnh Ninh Bình", 1,
                "Di tích", "Danh thắng.", 20.25, 105.97, null, new BigDecimal("250000"));
        upstreamBody = generated("ANSWER", "Gợi ý Tràng An.", List.of(1), "PLACES");
        ChatService service = new ChatService(repository(null), client);
        var result = service.chat(new ChatRequest("Gợi ý Ninh Bình", List.of(), null, List.of(local)));
        assertEquals("ROOM", result.source());
        assertEquals("Tràng An", result.places().get(0).tenDiaDiem());
        upstreamBody = generated("ANSWER", "Giá vé.", List.of(1), "TICKET_PRICE");
        result = service.chat(new ChatRequest("Giá vé ở đó?", List.of(), new ChatRequest.Context(1, null, null, null), List.of(local)));
        assertTrue(result.reply().contains("250000"));
        assertFalse(result.reply().contains("Cầu Đất"));
    }

    @Test
    void emptyDeviceCatalogueNeverFallsBackToDemoData() {
        var result = new ChatService(repository(null), client).chat(new ChatRequest("Đà Lạt", List.of(), null, List.of()));
        assertEquals("NO_MATCH", result.status());
        assertEquals("ROOM", result.source());
        assertEquals(0, calls.get());
    }

    @Test
    void roomAddressRecognizesCityPrefixAndRejectsWrongSourceId() {
        DiaDiem local = new DiaDiem(90, "Hồ Xuân Hương", "Thành phố Đà Lạt, Tỉnh Lâm Đồng", 0, "Tỉnh Lâm Đồng", 1,
                "Thiên nhiên", "Cảnh quan.", null, null, null, BigDecimal.ZERO);
        upstreamBody = generated("ANSWER", "Gợi ý Hồ Xuân Hương.", List.of(90), "PLACES");
        ChatService service = new ChatService(repository(null), client);
        assertEquals("ANSWER", service.chat(new ChatRequest("Da Lat co gi?", List.of(), null, List.of(local))).status());
        upstreamBody = generated("ANSWER", "Gợi ý.", List.of(1), "PLACES");
        assertThrows(AiException.class, () -> service.chat(new ChatRequest("Đà Lạt", List.of(), null, List.of(local))));
    }

    private String envelope(String text) {
        return json.writeValueAsString(Map.of("candidates", List.of(Map.of("finishReason", "STOP",
                "content", Map.of("parts", List.of(Map.of("text", text)))))));
    }
}
