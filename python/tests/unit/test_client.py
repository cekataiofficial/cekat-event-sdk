from __future__ import annotations

import platform
from collections.abc import Callable

import httpx
import pytest

from cekat_event_sdk import (
    ApiError,
    AuthenticationError,
    Client,
    ContractError,
    Event,
    EventDefinitionNotFoundError,
    Item,
    Order,
    ResponseDecodeError,
    Subscription,
    TransportError,
    ValidationError,
    visitor_scope,
)
from tests.support import Chunks, InterruptedStream, failure, ok, payload

TOKEN = "super-secret-token"
Handler = Callable[[httpx.Request], httpx.Response]


class Harness:
    def __init__(
        self, *responses: httpx.Response | Exception, retry_count: int = 2, timeout: float = 3.0
    ) -> None:
        self.queue = list(responses)
        self.requests: list[httpx.Request] = []
        self.sleeps: list[float] = []
        self.http = httpx.Client(transport=httpx.MockTransport(self.handle))
        self.sdk = Client(
            TOKEN,
            base_url="https://example.test/",
            timeout=timeout,
            retry_count=retry_count,
            http_client=self.http,
            _sleep=self.sleeps.append,
            _uniform=lambda low, high: high,
        )

    def handle(self, request: httpx.Request) -> httpx.Response:
        self.requests.append(request)
        item = self.queue.pop(0)
        if isinstance(item, Exception):
            raise item
        return item


def test_order_paid_sends_expected_request() -> None:
    harness = Harness(ok("order_paid"))
    order = Order(
        order_id="INV-1",
        amount=125.75,
        currency="IDR",
        items=[Item(product_id="p", name="n", quantity=1, price=125.75)],
    )
    ack = harness.sdk.orders.paid(order, Event(email=" a@example.test ", properties={"n": 1}))
    assert ack.event_key == "order_paid"
    (request,) = harness.requests
    assert request.method == "POST"
    assert str(request.url) == "https://example.test/api/v2/events/ingest"
    assert request.headers["authorization"] == f"Bearer {TOKEN}"
    assert request.headers["content-type"] == "application/json"
    assert request.headers.get_list("user-agent") == [
        f"cekat-event-sdk-python/1.0.0 python/{platform.python_version()}"
    ]
    body = payload(request)
    assert body["email"] == " a@example.test "
    assert "is_common" not in body
    assert "event_id" not in body
    assert body["properties"] == {
        "n": 1,
        "order_id": "INV-1",
        "amount": 125.75,
        "currency": "IDR",
        "items": [{"product_id": "p", "name": "n", "quantity": 1, "price": 125.75}],
    }


@pytest.mark.parametrize("key", ["user_registration", "user_login", "form_submitted"])
def test_fixed_key_methods(key: str) -> None:
    harness = Harness(ok(key))
    getattr(harness.sdk, key)(Event(phone_number="+62"))
    assert payload(harness.requests[0])["event_key"] == key


def test_typed_methods_map_to_their_keys() -> None:
    keys = [
        "order_created",
        "order_paid",
        "order_canceled",
        "order_refunded",
        "subscription_started",
        "subscription_changed",
        "subscription_canceled",
    ]
    harness = Harness(*(ok(key) for key in keys))
    order = Order(order_id="o", amount=1, currency="IDR", refund_id="r")
    subscription = Subscription(subscription_id="s", plan_id="p")
    event = Event(email="a")
    harness.sdk.orders.created(order, event)
    harness.sdk.orders.paid(order, event)
    harness.sdk.orders.canceled(Order(order_id="o"), event)
    harness.sdk.orders.refunded(order, event)
    harness.sdk.subscriptions.started(subscription, event)
    harness.sdk.subscriptions.changed(subscription, event)
    harness.sdk.subscriptions.canceled(Subscription(subscription_id="s"), event)
    assert [payload(request)["event_key"] for request in harness.requests] == keys
    assert payload(harness.requests[4])["properties"] == {
        "subscription_id": "s",
        "plan_id": "p",
        "is_trial": False,
    }


def test_custom_event_uses_ambient_visitor() -> None:
    harness = Harness(ok())
    with visitor_scope(" visitor "):
        harness.sdk.custom_event("signup_step", Event(email="a"))
    body = payload(harness.requests[0])
    assert (body["event_key"], body["visitor_id"]) == ("signup_step", "visitor")
    assert "is_common" not in body


def test_validation_fails_before_network() -> None:
    harness = Harness()
    with pytest.raises(ValidationError):
        harness.sdk.custom_event("k", Event())
    with pytest.raises(ValidationError, match=r"order\.amount"):
        harness.sdk.orders.paid(Order(order_id="o", amount=float("nan"), currency="IDR"), Event(email="a"))
    with pytest.raises(ValidationError, match="order_paid requires amount"):
        harness.sdk.orders.paid(Order(order_id="o", currency="IDR"), Event(email="a"))
    with pytest.raises(ValidationError, match="order_refunded requires refund_id"):
        harness.sdk.orders.refunded(Order(order_id="o", amount=1, currency="IDR"), Event(email="a"))
    with pytest.raises(ValidationError, match='"order_id"'):
        harness.sdk.orders.paid(
            Order(order_id="o", amount=1, currency="IDR"), Event(email="a", properties={"order_id": "x"})
        )
    with pytest.raises(ValidationError):
        harness.sdk.orders.paid(Order(order_id="o", amount=1, currency="IDR"), Event())
    assert harness.requests == []


def test_contract_violation_raises_contract_error_without_retry() -> None:
    body = (
        b'{"success":false,"error":"order_paid violates its contract: 1 invalid property",'
        b'"code":"contract_violation","errors":[{"code":"missing_required","property":"order_id",'
        b'"message":"order_id is required"},{"code":1}]}'
    )
    harness = Harness(httpx.Response(422, content=body))
    with pytest.raises(ContractError) as caught:
        harness.sdk.custom_event("order_paid", Event(email="a"))
    error = caught.value
    assert (error.status_code, error.code, error.attempts) == (422, "contract_violation", 1)
    assert error.message == "order_paid violates its contract: 1 invalid property"
    assert [(issue.code, issue.property) for issue in error.errors] == [("missing_required", "order_id")]
    assert len(harness.requests) == 1


def test_any_2xx_is_success_with_v2_acknowledgement_fields() -> None:
    body = (
        b'{"success":true,"data":{"success":true,"message":"dup","event_key":"order_paid",'
        b'"validated_properties":[],"event_id":"evt-1","duplicate":true,"contract_version":1,'
        b'"warnings":[{"code":"missing_recommended","property":"items","message":"items is recommended"}]}}'
    )
    harness = Harness(httpx.Response(202, content=body), httpx.Response(202, content=b"{"))
    ack = harness.sdk.custom_event("order_paid", Event(email="a"))
    assert (ack.event_id, ack.duplicate, ack.contract_version) == ("evt-1", True, 1)
    assert [(issue.code, issue.property) for issue in ack.warnings] == [("missing_recommended", "items")]
    with pytest.raises(ResponseDecodeError) as caught:
        harness.sdk.custom_event("order_paid", Event(email="a"))
    assert caught.value.status_code == 202


@pytest.mark.parametrize("status", [429, 500, 502, 503, 504])
def test_retryable_statuses_retry_with_same_event_identity(status: int) -> None:
    harness = Harness(failure(status), failure(status), ok())
    assert harness.sdk.custom_event("k", Event(email="a")).success
    assert len(harness.requests) == 3
    assert harness.sleeps == [0.1, 0.2]
    first, second, third = (payload(request) for request in harness.requests)
    assert first == second == third


def test_exhausted_retries_raise_last_status() -> None:
    harness = Harness(failure(502), failure(503), failure(504))
    with pytest.raises(ApiError) as caught:
        harness.sdk.custom_event("k", Event(email="a"))
    assert (caught.value.status_code, caught.value.attempts, caught.value.message) == (504, 3, "failed 504")


@pytest.mark.parametrize(
    ("status", "error_type"),
    [(400, ApiError), (401, AuthenticationError), (404, EventDefinitionNotFoundError), (409, ApiError)],
)
def test_non_retryable_statuses(status: int, error_type: type[ApiError]) -> None:
    harness = Harness(failure(status), ok())
    with pytest.raises(error_type) as caught:
        harness.sdk.custom_event("k", Event(email="a"))
    assert caught.value.attempts == 1
    assert harness.sleeps == []


def test_retry_after_raises_delay_and_long_values_stop_retrying() -> None:
    harness = Harness(failure(429, {"Retry-After": "2"}), failure(503, {"Retry-After": "6"}), ok())
    with pytest.raises(ApiError) as caught:
        harness.sdk.custom_event("k", Event(email="a"))
    assert harness.sleeps == [2.0]
    assert (caught.value.status_code, caught.value.attempts) == (503, 2)


def test_transport_errors_retry_then_raise_unknown_outcome() -> None:
    harness = Harness(
        httpx.ConnectError("refused"), httpx.ReadTimeout("slow"), httpx.RemoteProtocolError("closed")
    )
    with pytest.raises(TransportError) as caught:
        harness.sdk.custom_event("k", Event(email="a"))
    error = caught.value
    assert (error.attempts, error.delivery_outcome_unknown) == (3, True)
    assert isinstance(error.cause, httpx.RemoteProtocolError)
    assert error.__cause__ is error.cause
    assert harness.sleeps == [0.1, 0.2]
    for text in (str(error), repr(error)):
        assert TOKEN not in text


def test_zero_retry_count_makes_one_attempt() -> None:
    harness = Harness(failure(500), retry_count=0)
    with pytest.raises(ApiError):
        harness.sdk.custom_event("k", Event(email="a"))
    assert len(harness.requests) == 1


def test_interrupted_success_body_is_not_retried() -> None:
    harness = Harness(httpx.Response(200, stream=InterruptedStream(b'{"success":tr')), ok())
    with pytest.raises(ResponseDecodeError) as caught:
        harness.sdk.custom_event("k", Event(email="a"))
    assert caught.value.attempts == 1
    assert caught.value.raw_body == b'{"success":tr'
    assert isinstance(caught.value.cause, httpx.ReadError)
    assert len(harness.requests) == 1


def test_interrupted_retryable_body_is_retried_by_status() -> None:
    harness = Harness(httpx.Response(500, stream=InterruptedStream(b'{"succ')), ok())
    assert harness.sdk.custom_event("k", Event(email="a")).success
    assert len(harness.requests) == 2


def test_error_body_is_bounded_and_stream_stops_after_sentinel() -> None:
    stream = Chunks(b"a" * 65_000, b"b" * 536, b"c" * 10, b"never read")
    harness = Harness(httpx.Response(400, stream=stream))
    with pytest.raises(ApiError) as caught:
        harness.sdk.custom_event("k", Event(email="a"))
    assert len(caught.value.raw_body) == 65_536
    assert caught.value.message == "Bad Request"
    assert stream.consumed == 3


def test_reason_phrase_is_used_for_malformed_errors() -> None:
    harness = Harness(httpx.Response(400, content=b"<html>", extensions={"reason_phrase": b"Nope"}))
    with pytest.raises(ApiError, match="Nope"):
        harness.sdk.custom_event("k", Event(email="a"))


def test_injected_client_is_not_closed_and_owned_client_is() -> None:
    harness = Harness(ok())
    with harness.sdk as sdk:
        sdk.custom_event("k", Event(email="a"))
    assert not harness.http.is_closed
    owned = Client(TOKEN)
    with owned:
        pass
    assert owned._http.is_closed


def test_constructor_validation_and_repr_hide_token() -> None:
    with pytest.raises(ValidationError):
        Client("")
    with pytest.raises(ValidationError):
        Client(TOKEN, base_url="https://example.test/path")
    with pytest.raises(ValidationError):
        Client(TOKEN, http_client=httpx.AsyncClient())  # type: ignore[arg-type]
    sdk = Client(TOKEN)
    assert TOKEN not in repr(sdk)
    assert TOKEN not in repr(sdk._settings)
    sdk.close()


def test_slow_body_exceeding_timeout_is_a_timeout() -> None:
    class Slow(httpx.SyncByteStream):
        def __iter__(self):  # type: ignore[no-untyped-def]
            import time

            yield b'{"success"'
            time.sleep(0.05)
            yield b":true}"

    harness = Harness(httpx.Response(500, stream=Slow()), ok(), timeout=0.01)
    assert harness.sdk.custom_event("k", Event(email="a")).success
    assert len(harness.requests) == 2
