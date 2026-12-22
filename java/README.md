# Cekat Java Event SDK

Submit identity-bearing Cekat events from Java backends and automatically attach the browser visitor ID (from the `X-Cekat-Visitor-ID` header or `_cekat_visitor_id` cookie) of the request being handled.

Requires Java 17 or newer. Artifacts (group `ai.cekat`, version `1.0.0`):

| Artifact | Contents | Dependencies |
| --- | --- | --- |
| `cekat-event-sdk-core` | `CekatClient`, events, errors, `VisitorContext` | none (JDK `java.net.http` only) |
| `cekat-event-sdk-jakarta-servlet` | `CekatVisitorFilter` for Jakarta Servlet 6 containers (Tomcat 10.1/11, Jetty 12, Undertow) | core; Servlet API `provided` |
| `cekat-event-sdk-spring-boot` | Auto-configuration for Spring Boot 4.0 and 4.1 | core, servlet; your Spring Boot version |

```xml
<dependency>
  <groupId>ai.cekat</groupId>
  <artifactId>cekat-event-sdk-spring-boot</artifactId>
  <version>1.0.0</version>
</dependency>
```

The core has no runtime dependencies, so it never conflicts with your Jackson or HTTP client versions.

## Submit events

Construct one client and reuse it; it is thread-safe. Only the access token is required, and it belongs in server-side configuration only.

```java
CekatClient client = new CekatClient(System.getenv("CEKAT_ACCESS_TOKEN"));

Event event = Event.builder()
        .email("ada@example.com")
        .contactName("Ada Lovelace")
        .build();

try {
    client.userRegistration(event);
    client.userLogin(Event.builder().phoneNumber("+628123456789").build());
    client.formSubmitted(event.toBuilder().property("form_id", "contact").build());
    Acknowledgement acknowledgement = client.customEvent("wishlist_updated", event);
    System.out.println(acknowledgement.eventKey());
} catch (InterruptedException interrupted) {
    Thread.currentThread().interrupt();
    throw new IllegalStateException("event submission interrupted", interrupted);
}
```

`customEvent(eventKey, event)` sends an event of a definition you created in Cekat.

Events are sent to `https://t.cekat.ai/api/v2/events/ingest`. An `Acknowledgement` means Cekat accepted the event for asynchronous processing. It does not confirm durable storage, identity resolution, delivery completion, or analytics availability.

At least one of `email` or `phoneNumber` must be nonblank; identity strings are sent unchanged. Property values may be `null`, `Boolean`, `String`, finite numbers (`Byte`, `Short`, `Integer`, `Long`, `Float`, `Double`, `BigInteger`, `BigDecimal`), `List`s, and `Map`s with `String` keys. Integers must be within ±9,007,199,254,740,991. Other objects (including `Instant` — format it first), arrays, cycles, and non-`String` keys throw `ValidationException` before any request.

### Orders and subscriptions

Order and subscription events have a typed contract that Cekat checks. Send one event per real-world fact:

| Situation | Call |
| --- | --- |
| Order placed, paid later (transfer, VA, COD) | `orders().created`, then `orders().paid` |
| Order paid at checkout | `orders().paid` |
| Unpaid order expires or is cancelled | `orders().canceled` |
| Full or partial refund | `orders().refunded` (one per refund, with its own `refundId`) |
| Subscription paid at signup | `orders().paid` with `purchaseType(PurchaseType.SUBSCRIPTION_NEW)`, `subscriptionId`, `billingInterval` |
| Renewal charge | `orders().paid` with `PurchaseType.SUBSCRIPTION_RENEWAL` and a new `orderId` |
| Free trial starts (nothing paid) | `subscriptions().started` with `isTrial(true)` |
| Plan upgrade or downgrade | `subscriptions().changed`; a proration charge is `orders().paid` with `PurchaseType.SUBSCRIPTION_CHANGE` |
| Subscription cancelled | `subscriptions().canceled` (`endsAt` for cancel at period end) |
| Credit top-up | `orders().paid` with `PurchaseType.TOP_UP`; credits as `Item.quantity` |
| Free order (100% coupon) | `orders().paid` with `amount(0)` |

```java
Acknowledgement ack = client.orders().paid(Order.builder()
        .orderId("INV-10977").amount(new BigDecimal("2235000")).currency("IDR")
        .purchaseType(PurchaseType.ONE_TIME).salesChannel(SalesChannel.WEBSITE).paymentMethod(PaymentMethod.QRIS)
        .discountAmount(100000).shippingAmount(15000)
        .items(List.of(
                Item.builder().productId("SKU-01").name("Kelas Bisnis Online").quantity(1).price(1110000).build(),
                Item.builder().productId("SKU-07").name("Template Pack").variant("Pro").quantity(2).price(605000).build()))
        .build(), Event.builder().email("maya.p@example.com").occurredAt(paidAt).property("outlet_name", "Jakarta").build());

client.subscriptions().started(Subscription.builder()
        .subscriptionId("SUB-3400").planId("pro-monthly").isTrial(true).trialEndsAt(trialEndsAt)
        .build(), Event.builder().email("maya.p@example.com").build());
```

Amounts are any `Number` in major units (`150000` for Rp150.000, `new BigDecimal("12.50")` for $12.50); dates are `Instant`s, sent in UTC. `amount` is required on `orders().created`, `orders().paid` and `orders().refunded`, so `0` records a free order rather than a forgotten amount. The SDK checks only that required fields are present (`orderId`, `amount` and `currency`; `refundId` on refunds; `subscriptionId` and `plan` or `planId` on subscription starts and changes) and that numbers are finite. Cekat checks everything else and rejects with a `ContractException` listing every invalid property. The constants (`PurchaseType`, `SalesChannel`, `PaymentMethod`, `BillingInterval`) are provided, but any string is accepted. The event's properties must not repeat a typed field; your own extra properties are stored as sent.

Cekat derives the event ID of these events from `orderId`, `refundId` or `subscriptionId`, so sending the same order twice, or a retry after a lost response, returns an acknowledgement with `duplicate()` true and is stored once. `eventId()` is that ID; `warnings()` lists remarks such as a missing recommended field.

## Event IDs and timestamps

Every event carries an `occurred_at` timestamp: `occurredAt` (an `Instant`), or the time of the call. It is fixed before the first attempt and reused by every retry. Cekat accepts it within the last 24 hours and up to 1 hour ahead. The SDK sends no `event_id`: Cekat assigns it and returns it as `eventId()` on the acknowledgement. Upgrading from 0.x? See [migrating to 1.0](../docs/migration-1.0.md).

## Request visitor context

Install the integration at the request boundary. While a request is handled, event calls on that thread attach its visitor ID automatically. A nonblank explicit `visitorId` on the event takes precedence; a blank one falls back to the request. Visitor IDs are untrusted correlation data: never use them for authentication or authorization.

### Spring Boot

Adding `cekat-event-sdk-spring-boot` registers the visitor filter automatically, and creates a `CekatClient` bean when the access token is set:

```properties
cekat.access-token=${CEKAT_ACCESS_TOKEN}
cekat.base-url=https://t.cekat.ai
cekat.timeout=3s
cekat.retry-count=2
```

```java
@RestController
class OrdersController {
    private final CekatClient cekat;

    OrdersController(CekatClient cekat) {
        this.cekat = cekat;
    }

    @PostMapping("/orders/{id}/paid")
    void paid(@PathVariable("id") String id) throws InterruptedException {
        cekat.orders().paid(Order.builder().orderId(id).amount(new BigDecimal("125000")).currency("IDR").build(),
                Event.builder().email("buyer@example.com").build());
    }
}
```

Without `cekat.access-token` no client bean is created (a blank value fails startup). Define your own `CekatClient` bean to customize it; set `cekat.visitor-filter-enabled=false` to register the filter yourself.

### Jakarta Servlet

```java
FilterRegistration.Dynamic filter = servletContext.addFilter("cekatVisitorFilter", new CekatVisitorFilter());
filter.setAsyncSupported(true);
filter.addMappingForUrlPatterns(EnumSet.of(DispatcherType.REQUEST, DispatcherType.ASYNC, DispatcherType.ERROR), false, "/*");
```

The filter resolves the visitor once per request and stores it in the request attribute `CekatServletRequest.VISITOR_ID_ATTRIBUTE`, which survives async redispatch and is removed when the request completes, errors, or times out. The thread scope exists only while a dispatch is executing and is always closed when it returns. `CekatServletRequest.visitorId(request)` reads the value from any code that has the request.

### Other frameworks and explicit scopes

```java
try (VisitorContext.Scope scope = VisitorContext.open(visitorId)) {
    client.userLogin(event);
}
```

`VisitorContext.open(VisitorRequest)` resolves the header and cookie from any request abstraction.

### Threads and background work

The visitor scope is thread-local and does not propagate into executor tasks, `CompletableFuture`s, `@Async` methods, or virtual threads you start. Capture the visitor ID while handling the request and pass it explicitly:

```java
String visitorId = VisitorContext.currentVisitorId().orElse(null);
executor.submit(() -> {
    try {
        client.userLogin(Event.builder().email(email).visitorId(visitorId).build());
    } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
    } catch (CekatException failure) {
        log.warn("Cekat user_login failed", failure);
    }
});
```

Submitting from a background executor also keeps tracking off the request's critical path. Jobs that run later need only the contact's email or phone number.

## Stripe metadata composition

Use the helper with the merchant's Stripe client; it does not create a Stripe request or send a Cekat event.

```java
import ai.cekat.events.stripe.StripeMetadata;

Map<String, String> metadata = StripeMetadata.mergeMetadata(merchantMetadata, StripeMetadata.fromCurrentVisitor().get("cekat_" + "visitor_id"));
// paymentIntentParams.putMetadata(metadata);
// checkoutSessionParams.putMetadata(metadata); // and payment-mode PaymentIntent metadata
```

Only a trimmed 1–128 character `[A-Za-z0-9_-]` visitor becomes the Stripe visitor metadata entry. Merge returns a new immutable map, preserving merchant keys and leaving invalid or absent visitor input unchanged.

## Errors, interruption, and retries

All SDK exceptions extend the unchecked `CekatException`, which exposes `attempts()` and `deliveryOutcomeUnknown()`:

| Exception | Meaning |
| --- | --- |
| `ValidationException` | Invalid configuration or event input; nothing was sent. |
| `AuthenticationException` | HTTP 401. Extends `ApiException`. |
| `EventDefinitionNotFoundException` | HTTP 404. Extends `ApiException`. |
| `ContractException` | HTTP 422: the event breaks its contract and nothing was stored. `errors()` lists every invalid property as an `Issue`. Extends `ApiException`. |
| `ApiException` | Any other non-2xx response: `statusCode()`, `serverCode()`, bounded `rawBody()`. |
| `ResponseDecodeException` | A 2xx response whose body was invalid, over 65,536 bytes, or unreadable. The event was received. |
| `TransportException` | No response after all attempts. `deliveryOutcomeUnknown()` is `true`: Cekat may have received it. |

Event methods declare `InterruptedException`: interrupting the calling thread stops a request or a retry delay immediately, without retrying or wrapping. Restore the interrupt flag when you catch it.

Transport failures, per-attempt timeouts, and HTTP 429, 500, 502, 503, and 504 are retried, up to `retryCount` retries (default 2). Delays use capped exponential full jitter (up to 100ms, 200ms, 400ms, 800ms, then 1s). A valid `Retry-After` header raises the delay to the server's value; above 5 seconds the SDK throws immediately instead of blocking. Other statuses, including 400, 401, 404, and 422, are not retried, and a received 2xx is never retried. Order and subscription retries are deduplicated by Cekat; other events may be duplicated when an attempt's outcome was unknown.

## Configuration

```java
CekatClient client = new CekatClient(token, CekatClientOptions.builder()
        .baseUrl("https://t.cekat.ai")
        .timeout(Duration.ofSeconds(3))
        .retryCount(2)
        .build());
```

`baseUrl` must be an absolute HTTP(S) origin without credentials, path, query, or fragment. `timeout` covers connecting, sending, the response headers, and the body of each attempt. Requests send `User-Agent: cekat-event-sdk-java/<version>`. The default transport never follows redirects and reads at most 65,537 response bytes; `transport(HttpTransport)` accepts `new JdkHttpTransport(yourHttpClient)` or your own implementation.

## Development

```sh
./mvnw verify                                    # tests; Checkstyle and SpotBugs also run on JDK 21+
./mvnw verify -Dspring-boot.version=4.0.11        # test the Spring module against another Boot line
./scripts/package --version 1.0.0 --output /absolute/empty-directory
```

`scripts/package` runs the full build and writes the parent POM plus each module's POM, jar, sources jar, and Javadoc jar in Maven repository layout with a SHA-256 `manifest.json`. It never deploys, signs, tags, or pushes. Releases run from the repository's `release-java.yml` workflow when a `java/vX.Y.Z` tag is pushed: it signs and uploads those artifacts to the Sonatype Portal and stops at `VALIDATED`, leaving the final Publish to a release owner. See the root release checklist. `scripts/conformance` runs the shared conformance fixtures, including the three caller-cancellation cases; see `conformance/README.md`.
