package ai.cekat.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ai.cekat.events.error.ApiException;
import ai.cekat.events.error.ContractException;
import ai.cekat.events.error.ResponseDecodeException;
import ai.cekat.events.error.TransportException;
import ai.cekat.events.error.ValidationException;
import ai.cekat.events.internal.Json;
import ai.cekat.events.support.FakeTransport;
import ai.cekat.events.transport.TransportFailureException;
import ai.cekat.events.transport.TransportRequest;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CekatClientTest {
    private static final String TOKEN = "token-that-must-not-leak";

    private final List<Long> sleeps = new ArrayList<>();
    private final List<Long> bounds = new ArrayList<>();

    private CekatClient client(FakeTransport transport) {
        return client(transport, CekatClientOptions.builder());
    }

    private CekatClient client(FakeTransport transport, CekatClientOptions.Builder builder) {
        return new CekatClient(TOKEN, builder.baseUrl("https://ingest.example.test/").transport(transport)
                .sleeper(duration -> sleeps.add(duration.toMillis())).jitter(bound -> {
                    bounds.add(bound);
                    return 0;
                }).build());
    }

    private static Event event() {
        return Event.builder().email("ada@example.test").build();
    }

    private static Map<?, ?> payload(FakeTransport transport, int index) {
        return (Map<?, ?>) Json.parse(transport.body(index));
    }

    @Test
    void postsFixedEndpointWithHeaders() throws Exception {
        FakeTransport transport = new FakeTransport();
        Acknowledgement ack = client(transport).userLogin(event());
        assertEquals("accepted", ack.message());
        TransportRequest request = transport.requests().get(0);
        assertEquals("https://ingest.example.test/api/v2/events/ingest", request.uri().toString());
        assertEquals("Bearer " + TOKEN, request.headers().get("Authorization"));
        assertEquals("application/json", request.headers().get("Content-Type"));
        assertEquals("cekat-event-sdk-java/" + CekatClient.VERSION + " java/" + Runtime.version().feature(), request.headers().get("User-Agent"));
        assertEquals(Duration.ofSeconds(3), request.timeout());
        assertFalse(payload(transport, 0).containsKey("business_id"));
        assertFalse(client(transport).toString().contains(TOKEN));
    }

    private static Order order() {
        return Order.builder().orderId("ord-1").amount(125.75).currency("IDR").build();
    }

    @Test
    void mapsOperationsToKeysWithTypedPropertiesAndNoEventIdOrIsCommon() throws Exception {
        FakeTransport transport = new FakeTransport();
        CekatClient client = client(transport);
        Event event = Event.builder().email("ada@example.test").property("outlet", "A-1").build();
        Subscription subscription = Subscription.builder().subscriptionId("sub-1").planId("pro").build();
        client.userRegistration(event);
        client.userLogin(event);
        client.formSubmitted(event);
        client.orders().created(order(), event);
        client.orders().paid(order(), event);
        client.orders().canceled(Order.builder().orderId("ord-1").amount(5).build(), event);
        client.orders().refunded(Order.builder().orderId("ord-1").amount(125.75).currency("IDR").refundId("rf-1").build(), event);
        client.subscriptions().started(subscription, event);
        client.subscriptions().changed(subscription, event);
        client.subscriptions().canceled(Subscription.builder().subscriptionId("sub-1").build(), event);
        client.customEvent("webinar_joined", event);
        List<List<Object>> summary = new ArrayList<>();
        for (int index = 0; index < 11; index++) {
            Map<?, ?> payload = payload(transport, index);
            assertFalse(payload.containsKey("event_id"));
            assertFalse(payload.containsKey("is_common"));
            summary.add(List.of(payload.get("event_key"), Json.write(payload.get("properties"))));
        }
        String typed = "\"order_id\":\"ord-1\",\"currency\":\"IDR\",\"amount\":125.75";
        assertEquals(List.of(
                List.of("user_registration", "{\"outlet\":\"A-1\"}"),
                List.of("user_login", "{\"outlet\":\"A-1\"}"),
                List.of("form_submitted", "{\"outlet\":\"A-1\"}"),
                List.of("order_created", "{\"outlet\":\"A-1\"," + typed + "}"),
                List.of("order_paid", "{\"outlet\":\"A-1\"," + typed + "}"),
                List.of("order_canceled", "{\"outlet\":\"A-1\",\"order_id\":\"ord-1\"}"),
                List.of("order_refunded", "{\"outlet\":\"A-1\",\"order_id\":\"ord-1\",\"currency\":\"IDR\",\"refund_id\":\"rf-1\",\"amount\":125.75}"),
                List.of("subscription_started", "{\"outlet\":\"A-1\",\"subscription_id\":\"sub-1\",\"plan_id\":\"pro\",\"is_trial\":false}"),
                List.of("subscription_changed", "{\"outlet\":\"A-1\",\"subscription_id\":\"sub-1\",\"plan_id\":\"pro\"}"),
                List.of("subscription_canceled", "{\"outlet\":\"A-1\",\"subscription_id\":\"sub-1\"}"),
                List.of("webinar_joined", "{\"outlet\":\"A-1\"}")), summary);
    }

    @Test
    void sendsItemsUtcDatesAndAFreeOrderAmount() throws Exception {
        FakeTransport transport = new FakeTransport();
        client(transport).orders().paid(Order.builder().orderId("INV-1").amount(0).currency("IDR").couponCode("FREE100").discountAmount(0)
                .orderNumber(" ").paymentDueAt(OffsetDateTime.parse("2026-12-20T10:00:00+07:00").toInstant())
                .items(List.of(Item.builder().productId("SKU-1").name("Kelas").quantity(2).price(new BigDecimal("50000")).variant("Pro").build()))
                .build(), event());
        assertEquals("{\"order_id\":\"INV-1\",\"currency\":\"IDR\",\"coupon_code\":\"FREE100\",\"payment_due_at\":\"2026-12-20T03:00:00.000Z\","
                + "\"amount\":0,\"items\":[{\"product_id\":\"SKU-1\",\"name\":\"Kelas\",\"quantity\":2,\"price\":50000,\"variant\":\"Pro\"}]}",
                Json.write(payload(transport, 0).get("properties")));
    }

    @Test
    void rejectsMissingRequiredFieldsInvalidValuesAndConflictsBeforeAnyRequest() {
        FakeTransport transport = new FakeTransport();
        Orders orders = client(transport).orders();
        Subscriptions subscriptions = client(transport).subscriptions();
        assertMessage("order_paid requires order_id", () -> orders.paid(Order.builder().amount(1).currency("IDR").build(), event()));
        assertMessage("order_paid requires amount", () -> orders.paid(Order.builder().orderId("o").currency("IDR").build(), event()));
        assertMessage("order_created requires currency", () -> orders.created(Order.builder().orderId("o").amount(1).currency(" ").build(), event()));
        assertMessage("order_refunded requires refund_id", () -> orders.refunded(order(), event()));
        assertMessage("subscription_started requires plan or plan_id",
                () -> subscriptions.started(Subscription.builder().subscriptionId("s").build(), event()));
        assertMessage("order.amount", () -> orders.paid(Order.builder().orderId("o").amount(Double.NaN).currency("IDR").build(), event()));
        assertMessage("order.items[0].quantity", () -> orders.paid(Order.builder().orderId("o").amount(1).currency("IDR")
                .items(List.of(Item.builder().productId("p").name("n").quantity(Double.POSITIVE_INFINITY).price(1).build())).build(), event()));
        assertMessage("\"amount\"", () -> orders.paid(order(), event().toBuilder().property("amount", 2).build()));
        assertMessage("order must not be null", () -> orders.paid(null, event()));
        assertMessage("event must not be null", () -> orders.paid(order(), null));
        assertThrows(ValidationException.class, () -> orders.paid(order(), Event.builder().build()));
        assertTrue(transport.requests().isEmpty());
    }

    @Test
    void mapsContractViolationsAndV2Acknowledgements() throws Exception {
        String violation = "{\"success\":false,\"error\":\"order_paid violates its contract: 1 invalid property\",\"code\":\"contract_violation\","
                + "\"errors\":[{\"code\":\"missing_required\",\"property\":\"order_id\",\"message\":\"order_id is required\"},{\"code\":1}]}";
        String duplicate = "{\"success\":true,\"data\":{\"success\":true,\"message\":\"dup\",\"event_key\":\"order_paid\",\"validated_properties\":[],"
                + "\"event_id\":\"evt-1\",\"duplicate\":true,\"contract_version\":1,"
                + "\"warnings\":[{\"code\":\"missing_recommended\",\"property\":\"items\",\"message\":\"items is recommended\"}]}}";
        FakeTransport transport = new FakeTransport().enqueue(FakeTransport.response(422, violation), FakeTransport.response(202, duplicate),
                FakeTransport.response(202, "{"));
        CekatClient client = client(transport);
        ContractException error = assertThrows(ContractException.class, () -> client.orders().paid(order(), event()));
        assertEquals(422, error.statusCode());
        assertEquals("contract_violation", error.serverCode().orElseThrow());
        assertEquals(List.of(new Issue("missing_required", "order_id", null, null, null, "order_id is required")), error.errors());
        assertEquals(1, error.attempts());
        Acknowledgement ack = client.orders().paid(order(), event());
        assertEquals("evt-1", ack.eventId().orElseThrow());
        assertTrue(ack.duplicate());
        assertEquals(1, ack.contractVersion().getAsInt());
        assertEquals(List.of(new Issue("missing_recommended", "items", null, null, null, "items is recommended")), ack.warnings());
        ResponseDecodeException decode = assertThrows(ResponseDecodeException.class, () -> client.orders().paid(order(), event()));
        assertEquals(202, decode.statusCode());
    }

    private static void assertMessage(String message, org.junit.jupiter.api.function.Executable executable) {
        ValidationException error = assertThrows(ValidationException.class, executable);
        assertTrue(error.getMessage().contains(message), error.getMessage());
    }

    @Test
    void validatesBeforeAnyRequest() {
        FakeTransport transport = new FakeTransport();
        CekatClient client = client(transport);
        assertThrows(ValidationException.class, () -> client.userLogin(Event.builder().contactName("Ada").build()));
        assertThrows(ValidationException.class, () -> client.customEvent(" ", event()));
        assertTrue(transport.requests().isEmpty());
    }

    @Test
    void usesScopedVisitorWithExplicitPrecedence() throws Exception {
        FakeTransport transport = new FakeTransport();
        CekatClient client = client(transport);
        try (VisitorContext.Scope ignored = VisitorContext.open(" scoped ")) {
            client.userLogin(event());
            client.userLogin(event().toBuilder().visitorId(" explicit ").build());
            client.userLogin(event().toBuilder().visitorId(" ").build());
        }
        client.userLogin(event());
        List<Object> visitors = new ArrayList<>();
        for (int index = 0; index < 4; index++) {
            visitors.add(payload(transport, index).get("visitor_id"));
        }
        assertEquals(java.util.Arrays.asList("scoped", "explicit", "scoped", null), visitors);
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 500, 502, 503, 504})
    void retriesTransientStatusWithIdenticalBody(int status) throws Exception {
        FakeTransport transport = new FakeTransport().enqueue(FakeTransport.response(status, "transient"), FakeTransport.response(200, FakeTransport.SUCCESS));
        client(transport).orders().paid(order(), event());
        assertEquals(2, transport.requests().size());
        assertEquals(transport.body(0), transport.body(1));
    }

    @Test
    void doesNotRetryPermanentStatuses() {
        for (int status : List.of(400, 401, 404, 409, 501)) {
            FakeTransport transport = new FakeTransport().enqueue(FakeTransport.response(status, "{\"success\":false,\"error\":\"permanent\"}"));
            ApiException error = assertThrows(ApiException.class, () -> client(transport).userLogin(event()));
            assertEquals(status, error.statusCode());
            assertEquals(1, error.attempts());
            assertEquals(1, transport.requests().size());
        }
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void exhaustsRetriesWithCappedExponentialBounds() {
        FakeTransport transport = new FakeTransport();
        for (int index = 0; index < 7; index++) {
            transport.enqueue(FakeTransport.response(500, "{\"success\":false,\"error\":\"temporary\"}"));
        }
        ApiException error = assertThrows(ApiException.class, () -> client(transport, CekatClientOptions.builder().retryCount(6)).userLogin(event()));
        assertEquals(7, error.attempts());
        assertEquals(List.of(100L, 200L, 400L, 800L, 1000L, 1000L), bounds);
    }

    @Test
    void transportFailuresRetryThenReportUnknownOutcome() {
        FakeTransport transport = new FakeTransport().enqueue(new TransportFailureException("java.net.ConnectException: reset"),
                FakeTransport.response(503, ""), new TransportFailureException("java.net.http.HttpTimeoutException: final"));
        TransportException error = assertThrows(TransportException.class, () -> client(transport).userLogin(event()));
        assertEquals(3, error.attempts());
        assertTrue(error.deliveryOutcomeUnknown());
        assertInstanceOf(TransportFailureException.class, error.getCause());
        assertFalse((error.getMessage() + error.getCause().getMessage()).contains(TOKEN));
    }

    @Test
    void retryAfterRaisesDelayAndStopsBeyondFiveSeconds() throws Exception {
        FakeTransport transport = new FakeTransport().enqueue(
                FakeTransport.response(429, "slow", Map.of("retry-after", List.of("2")), null),
                FakeTransport.response(503, "slow", Map.of("Retry-After", List.of("soon")), null),
                FakeTransport.response(200, FakeTransport.SUCCESS));
        client(transport).userLogin(event());
        assertEquals(List.of(2000L, 0L), sleeps);

        FakeTransport capped = new FakeTransport().enqueue(FakeTransport.response(503, "maintenance", Map.of("Retry-After", List.of("6")), null));
        ApiException error = assertThrows(ApiException.class, () -> client(capped).userLogin(event()));
        assertEquals(503, error.statusCode());
        assertEquals(1, error.attempts());
        assertEquals("Service Unavailable", error.getMessage());
    }

    @Test
    void interruptedSuccessBodyIsNeverRetriedButRetryableStatusIs() throws Exception {
        RuntimeException reset = new RuntimeException("reset");
        FakeTransport accepted = new FakeTransport().enqueue(FakeTransport.response(200, "{\"success\":tr", Map.of(), reset));
        ResponseDecodeException error = assertThrows(ResponseDecodeException.class, () -> client(accepted).userLogin(event()));
        assertEquals(1, error.attempts());
        assertEquals(1, accepted.requests().size());

        FakeTransport retryable = new FakeTransport().enqueue(FakeTransport.response(500, "", Map.of(), reset),
                FakeTransport.response(200, FakeTransport.SUCCESS));
        client(retryable).userLogin(event());
        assertEquals(2, retryable.requests().size());
    }

    @Test
    void interruptionIsNeverRetriedOrWrapped() {
        FakeTransport transport = new FakeTransport();
        Thread.currentThread().interrupt();
        assertThrows(InterruptedException.class, () -> client(transport).userLogin(event()));
        assertTrue(transport.requests().isEmpty());

        FakeTransport interrupting = new FakeTransport().enqueue(new InterruptedException("stop"));
        assertThrows(InterruptedException.class, () -> client(interrupting).userLogin(event()));
        assertEquals(1, interrupting.requests().size());

        FakeTransport backoff = new FakeTransport().enqueue(FakeTransport.response(500, ""));
        CekatClient client = new CekatClient(TOKEN, CekatClientOptions.builder().transport(backoff)
                .sleeper(duration -> {
                    throw new InterruptedException("stop during backoff");
                }).build());
        assertThrows(InterruptedException.class, () -> client.userLogin(event()));
        assertEquals(1, backoff.requests().size());
    }
}
