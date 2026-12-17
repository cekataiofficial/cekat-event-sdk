# SDK contract

Every Cekat event SDK in this repository implements the same behavior with idiomatic names. This page describes that shared contract; each language README shows the exact API. The executable form of the contract is the shared conformance suite: [`conformance/README.md`](../conformance/README.md) explains it, and [`conformance/fixtures/schemas/conformance-case.schema.json`](../conformance/fixtures/schemas/conformance-case.schema.json) defines the fixture format. Every SDK must pass every fixture.

Related pages: [visitor propagation](visitor-propagation.md), [retries and errors](retry-and-error-semantics.md), [compatibility](compatibility.md).

## Client

A client needs only an access token. Create one client per application and reuse it.

| Setting | Default | Notes |
| --- | --- | --- |
| Access token | required | Server-side only. Never ship it to browser or mobile code. |
| Base URL | `https://t.cekat.ai` | An absolute HTTP(S) origin without path, query, fragment, or credentials. |
| Timeout | 3 seconds per attempt | See [retries and errors](retry-and-error-semantics.md). |
| Retry count | 2 retries after the first attempt | `0` disables retries. |
| HTTP transport | the SDK's own | Most SDKs accept a caller-owned HTTP client or transport, which the SDK never closes. |

Invalid settings fail when the client is created.

## Request

Every event is one HTTP request:

```http
POST https://t.cekat.ai/api/v2/events/ingest
Authorization: Bearer <access token>
Content-Type: application/json
User-Agent: cekat-event-sdk-<language>/<version>
```

Some SDKs append runtime details to the `User-Agent` (for example `node/24.21.0` or `bun/1.4.2`). The path `/api/v2/events/ingest` is fixed; only the origin is configurable. SDK 0.x sends to `/api/events/ingest`, which Cekat keeps accepting; see [migrating to 1.0](migration-1.0.md). The access token selects the tenant, so the SDK never sends `business_id`. Error messages, logs, and string representations of clients and errors never contain the access token.

## Event payload

| Field | Sent | Meaning |
| --- | --- | --- |
| `event_key` | always | The event definition key. Must not be blank. |
| `occurred_at` | always | The caller's time or the time of the call, in UTC with millisecond precision (`2026-09-13T01:15:30.250Z`). Fixed once per call. |
| `email` | when given | Contact identity. Sent exactly as given. |
| `phone_number` | when given | Contact identity. Sent exactly as given. |
| `contact_name` | when given | Display name; not an identity by itself. |
| `visitor_id` | when known | The browser visitor, from the event or the request; see [visitor propagation](visitor-propagation.md). |
| `properties` | when given | A JSON object. Typed order and subscription fields are sent here. |

The SDK sends no `event_id` and no `is_common`: Cekat assigns the event ID (derived from the order, refund or subscription ID for typed events) and chooses the contract from `event_key`.

At least one of `email` or `phone_number` must be nonblank. Identity strings are trimmed only to check that they are not blank; the SDK does not normalize or validate their format, and tenant-specific rules stay on the server.

`properties` must be a string-keyed object whose values are JSON values: null, booleans, strings, finite numbers, arrays, and objects. Integral numbers must be within ±9,007,199,254,740,991. `NaN`, infinities, cycles, non-string keys, and runtime-specific objects (dates, custom classes) are rejected with a validation error before any request is sent.

## Operations

| Operation | `event_key` | Arguments | Required typed fields |
| --- | --- | --- | --- |
| User registration | `user_registration` | event | |
| User login | `user_login` | event | |
| Form submitted | `form_submitted` | event | |
| Order created | `order_created` | order, event | `order_id`, `currency` |
| Order paid | `order_paid` | order, event | `order_id`, `currency` |
| Order canceled | `order_canceled` | order, event | `order_id` |
| Order refunded | `order_refunded` | order, event | `order_id`, `refund_id`, `currency` |
| Subscription started | `subscription_started` | subscription, event | `subscription_id`, `plan` or `plan_id` |
| Subscription changed | `subscription_changed` | subscription, event | `subscription_id`, `plan` or `plan_id` |
| Subscription canceled | `subscription_canceled` | subscription, event | `subscription_id` |
| Custom event | caller's key | event key, event | |

Order and subscription inputs are typed. The SDK sends every set field as a property in its wire (snake_case) name, merged with the event's own properties; repeating a typed field in the event's properties is a validation error. Date-times are sent in UTC with millisecond precision. `amount` is always sent on order created, paid and refunded, so `0` records a free order; on order canceled and the subscription operations it is sent only with a currency. `is_trial` is always sent on subscription started. A missing required field is a validation error before any request. The SDK checks nothing else: formats, bounds and enum values belong to Cekat, which answers HTTP 422 listing every invalid property. The full field reference, with types, enum values and the situations each event records, is listed in Cekat's order event contract reference (`docs/order-events.md` in cekat-track).

| SDK | Orders | Subscriptions | Form submitted | Custom event |
| --- | --- | --- | --- | --- |
| [Go](../go/README.md) | `client.Orders.Paid(ctx, cekat.Order{...}, event)` (also `Created`, `Canceled`, `Refunded`) | `client.Subscriptions.Started(ctx, cekat.Subscription{...}, event)` (also `Changed`, `Canceled`) | `client.FormSubmitted(ctx, event)` | `client.CustomEvent(ctx, key, event)` |
| [Node.js and Bun](../node/README.md) | `await client.orders.paid({ orderId, ... }, event)` | `await client.subscriptions.started({ subscriptionId, ... }, event)` | `client.formSubmitted(event)` | `client.customEvent(key, event)` |
| [Python](../python/README.md) | `client.orders.paid(Order(order_id=..., ...), event)` | `client.subscriptions.started(Subscription(subscription_id=..., ...), event)` | `client.form_submitted(event)` | `client.custom_event(key, event)` |
| [PHP](../php/README.md) | `$client->orders->paid(new Order(orderId: ...), $event)` | `$client->subscriptions->started(new Subscription(subscriptionId: ...), $event)` | `$client->formSubmitted($event)` | `$client->customEvent($key, $event)` |
| [Java](../java/README.md) | `client.orders().paid(Order.builder()...build(), event)` | `client.subscriptions().started(Subscription.builder()...build(), event)` | `client.formSubmitted(event)` | `client.customEvent(key, event)` |
| [.NET](../dotnet/README.md) | `await client.Orders.PaidAsync(new Order { OrderId = ... }, input)` | `await client.Subscriptions.StartedAsync(new Subscription { SubscriptionId = ... }, input)` | `client.FormSubmittedAsync(input)` | `client.CustomEventAsync(key, input)` |
| [Ruby](../ruby/README.md) | `client.orders.paid(Order.new(order_id: ...), **event)` | `client.subscriptions.started(Subscription.new(subscription_id: ...), **event)` | `client.form_submitted(**event)` | `client.custom_event(key, **event)` |

Every SDK above is 1.0. Languages that can tell an unset number from zero (all but Go) also require `amount` on order created, paid and refunded; Go sends its zero value. SDK 0.x (`orderCreated(amount, currency, event)` and `orderPaid(amount, currency, event)` against `/api/events/ingest`) keeps working until you upgrade.

Asynchronous APIs report invalid input through their normal error channel (a rejected promise, a faulted task, an error when awaited), never by throwing synchronously.

## Acknowledgement

Any 2xx with a valid success envelope produces an acknowledgement. Cekat answers `202 Accepted`:

```json
{"success":true,"data":{"success":true,"message":"accepted","event_key":"order_paid","validated_properties":["amount","currency","order_id"],"event_id":"5b0f6c2e-8d0e-5a54-9a3c-6f1d2a7e4b11","duplicate":false,"contract_version":1,"warnings":[{"code":"missing_recommended","property":"items","message":"items is recommended on order_paid; it unlocks more reports"}]}}
```

The acknowledgement exposes `success`, `message`, `event_key`, `validated_properties`, `event_id`, `duplicate`, `contract_version`, `warnings`, and the bounded raw body. `duplicate: true` means Cekat already had this order, refund or subscription event and did not store it again; it is a success. It means Cekat accepted the event for asynchronous processing. It does not confirm durable storage, identity resolution, delivery completion, or analytics availability.

## Errors

Every failure is one of seven categories, all deriving from a common SDK base error:

| Category | When | Delivery outcome |
| --- | --- | --- |
| `ValidationError` | Invalid settings or event input; nothing was sent. | Not sent |
| `AuthenticationError` | HTTP 401. | Known |
| `EventDefinitionNotFoundError` | HTTP 404. | Known |
| `ContractError` | HTTP 422: the event breaks its contract. `errors` lists every invalid property with `code`, `property`, `expected`, `received`, `hint` and `message`. | Known: not stored |
| `ApiError` | Any other non-2xx response. | Known |
| `ResponseDecodeError` | A 2xx whose body was invalid, too large, or unreadable. | Known: the event was received |
| `TransportError` | No response after all attempts. | Unknown: the event may have arrived |

Names follow each ecosystem (`ContractError` arrives with each SDK's 1.0):

| SDK | Class names |
| --- | --- |
| Go | `ValidationError`, `AuthenticationError`, `EventDefinitionNotFoundError`, `ContractError`, `APIError`, `ResponseDecodeError`, `TransportError` |
| Node.js and Bun, Python, Ruby | `ValidationError`, `AuthenticationError`, `EventDefinitionNotFoundError`, `ApiError`, `ResponseDecodeError`, `TransportError` |
| PHP, Java | `ValidationException`, `AuthenticationException`, `EventDefinitionNotFoundException`, `ApiException`, `ResponseDecodeException`, `TransportException` |
| .NET | `CekatValidationException`, `CekatAuthenticationException`, `CekatEventDefinitionNotFoundException`, `CekatApiException`, `CekatResponseDecodeException`, `CekatTransportException` |

Status codes, messages, retained bodies, attempt counts, and cancellation are described in [retries and errors](retry-and-error-semantics.md).
