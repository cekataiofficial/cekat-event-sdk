# Cekat .NET Event SDK

Send identity-bearing events from .NET backends to Cekat and connect them to the browser visitor that triggered the request.

| Package | Use it for |
| --- | --- |
| `Cekat.EventSdk` | The client. No dependencies beyond the .NET base library. |
| `Cekat.EventSdk.AspNetCore` | ASP.NET Core visitor middleware and `AddCekatEventSdk` registration. |
| `Cekat.EventSdk.AzureFunctions` | Azure Functions isolated worker middleware and registration. |

All packages target `net10.0` and run on .NET 10 and later. The packages are ordinary .NET assemblies, so F# and VB.NET applications can use them too.

```sh
dotnet add package Cekat.EventSdk.AspNetCore     # or Cekat.EventSdk / Cekat.EventSdk.AzureFunctions
```

Keep the access token on the server. Never ship it to browser or mobile code.

## Submit events

Create one `CekatClient` per application and reuse it; it is thread-safe and owns a connection pool.

```csharp
using Cekat.EventSdk;

using var cekat = new CekatClient(new CekatClientOptions
{
    AccessToken = Environment.GetEnvironmentVariable("CEKAT_ACCESS_TOKEN"),
});

var acknowledgement = await cekat.UserRegistrationAsync(new EventInput(Email: "ada@example.com", ContactName: "Ada Lovelace"));
await cekat.UserLoginAsync(new EventInput(Email: "ada@example.com"));
await cekat.FormSubmittedAsync(new EventInput(Email: "ada@example.com", Properties: new Dictionary<string, object?> { ["form_id"] = "contact" }));
await cekat.CustomEventAsync("wishlist_updated", new EventInput(Email: "ada@example.com", Properties: new Dictionary<string, object?> { ["items"] = 3 }));

Console.WriteLine($"{acknowledgement.EventKey}: {acknowledgement.Message}");
```

Every event needs a nonblank `Email` or `PhoneNumber`. Identity strings are sent exactly as given; they are trimmed only to check that they are not blank.

`CustomEventAsync(eventKey, input)` sends an event of a definition you created in Cekat. Events are sent to `/api/v2/events/ingest`.

`Properties` is a string-keyed object: a `Dictionary<string, T>` or other `IDictionary` with string keys, an `IEnumerable<KeyValuePair<string, object?>>` (including `ExpandoObject`), a `JsonObject`, or an object `JsonElement`. Values may be `null`, `bool`, `string`, integral and floating-point numbers, `decimal`, arrays and lists, nested objects, `JsonElement`, and `JsonNode`. Integral values must be within ±9,007,199,254,740,991. `NaN`, infinities, cycles, non-string keys, and other types (`DateTime`, `Guid`, enums, POCOs, anonymous objects) are rejected before anything is sent, and the error names the property path but never its value.

An `Acknowledgement` means Cekat accepted the event for asynchronous processing. It does not confirm storage, identity resolution, or analytics availability. The SDK never sends `business_id`.

Invalid input faults the returned task with `CekatValidationException`; the methods never throw synchronously. Invalid options throw from the constructor or from `AddCekatEventSdk`.

### Orders and subscriptions

Order and subscription events have a typed contract that Cekat checks. Send one event per real-world fact:

| Situation | Call |
| --- | --- |
| Order placed, paid later (transfer, VA, COD) | `Orders.CreatedAsync`, then `Orders.PaidAsync` |
| Order paid at checkout | `Orders.PaidAsync` |
| Unpaid order expires or is cancelled | `Orders.CanceledAsync` |
| Full or partial refund | `Orders.RefundedAsync` (one per refund, with its own `RefundId`) |
| Subscription paid at signup | `Orders.PaidAsync` with `PurchaseType = PurchaseType.SubscriptionNew`, `SubscriptionId`, `BillingInterval` |
| Renewal charge | `Orders.PaidAsync` with `PurchaseType.SubscriptionRenewal` and a new `OrderId` |
| Free trial starts (nothing paid) | `Subscriptions.StartedAsync` with `IsTrial = true` |
| Plan upgrade or downgrade | `Subscriptions.ChangedAsync`; a proration charge is `Orders.PaidAsync` with `PurchaseType.SubscriptionChange` |
| Subscription cancelled | `Subscriptions.CanceledAsync` (`EndsAt` for cancel at period end) |
| Credit top-up | `Orders.PaidAsync` with `PurchaseType.TopUp`; credits as the item `Quantity` |
| Free order (100% coupon) | `Orders.PaidAsync` with `Amount = 0` |

```csharp
var acknowledgement = await cekat.Orders.PaidAsync(
    new Order
    {
        OrderId = "INV-10977",
        Amount = 2_235_000m,
        Currency = "IDR",
        PurchaseType = PurchaseType.OneTime,
        SalesChannel = SalesChannel.Website,
        PaymentMethod = PaymentMethod.Qris,
        DiscountAmount = 100_000m,
        ShippingAmount = 15_000m,
        Items =
        [
            new Item { ProductId = "SKU-01", Name = "Kelas Bisnis Online", Quantity = 1, Price = 1_110_000m },
            new Item { ProductId = "SKU-07", Name = "Template Pack", Variant = "Pro", Quantity = 2, Price = 605_000m },
        ],
    },
    new EventInput(Email: "maya.p@example.com", OccurredAt: paidAt, Properties: new Dictionary<string, object?> { ["outlet_name"] = "Jakarta" }));

await cekat.Subscriptions.StartedAsync(
    new Subscription { SubscriptionId = "SUB-3400", PlanId = "pro-monthly", IsTrial = true, TrialEndsAt = trialEndsAt },
    new EventInput(Email: "maya.p@example.com"));
```

Amounts are `decimal` in major units (`150_000m` for Rp150.000, `12.50m` for $12.50); dates are `DateTimeOffset`, sent in UTC. `Amount` is required on `CreatedAsync`, `PaidAsync` and `RefundedAsync`, so `0` records a free order rather than a forgotten amount. The SDK checks only that required fields are present (`OrderId`, `Amount` and `Currency`; `RefundId` on refunds; `SubscriptionId` and `Plan` or `PlanId` on subscription starts and changes). Cekat checks everything else and rejects with a `CekatContractException` listing every invalid property. The constants (`PurchaseType`, `SalesChannel`, `PaymentMethod`, `BillingInterval`) are provided, but any string is accepted. `Properties` must not repeat a typed field; your own extra properties are stored as sent.

Cekat derives the event ID of these events from `OrderId`, `RefundId` or `SubscriptionId`, so sending the same order twice, or a retry after a lost response, returns an acknowledgement with `Duplicate` true and is stored once. `acknowledgement.EventId` is that ID; `acknowledgement.Warnings` lists remarks such as a missing recommended field.

## Event IDs and timestamps

- `OccurredAt` defaults to the time of the call and is sent in UTC with millisecond precision. It is fixed once per call and reused for every retry. Cekat accepts it within the last 24 hours and up to 1 hour ahead.
- The SDK sends no `event_id`: Cekat assigns it and returns it as `Acknowledgement.EventId`. Upgrading from 0.x? See [migrating to 1.0](../docs/migration-1.0.md).

## Request visitor context

The browser SDK sends the visitor ID in the `X-Cekat-Visitor-ID` header, or it is available from the `_cekat_visitor_id` cookie. A nonblank header wins over the cookie and values are trimmed. For each event, a nonblank `EventInput.VisitorId` wins, then the current visitor scope, then the request context.

Visitor IDs come from the browser and are **untrusted**. Use them only for correlation, never for authentication or authorization.

### ASP.NET Core

```csharp
var builder = WebApplication.CreateBuilder(args);
builder.Services.AddCekatEventSdk(options =>
{
    options.AccessToken = builder.Configuration["Cekat:AccessToken"];
});

var app = builder.Build();
app.UseCekatVisitor(); // before the endpoints and middleware that track events

app.MapPost("/login", async (LoginRequest login, CekatClient cekat, CancellationToken cancellationToken) =>
{
    // ... authenticate ...
    await cekat.UserLoginAsync(new EventInput(Email: login.Email), cancellationToken);
    return Results.Ok();
});

app.Run();
```

`AddCekatEventSdk` registers a singleton `CekatClient`. The middleware stores the visitor in `HttpContext.Items` (read it with `AspNetCoreVisitorContext.FromHttpContext`) and in a visitor scope that also flows into work started by the request.

### Azure Functions (isolated worker)

```csharp
var builder = FunctionsApplication.CreateBuilder(args);
builder.UseCekatVisitor();
builder.Services.AddCekatEventSdk(options =>
{
    options.AccessToken = Environment.GetEnvironmentVariable("CEKAT_ACCESS_TOKEN");
});
builder.Build().Run();
```

For HTTP-triggered invocations the middleware reads the header or cookie through `HttpRequestData` and makes the visitor current for the function (`FunctionContext.GetCekatVisitorId()` returns it). Other triggers run unchanged.

### Other hosts and explicit scopes

```csharp
using (AsyncLocalVisitorContext.Push(visitorIdFromYourFramework))
{
    await cekat.UserLoginAsync(new EventInput(Email: email));
}

var acknowledgement = await CekatClient.WithVisitorIdAsync(visitorId, token => cekat.UserLoginAsync(new EventInput(Email: email), token));
```

Use `VisitorIdResolver.FromHeadersAndCookies` and `VisitorIdResolver.CookieValues` to apply the same precedence to your framework's request. Scopes nest, flow across `await` and `Task.Run`, and restore the previous visitor when disposed.

## Stripe metadata composition

Use the helper with the merchant's Stripe client; it does not create a Stripe request or send a Cekat event.

```csharp
var visitorMetadata = StripeMetadata.FromCurrentVisitor();
var metadata = StripeMetadata.MergeMetadata(merchantMetadata, visitorMetadata.GetValueOrDefault("cekat_" + "visitor_id"));
// paymentIntentOptions.Metadata = metadata.ToDictionary();
// checkoutOptions.Metadata = metadata.ToDictionary(); // and payment-mode PaymentIntent metadata
```

Only a trimmed 1–128 character `[A-Za-z0-9_-]` visitor becomes the Stripe visitor metadata entry. Merge returns a fresh read-only dictionary, preserving merchant keys and leaving invalid or absent visitor input unchanged.

## Keep tracking off the request's critical path

Each call waits for Cekat's response (up to 3 seconds per attempt, plus retries). In ASP.NET Core you can start the call without awaiting it; the visitor scope flows into the task, but handle its errors and don't pass the request's `CancellationToken`, which belongs to the request's lifetime:

```csharp
app.MapPost("/login", (LoginRequest login, CekatClient cekat, ILogger<Program> logger) =>
{
    _ = Task.Run(async () =>
    {
        try
        {
            await cekat.UserLoginAsync(new EventInput(Email: login.Email));
        }
        catch (CekatException error)
        {
            logger.LogWarning(error, "Cekat user_login failed");
        }
    });
    return Results.Ok();
});
```

For work that must survive restarts, enqueue it (for example a `Channel<T>` drained by a `BackgroundService`, or a durable queue) and pass the visitor explicitly: `new EventInput(Email: email, VisitorId: AspNetCoreVisitorContext.FromHttpContext(httpContext))`. In Azure Functions, await the call: the worker may be suspended once the function returns. Events sent later without a visitor ID are still attributed through the contact's email or phone number.

## Errors, cancellation, and retries

| Exception | Meaning |
| --- | --- |
| `CekatValidationException` | Invalid options or event input; nothing was sent. |
| `CekatAuthenticationException` | HTTP 401. Derives from `CekatApiException`. |
| `CekatEventDefinitionNotFoundException` | HTTP 404. Derives from `CekatApiException`. |
| `CekatContractException` | HTTP 422: the event breaks its contract and nothing was stored. `Errors` lists every invalid property as an `Issue`. Derives from `CekatApiException`. |
| `CekatApiException` | Any other non-2xx response: `StatusCode`, `Code`, `RawBody`, `GetRawBodyBytes()` (at most 65,536 bytes). |
| `CekatResponseDecodeException` | A 2xx response whose body was invalid, over 65,536 bytes, or unreadable. The event was received. |
| `CekatTransportException` | No response after all attempts. `DeliveryOutcomeUnknown` is `true`: Cekat may have received the event. |

All derive from `CekatException`, which exposes `Attempts` and `DeliveryOutcomeUnknown`. The message of a `CekatApiException` is the server's `error` text, else the HTTP reason phrase.

```csharp
try
{
    await cekat.Orders.PaidAsync(order, new EventInput(Email: email), cancellationToken);
}
catch (CekatContractException error)
{
    foreach (var issue in error.Errors)
    {
        logger.LogError("Cekat rejected the order: {Property} {Message}", issue.Property, issue.Message);
    }
}
catch (CekatTransportException error)
{
    logger.LogWarning("Cekat unreachable after {Attempts} attempts; delivery outcome unknown", error.Attempts);
}
catch (CekatApiException error)
{
    logger.LogError("Cekat rejected the event ({Status}): {Message}", (int)error.StatusCode, error.Message);
}
```

The SDK makes up to `RetryCount + 1` attempts (3 by default). It retries connection failures, timeouts, and HTTP 429, 500, 502, 503, and 504 — never other statuses. Before retry *n* it waits a random delay between 0 and min(100 ms × 2ⁿ⁻¹, 1 s). A `Retry-After` header raises that delay to the requested value; if the server asks for more than 5 seconds, the SDK stops and throws instead of blocking. A retried event keeps its payload and timestamp. Order and subscription retries are deduplicated by Cekat; for other events a `CekatTransportException` means the event may have arrived, and a resend may duplicate it.

Cancelling the `CancellationToken` interrupts the request or the retry delay immediately and throws `OperationCanceledException`, with no further attempts. Cancellation during a request leaves the delivery outcome unknown.

Exception messages and `ToString()` never include the access token or request headers.

## Configuration

| Option | Default | |
| --- | --- | --- |
| `AccessToken` | required | Server-side Cekat access token. |
| `BaseUrl` | `https://t.cekat.ai` | Absolute HTTP(S) origin without path, query, fragment, or credentials. |
| `Timeout` | 3 seconds | Per attempt, covering the connection, response headers, and response body. |
| `RetryCount` | 2 | Retries after the first attempt; 0 disables retries. |

To control proxies, TLS, or handlers, pass your own `HttpClient`: `new CekatClient(options, httpClient)`. The SDK never disposes an injected client, and the client's own `Timeout` also applies. The SDK-created client does not follow redirects.

## Development

```sh
dotnet test Cekat.EventSdk.sln                                  # unit, ASP.NET Core, and Functions tests
../scripts/conformance.sh --language dotnet                     # shared contract against the mock ingest server
scripts/package --version 1.0.0 --output /absolute/empty/dir    # tests, vulnerability audit, pack, manifest
```

On the .NET 10 SDK, add `-p:TestTargetFramework=net10.0` (or set `TEST_TARGET_FRAMEWORK=net10.0` for the scripts) to run the tests on .NET 10. `scripts/package` never pushes, signs, tags, or publishes; releases to nuget.org run from the repository's `release-dotnet.yml` workflow when a `dotnet/vX.Y.Z` tag is pushed. See [COMPATIBILITY.md](COMPATIBILITY.md) for supported versions.
