# Cekat Python Event SDK

Send identity-bearing events from Python backends to Cekat and connect them to the browser visitor that triggered the request.

- Python 3.11+; typed (`py.typed`); depends only on `httpx` and `anyio`.
- Blocking `Client` and non-blocking `AsyncClient` (asyncio or Trio).
- Request visitor context for Django, Flask, Starlette, FastAPI, and any ASGI app.

```sh
pip install cekat-event-sdk              # core
pip install "cekat-event-sdk[django]"    # or [flask], [asgi], [fastapi]
```

Keep the access token on the server. Never ship it to browser or mobile code.

## Construct a client and submit events

Create one client per process and reuse it; it holds a connection pool.

```python
import os

from cekat_event_sdk import Client, Event

cekat = Client(os.environ["CEKAT_ACCESS_TOKEN"])

ack = cekat.user_registration(Event(email="ada@example.com", contact_name="Ada Lovelace"))
cekat.user_login(Event(email="ada@example.com"))
cekat.form_submitted(Event(email="ada@example.com", properties={"form_id": "contact"}))
cekat.custom_event("webinar_joined", Event(email="ada@example.com", properties={"webinar": "growth-101"}))

print(ack.event_key, ack.message, ack.validated_properties)
```

`custom_event(event_key, event)` sends an event of a definition you created in Cekat. Events go to `POST /api/v2/events/ingest`.

### Orders and subscriptions

Order and subscription events have a typed contract that Cekat checks. Send one event per real-world fact:

| Situation | Call |
| --- | --- |
| Order placed, paid later (transfer, VA, COD) | `orders.created`, then `orders.paid` |
| Order paid at checkout | `orders.paid` |
| Unpaid order expires or is cancelled | `orders.canceled` |
| Full or partial refund | `orders.refunded` (one per refund, with its own `refund_id`) |
| Subscription paid at signup | `orders.paid` with `purchase_type=PurchaseType.SUBSCRIPTION_NEW`, `subscription_id`, `billing_interval` |
| Renewal charge | `orders.paid` with `PurchaseType.SUBSCRIPTION_RENEWAL` and a new `order_id` |
| Free trial starts (nothing paid) | `subscriptions.started` with `is_trial=True` |
| Plan upgrade or downgrade | `subscriptions.changed`; a proration charge is `orders.paid` with `PurchaseType.SUBSCRIPTION_CHANGE` |
| Subscription cancelled | `subscriptions.canceled` (`ends_at` for cancel at period end) |
| Credit top-up | `orders.paid` with `PurchaseType.TOP_UP`; credits as `Item.quantity` |
| Free order (100% coupon) | `orders.paid` with `amount=0` |

```python
from decimal import Decimal

from cekat_event_sdk import Event, Item, Order, PaymentMethod, PurchaseType, SalesChannel, Subscription

ack = cekat.orders.paid(
    Order(
        order_id="INV-10977",
        amount=Decimal("2235000"),
        currency="IDR",
        purchase_type=PurchaseType.ONE_TIME,
        sales_channel=SalesChannel.WEBSITE,
        payment_method=PaymentMethod.QRIS,
        discount_amount=100_000,
        shipping_amount=15_000,
        items=[
            Item(product_id="SKU-01", name="Kelas Bisnis Online", quantity=1, price=1_110_000),
            Item(product_id="SKU-07", name="Template Pack", variant="Pro", quantity=2, price=605_000),
        ],
    ),
    Event(email="maya.p@example.com", occurred_at=paid_at, properties={"outlet_name": "Jakarta"}),
)
cekat.subscriptions.started(
    Subscription(subscription_id="SUB-3400", plan_id="pro-monthly", is_trial=True, trial_ends_at=trial_ends_at),
    Event(email="maya.p@example.com"),
)
```

Amounts are `int`, `float` or `Decimal` in major units (`150000` for Rp150.000, `12.5` for $12.50). `amount` is required on `orders.created`, `orders.paid` and `orders.refunded`, so `0` records a free order rather than a forgotten amount. Date-times must be timezone-aware. The SDK checks only that required fields are present (`order_id`, `amount` and `currency`; `refund_id` on refunds; `subscription_id` and `plan` or `plan_id` on subscription starts and changes) and that values have the right Python type. Cekat checks everything else and raises a `ContractError` listing every invalid property. The constants (`PurchaseType`, `SalesChannel`, `PaymentMethod`, `BillingInterval`) are provided, but any string is accepted. `Event.properties` must not repeat a typed field; your own extra properties are stored as sent.

Cekat derives the event ID of these events from `order_id`, `refund_id` or `subscription_id`, so sending the same order twice, or a retry after a lost response, returns `ack.duplicate == True` and is stored once. `ack.event_id` is that ID; `ack.warnings` lists remarks such as a missing recommended field.

The async client has the same methods as coroutines:

```python
import asyncio

from cekat_event_sdk import AsyncClient, Event, Order

async def main() -> None:
    async with AsyncClient("server-access-token") as cekat:
        ack = await cekat.orders.paid(
            Order(order_id="ord_123", amount=125_000, currency="IDR"), Event(email="ada@example.com")
        )
        print(ack.event_key, ack.message)

asyncio.run(main())
```

Every event needs a nonblank `email` or `phone_number`. Identity strings are sent exactly as given; they are trimmed only to check that they are not blank.

`properties` accepts `None`, `bool`, `str`, finite numbers, lists, tuples, and dicts with string keys, nested to any reasonable depth. Integers (and integral floats) must be within ±9,007,199,254,740,991. Cycles, `datetime`, `set`, `bytes`, and other objects are rejected before anything is sent, and the error names the property path but never its value.

An `Acknowledgement` means Cekat accepted the event for asynchronous processing. It does not confirm storage, identity resolution, or analytics availability.

### Client lifecycle

A client created with `Client(...)` or `AsyncClient(...)` owns its HTTP pool: close it with `close()`/`aclose()` or a `with`/`async with` block. You may pass your own pool instead — `Client(token, http_client=httpx.Client(...))` or `AsyncClient(token, http_client=httpx.AsyncClient(...))` — and the SDK will never close it. `Client` is thread-safe. Use an `AsyncClient` from the event loop that created its pool.

## Timestamps

Every event carries an `occurred_at`: a timezone-aware `datetime`, defaulting to the time of the call, sent in UTC with millisecond precision. It is fixed once per call and reused for every retry. Cekat accepts it within the last 24 hours and up to 1 hour ahead. The SDK sends no `event_id`: Cekat assigns it and returns it as `ack.event_id`. Upgrading from 0.x? See [migrating to 1.0](../docs/migration-1.0.md).

## Request visitor context

The browser SDK sends the visitor ID in the `X-Cekat-Visitor-ID` header, or it is available from the `_cekat_visitor_id` cookie. The integrations below put it into a request-local context (`contextvars`), and every event sent while handling that request picks it up. A nonblank header wins over the cookie; values are trimmed; a nonblank `Event(visitor_id=...)` wins over both.

Visitor IDs come from the browser and are **untrusted**. Use them only for correlation, never for authentication or authorization.

### Django

```python
# settings.py
MIDDLEWARE = [
    # ...
    "cekat_event_sdk.integrations.django.DjangoVisitorMiddleware",
]
```

The middleware supports both WSGI and ASGI deployments, including async views.

### Flask

```python
from flask import Flask
from cekat_event_sdk.integrations.flask import CekatVisitor

app = Flask(__name__)
CekatVisitor(app)  # or CekatVisitor().init_app(app) in an application factory
```

### Starlette and FastAPI

```python
from fastapi import FastAPI
from cekat_event_sdk.integrations.asgi import VisitorMiddleware

app = FastAPI()
app.add_middleware(VisitorMiddleware)
```

`VisitorMiddleware` is plain ASGI 3 middleware: wrap any ASGI application with `app = VisitorMiddleware(app)`. It does not buffer bodies, and its scope covers streamed responses and Starlette background tasks.

### Other frameworks and explicit scopes

```python
from cekat_event_sdk import current_visitor_id, visitor_from_request, visitor_scope

with visitor_from_request(request_headers, request_cookies):  # header over cookie
    cekat.user_login(Event(email=email))

with visitor_scope(" visitor-123 "):  # explicit value, trimmed
    assert current_visitor_id() == "visitor-123"
```

Scopes nest and restore the previous visitor on exit, including when an exception or cancellation leaves the block.

## Stripe metadata composition

Use the dependency-free helper with the merchant's own Stripe client; it does not create Stripe requests or send Cekat events.

```python
from cekat_event_sdk.stripe import merge_metadata, metadata_from_current_visitor

metadata = merge_metadata(merchant_metadata, metadata_from_current_visitor().get("cekat_" + "visitor_id"))
stripe.PaymentIntent.create(amount=1200, currency="usd", metadata=metadata)
stripe.checkout.Session.create(mode="payment", metadata=metadata, payment_intent_data={"metadata": metadata})
```

The helper accepts only a trimmed 1–128 character `[A-Za-z0-9_-]` visitor and returns a fresh mapping. Invalid or absent visitors leave merchant metadata unchanged.

## Keep tracking off the request's critical path

Each call waits for Cekat's response (up to 3 seconds per attempt, plus retries). Don't make users wait for it.

In async applications, run the call in a task. Tasks copy the current context, so the visitor ID follows automatically; keep a reference so the task is not garbage-collected, and handle its errors:

```python
import asyncio
import logging

from cekat_event_sdk import CekatError

background: set[asyncio.Task[None]] = set()

async def track_login(email: str) -> None:
    try:
        await cekat.user_login(Event(email=email))
    except CekatError:
        logging.getLogger(__name__).warning("Cekat user_login failed", exc_info=True)

@app.post("/login")
async def login(form: LoginForm) -> dict[str, bool]:
    task = asyncio.create_task(track_login(form.email))
    background.add(task)
    task.add_done_callback(background.discard)
    return {"ok": True}
```

FastAPI/Starlette `BackgroundTasks` also see the visitor, because they run inside the middleware.

For job queues (Celery, RQ, Dramatiq) and thread pools, capture the visitor ID while the request is active and pass it explicitly — workers do not inherit the request context:

```python
from cekat_event_sdk import current_visitor_id

track_login.delay(user.email, current_visitor_id())

@celery.task
def track_login(email: str, visitor_id: str | None) -> None:
    cekat.user_login(Event(email=email, visitor_id=visitor_id))
```

Events sent later without a visitor ID are still attributed through the contact's email or phone number.

## Errors, cancellation, and retries

All errors inherit from `CekatError`, which exposes `message`, `attempts`, and `delivery_outcome_unknown`:

| Error | Meaning |
| --- | --- |
| `ValidationError` | Invalid configuration or event input; nothing was sent. |
| `AuthenticationError` | HTTP 401. Subclass of `HttpError`. |
| `EventDefinitionNotFoundError` | HTTP 404. Subclass of `HttpError`. |
| `ContractError` | HTTP 422: the event breaks its contract; `errors` lists every invalid property. Nothing was stored. Subclass of `HttpError`. |
| `ApiError` | Any other non-2xx response. Subclass of `HttpError`. |
| `ResponseDecodeError` | A 2xx whose body was invalid, over 65,536 bytes, or unreadable. The event was received. |
| `TransportError` | No response after all attempts. `delivery_outcome_unknown` is `True`: Cekat may have received the event. The underlying `httpx` exception is `cause`. |

`HttpError` subclasses expose `status_code`, `message` (the server's `error` text, else the HTTP reason phrase), `code`, and `raw_body` (at most 65,536 bytes).

```python
from cekat_event_sdk import ContractError, HttpError, Order, TransportError

try:
    cekat.orders.paid(Order(order_id=order_id, amount=125_000, currency="IDR"), Event(email=email))
except ContractError as error:
    for issue in error.errors:
        log.error("%s: %s", issue.property, issue.message)  # e.g. items[1].price
except TransportError as error:
    log.warning("Cekat unreachable after %d attempts; delivery outcome unknown", error.attempts)
except HttpError as error:
    log.error("Cekat rejected the event (%d): %s", error.status_code, error.message)
```

The SDK makes up to `retry_count + 1` attempts (3 by default). It retries connection failures, timeouts, and HTTP 429, 500, 502, 503, and 504 — never other statuses, including 422. Before retry *n* it waits a random delay between 0 and min(100 ms × 2ⁿ⁻¹, 1 s). A `Retry-After` header raises that delay to the requested value; if the server asks for more than 5 seconds, the SDK stops and raises the error instead of blocking. A `TransportError` means the event may have arrived: resending an order or subscription event is then acknowledged as a duplicate and stored once, while other events may be stored twice.

Cancelling the task awaiting an `AsyncClient` call interrupts the request or backoff immediately and propagates `asyncio.CancelledError` unchanged, with no further attempts. Cancellation during a request leaves the delivery outcome unknown.

Error messages never include the access token or request headers, and client `repr()` omits the token.

## Configuration

| Argument | Default | |
| --- | --- | --- |
| `access_token` | required | Server-side Cekat access token. |
| `base_url` | `https://t.cekat.ai` | Absolute HTTP(S) origin without path, query, fragment, or credentials. |
| `timeout` | `3.0` | Seconds per attempt, covering the connection, response headers, and response body. |
| `retry_count` | `2` | Retries after the first attempt; `0` disables retries. |
| `http_client` | SDK-owned | Your own `httpx.Client` / `httpx.AsyncClient` (proxies, TLS, limits). Never closed by the SDK. |

Redirects are not followed.

## Development

```sh
python3 -m venv .venv
.venv/bin/pip install -e ".[test,django,flask,asgi,fastapi]"
.venv/bin/python -m pytest                   # unit, integration, and packaging tests
.venv/bin/python -m ruff check src tests && .venv/bin/python -m ruff format --check src tests
.venv/bin/python -m mypy
../scripts/conformance.sh --language python  # shared contract against the mock ingest server
.venv/bin/python scripts/package --version 1.0.0 --output /absolute/empty/dir
```

`pip install -c constraints-lowest.txt -e ".[test,django,flask,asgi,fastapi]"` installs the declared dependency floors. `scripts/package` runs every check plus `pip-audit`, builds the wheel and sdist, runs `twine check`, and writes a SHA-256 `manifest.json`. It never uploads, signs, tags, or pushes; releases to PyPI run from the repository's `release-python.yml` workflow when a `python/vX.Y.Z` tag is pushed. See [docs/compatibility.md](docs/compatibility.md) for supported versions.
