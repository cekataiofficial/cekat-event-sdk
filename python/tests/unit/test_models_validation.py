from __future__ import annotations

import json
import math
from dataclasses import FrozenInstanceError
from datetime import UTC, datetime, timedelta, timezone
from decimal import Decimal
from enum import Enum
from typing import Any

import pytest

import cekat_event_sdk
from cekat_event_sdk import Acknowledgement, Event, Item, Order, Subscription, ValidationError
from cekat_event_sdk.orders import order_fields, require, subscription_fields, with_typed_fields
from cekat_event_sdk.validation import (
    build_body,
    normalize_origin,
    validate_access_token,
    validate_retry_count,
    validate_timeout,
)


class Plan(str, Enum):  # noqa: UP042 - a str mixin enum is the case under test
    PRO = "pro"


FIXED = datetime(2026, 9, 13, 1, 15, 30, 250_999, tzinfo=UTC)


def body(event: Event, key: str = "custom", ambient: str | None = None) -> dict[str, Any]:
    raw = build_body(key, event, ambient, now=lambda: FIXED)
    decoded: dict[str, Any] = json.loads(raw)
    return decoded


def test_package_exposes_initial_version_and_public_names() -> None:
    assert cekat_event_sdk.__version__ == "1.0.0"
    for name in cekat_event_sdk.__all__:
        assert hasattr(cekat_event_sdk, name)


def test_models_are_frozen() -> None:
    event = Event(email="a@example.test")
    with pytest.raises(FrozenInstanceError):
        event.email = "b@example.test"  # type: ignore[misc]
    ack = Acknowledgement(True, "queued", "k", ("a",), b"{}")
    with pytest.raises(FrozenInstanceError):
        ack.message = "changed"  # type: ignore[misc]


def test_payload_preserves_identity_and_sends_no_event_id_or_is_common() -> None:
    payload = body(
        Event(email=" a@example.test ", phone_number="", contact_name=" Ada ", properties={"n": 1})
    )
    assert payload == {
        "event_key": "custom",
        "occurred_at": "2026-09-13T01:15:30.250Z",
        "email": " a@example.test ",
        "phone_number": "",
        "contact_name": " Ada ",
        "properties": {"n": 1},
    }
    assert "business_id" not in payload


def test_occurred_at_is_converted_to_utc_milliseconds() -> None:
    offset = timezone(timedelta(hours=7))
    payload = body(
        Event(email="a@example.test", occurred_at=datetime(2026, 9, 13, 8, 15, 30, 250_000, tzinfo=offset))
    )
    assert payload["occurred_at"] == "2026-09-13T01:15:30.250Z"
    assert "event_id" not in json.loads(build_body("k", Event(email="a"), None))


def test_naive_occurred_at_is_rejected() -> None:
    with pytest.raises(ValidationError, match="timezone-aware"):
        body(Event(email="a", occurred_at=datetime(2026, 9, 13)))


@pytest.mark.parametrize(
    ("explicit", "ambient", "expected"),
    [
        (" explicit ", "ambient", "explicit"),
        ("  ", " ambient ", "ambient"),
        (None, None, None),
        ("", "  ", None),
    ],
)
def test_visitor_precedence(explicit: str | None, ambient: str | None, expected: str | None) -> None:
    payload = body(Event(email="a", visitor_id=explicit), ambient=ambient)
    assert payload.get("visitor_id") == expected


@pytest.mark.parametrize(
    ("key", "event", "match"),
    [
        ("  ", Event(email="a"), "event_key"),
        ("k", Event(email=" ", phone_number="\t"), "email or phone_number"),
        ("k", Event(), "email or phone_number"),
        ("k", Event(email=1), "email must be a string"),  # type: ignore[arg-type]
        ("k", "not an event", "cekat_event_sdk.Event"),
        ("k", Event(email="a", properties=[1]), "properties"),  # type: ignore[arg-type]
    ],
)
def test_invalid_events(key: str, event: Any, match: str) -> None:
    with pytest.raises(ValidationError, match=match):
        build_body(key, event, None)


def test_properties_accept_json_values() -> None:
    shared = {"x": 1}
    properties = {
        "none": None,
        "flag": True,
        "text": "héllo",
        "int": 9_007_199_254_740_991,
        "negative": -9_007_199_254_740_991,
        "float": 1.5,
        "tiny_float": 1e-300,
        "decimal": Decimal("12.50"),
        "tuple": (1, "two"),
        "enum": Plan.PRO,
        "enum_keyed": {Plan.PRO: 1},
        "nested": {"list": [shared, shared]},
    }
    payload = body(Event(email="a", properties=properties))["properties"]
    assert payload["flag"] is True
    assert payload["enum"] == "pro"
    assert payload["enum_keyed"] == {"pro": 1}
    assert payload["decimal"] == 12.5
    assert payload["tuple"] == [1, "two"]
    assert payload["nested"] == {"list": [{"x": 1}, {"x": 1}]}


@pytest.mark.parametrize(
    "value",
    [
        math.nan,
        math.inf,
        -math.inf,
        9_007_199_254_740_992,
        -9_007_199_254_740_992,
        9_007_199_254_740_992.0,
        1e300,
        Decimal("NaN"),
        Decimal("Infinity"),
        object(),
        {1: "one"},
        {"a", "b"},
        b"bytes",
        datetime.now(UTC),
        "\ud800",
    ],
)
def test_properties_reject_non_json_values(value: object) -> None:
    with pytest.raises(ValidationError) as caught:
        body(Event(email="a", properties={"value": value}))
    assert "secret" not in str(caught.value)


def test_properties_reject_cycles_and_deep_nesting() -> None:
    cycle: dict[str, Any] = {}
    cycle["self"] = cycle
    with pytest.raises(ValidationError, match="cycle"):
        body(Event(email="a", properties=cycle))
    listed: list[Any] = []
    listed.append(listed)
    with pytest.raises(ValidationError, match="cycle"):
        body(Event(email="a", properties={"list": listed}))
    deep: dict[str, Any] = {}
    cursor = deep
    for _ in range(300):
        cursor["next"] = {}
        cursor = cursor["next"]
    with pytest.raises(ValidationError, match="nested too deeply"):
        body(Event(email="a", properties=deep))


def test_validation_messages_do_not_echo_values() -> None:
    with pytest.raises(ValidationError) as caught:
        body(Event(email="a", properties={"card": {"number": math.nan}}))
    assert str(caught.value) == "properties.card.number is not a JSON-compatible value"


def test_order_fields_send_typed_values_items_and_utc_dates() -> None:
    offset = timezone(timedelta(hours=7))
    order = Order(
        order_id="INV-1",
        amount=0,
        currency="IDR",
        coupon_code="FREE100",
        discount_amount=0,
        order_number=" ",
        payment_due_at=datetime(2026, 12, 20, 10, 0, tzinfo=offset),
        items=[Item(product_id="SKU-1", name="Kelas", quantity=2, price=Decimal("50000"), variant="Pro")],
    )
    fields = require("order_paid", order_fields(order, "always"), "order_id", "amount", "currency")
    event = with_typed_fields(fields, Event(email="a", properties={"outlet": "Jakarta"}))
    assert body(event)["properties"] == {
        "outlet": "Jakarta",
        "order_id": "INV-1",
        "amount": 0,
        "currency": "IDR",
        "coupon_code": "FREE100",
        "payment_due_at": "2026-12-20T03:00:00.000Z",
        "items": [{"product_id": "SKU-1", "name": "Kelas", "quantity": 2, "price": 50000, "variant": "Pro"}],
    }
    assert order_fields(Order(order_id="o", amount=5), "with_currency") == {"order_id": "o"}
    started = subscription_fields(Subscription(subscription_id="s", plan="Pro", amount=9), with_trial=True)
    assert started == {"subscription_id": "s", "plan": "Pro", "is_trial": False}


@pytest.mark.parametrize(
    ("build", "match"),
    [
        (
            lambda: require(
                "order_paid",
                order_fields(Order(order_id="o", currency="IDR"), "always"),
                "order_id",
                "amount",
                "currency",
            ),
            "order_paid requires amount",
        ),
        (
            lambda: require(
                "order_paid",
                order_fields(Order(order_id=" ", amount=1, currency="IDR"), "always"),
                "order_id",
            ),
            "order_paid requires order_id",
        ),
        (
            lambda: require("s", subscription_fields(Subscription(subscription_id="s")), "plan|plan_id"),
            "s requires plan or plan_id",
        ),
        (lambda: order_fields(Order(order_id="o", amount=math.nan), "always"), "order.amount"),
        (lambda: order_fields(Order(order_id="o", amount=Decimal("NaN")), "always"), "order.amount"),
        (lambda: order_fields(Order(order_id="o", amount=True), "always"), "order.amount"),
        (lambda: order_fields(Order(order_id="o", amount="10"), "always"), "order.amount"),  # type: ignore[arg-type]
        (lambda: order_fields(Order(order_id=1), "always"), "order.order_id"),  # type: ignore[arg-type]
        (
            lambda: order_fields(Order(order_id="o", payment_due_at=datetime(2026, 1, 1)), "always"),
            "timezone-aware",
        ),
        (lambda: order_fields(Order(order_id="o", billing_interval_count=1.5), "always"), "integer"),  # type: ignore[arg-type]
        (lambda: order_fields(Order(order_id="o", items="x"), "always"), "order.items"),  # type: ignore[arg-type]
        (
            lambda: order_fields(Order(order_id="o", items=[{"product_id": "p"}]), "always"),  # type: ignore[list-item]
            r"order\.items\[0\]",
        ),
        (
            lambda: order_fields(
                Order(order_id="o", items=[Item(product_id="p", name="n", quantity=math.inf, price=1)]),
                "always",
            ),
            r"items\[0\]\.quantity",
        ),
        (lambda: order_fields({"order_id": "o"}, "always"), "cekat_event_sdk.Order"),
        (lambda: with_typed_fields({"amount": 1}, Event(email="a", properties={"amount": 2})), '"amount"'),
    ],
)
def test_typed_inputs_reject_invalid_values(build: Any, match: str) -> None:
    with pytest.raises(ValidationError, match=match):
        build()


def test_unsafe_integer_amount_fails_ordinary_property_rules() -> None:
    fields = order_fields(Order(order_id="o", amount=2**53, currency="IDR"), "always")
    with pytest.raises(ValidationError, match=r"properties\.amount"):
        body(with_typed_fields(fields, Event(email="a")))


@pytest.mark.parametrize(
    ("value", "expected"),
    [
        ("https://t.cekat.ai", "https://t.cekat.ai"),
        ("HTTPS://Example.TEST:8443/", "https://example.test:8443"),
        ("http://127.0.0.1:1234", "http://127.0.0.1:1234"),
        ("http://[::1]:8080", "http://[::1]:8080"),
    ],
)
def test_origin_normalization(value: str, expected: str) -> None:
    assert normalize_origin(value) == expected


@pytest.mark.parametrize(
    "value",
    [
        "",
        "t.cekat.ai",
        "ftp://example.test",
        "https://user:pw@example.test",
        "https://example.test/api",
        "https://example.test?x=1",
        "https://example.test#f",
        "https://example.test:99999",
        None,
    ],
)
def test_origin_rejects_non_origins(value: Any) -> None:
    with pytest.raises(ValidationError, match="base_url"):
        normalize_origin(value)


def test_configuration_validation() -> None:
    assert validate_access_token("token") == "token"
    assert validate_timeout(1) == 1.0
    assert validate_retry_count(0) == 0
    for token in ("", "  ", None):
        with pytest.raises(ValidationError, match="access token"):
            validate_access_token(token)
    for timeout in (0, -1, math.inf, math.nan, True, "3"):
        with pytest.raises(ValidationError, match="timeout"):
            validate_timeout(timeout)
    for retry_count in (-1, 1.5, True, "2"):
        with pytest.raises(ValidationError, match="retry_count"):
            validate_retry_count(retry_count)
