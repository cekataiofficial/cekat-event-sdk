"""Typed order and subscription events, checked by Cekat against a versioned contract."""

from __future__ import annotations

import math
from collections.abc import Awaitable, Callable, Mapping, Sequence
from dataclasses import dataclass, replace
from datetime import datetime, timezone
from decimal import Decimal
from typing import Any

from .errors import ValidationError
from .models import Acknowledgement, Event

Number = int | float | Decimal


class PurchaseType:
    """Purchase types Cekat reports on. Any other string is accepted and grouped as other."""

    ONE_TIME = "one_time"
    SUBSCRIPTION_NEW = "subscription_new"
    SUBSCRIPTION_RENEWAL = "subscription_renewal"
    SUBSCRIPTION_CHANGE = "subscription_change"
    TOP_UP = "top_up"


class SalesChannel:
    """Sales channels Cekat reports on. Any other string is accepted."""

    WHATSAPP = "whatsapp"
    WEBSITE = "website"
    APP = "app"
    MARKETPLACE = "marketplace"
    OFFLINE = "offline"
    OTHER = "other"


class PaymentMethod:
    """Payment methods Cekat reports on. Any other string is accepted."""

    QRIS = "qris"
    BANK_TRANSFER = "bank_transfer"
    EWALLET = "ewallet"
    CARD = "card"
    VA = "va"
    COD = "cod"
    PAYLATER = "paylater"
    OTHER = "other"


class BillingInterval:
    """Billing intervals of a subscription."""

    DAY = "day"
    WEEK = "week"
    MONTH = "month"
    YEAR = "year"


@dataclass(frozen=True, slots=True, kw_only=True)
class Item:
    """One product line of an order. Credits of a top-up are ``quantity``; ``price`` is per unit."""

    product_id: str
    name: str
    quantity: Number
    price: Number
    sku: str | None = None
    variant: str | None = None
    category: str | None = None
    discount_amount: Number | None = None


@dataclass(frozen=True, slots=True, kw_only=True)
class Order:
    """The typed input of an order event.

    Amounts are numbers in major units (``150000`` for Rp150.000, ``12.5`` for $12.50). ``amount``
    is required on created, paid and refunded, so ``0`` records a free order. Date-times must be
    timezone-aware. Unset, blank and zero optional fields are left out.
    """

    order_id: str
    amount: Number | None = None
    currency: str | None = None
    order_number: str | None = None
    subtotal: Number | None = None
    discount_amount: Number | None = None
    shipping_amount: Number | None = None
    tax_amount: Number | None = None
    coupon_code: str | None = None
    product_name: str | None = None
    items: Sequence[Item] | None = None
    purchase_type: str | None = None
    sales_channel: str | None = None
    payment_method: str | None = None
    payment_provider: str | None = None
    payment_due_at: datetime | None = None
    # Subscription fields, for a subscription_* purchase type.
    subscription_id: str | None = None
    plan_id: str | None = None
    plan: str | None = None
    billing_interval: str | None = None
    billing_interval_count: int | None = None
    period_start: datetime | None = None
    period_end: datetime | None = None
    # Refund and cancellation fields.
    refund_id: str | None = None
    reason: str | None = None
    canceled_by: str | None = None


@dataclass(frozen=True, slots=True, kw_only=True)
class Subscription:
    """The typed input of a subscription event. Revenue is always an ``order_paid`` event."""

    subscription_id: str
    plan_id: str | None = None
    plan: str | None = None
    previous_plan_id: str | None = None
    previous_plan: str | None = None
    amount: Number | None = None
    currency: str | None = None
    sales_channel: str | None = None
    billing_interval: str | None = None
    billing_interval_count: int | None = None
    is_trial: bool = False
    trial_ends_at: datetime | None = None
    ends_at: datetime | None = None
    change_type: str | None = None
    reason: str | None = None
    canceled_by: str | None = None


_ORDER_FIELDS = (
    ("order_id", "string"),
    ("order_number", "string"),
    ("currency", "string"),
    ("subtotal", "number"),
    ("discount_amount", "number"),
    ("shipping_amount", "number"),
    ("tax_amount", "number"),
    ("coupon_code", "string"),
    ("product_name", "string"),
    ("purchase_type", "string"),
    ("sales_channel", "string"),
    ("payment_method", "string"),
    ("payment_provider", "string"),
    ("payment_due_at", "datetime"),
    ("subscription_id", "string"),
    ("plan_id", "string"),
    ("plan", "string"),
    ("billing_interval", "string"),
    ("billing_interval_count", "integer"),
    ("period_start", "datetime"),
    ("period_end", "datetime"),
    ("refund_id", "string"),
    ("reason", "string"),
    ("canceled_by", "string"),
)
_SUBSCRIPTION_FIELDS = (
    ("subscription_id", "string"),
    ("plan_id", "string"),
    ("plan", "string"),
    ("previous_plan_id", "string"),
    ("previous_plan", "string"),
    ("currency", "string"),
    ("sales_channel", "string"),
    ("billing_interval", "string"),
    ("billing_interval_count", "integer"),
    ("trial_ends_at", "datetime"),
    ("ends_at", "datetime"),
    ("change_type", "string"),
    ("reason", "string"),
    ("canceled_by", "string"),
)
_ITEM_FIELDS = (
    ("sku", "string"),
    ("variant", "string"),
    ("category", "string"),
    ("discount_amount", "number"),
)

Fields = dict[str, Any]


def order_fields(order: object, amount: str) -> Fields:
    """Return the wire properties of an order; ``amount`` is ``"always"`` or ``"with_currency"``."""
    if not isinstance(order, Order):
        raise ValidationError("order must be a cekat_event_sdk.Order")
    fields = _collect(order, _ORDER_FIELDS, "order")
    if order.amount is not None and (amount == "always" or "currency" in fields):
        fields["amount"] = _number(order.amount, "order.amount")
    if order.items is not None:
        if isinstance(order.items, (str, bytes)) or not isinstance(order.items, Sequence):
            raise ValidationError("order.items must be a list of cekat_event_sdk.Item")
        if order.items:
            fields["items"] = [_item(item, index) for index, item in enumerate(order.items)]
    return fields


def subscription_fields(subscription: object, *, with_trial: bool = False) -> Fields:
    """Return the wire properties of a subscription."""
    if not isinstance(subscription, Subscription):
        raise ValidationError("subscription must be a cekat_event_sdk.Subscription")
    fields = _collect(subscription, _SUBSCRIPTION_FIELDS, "subscription")
    if subscription.amount is not None and "currency" in fields:
        fields["amount"] = _number(subscription.amount, "subscription.amount")
    if with_trial:
        if not isinstance(subscription.is_trial, bool):
            raise ValidationError("subscription.is_trial must be a bool")
        fields["is_trial"] = subscription.is_trial
    return fields


def require(event_key: str, fields: Fields, *required: str) -> Fields:
    """Raise unless every required field (``"a|b"`` means either) is present."""
    for name in required:
        if not any(alternative in fields for alternative in name.split("|")):
            raise ValidationError(f"{event_key} requires {name.replace('|', ' or ')}")
    return fields


def with_typed_fields(fields: Fields, event: Event) -> Event:
    """Merge typed fields into the event's properties; a repeated typed key is an error."""
    # Anything else is returned unchanged so ordinary event validation reports it.
    if not isinstance(event, Event):
        return event
    if event.properties is not None and not isinstance(event.properties, Mapping):
        return event
    properties = dict(event.properties or {})
    for key in fields:
        if key in properties:
            raise ValidationError(f'properties must not contain "{key}"; set it on the typed input')
    properties.update(fields)
    return replace(event, properties=properties)


def _item(item: object, index: int) -> Fields:
    path = f"order.items[{index}]"
    if not isinstance(item, Item):
        raise ValidationError(f"{path} must be a cekat_event_sdk.Item")
    for name in ("product_id", "name"):
        if not isinstance(getattr(item, name), str):
            raise ValidationError(f"{path}.{name} must be a string")
    line: Fields = {
        "product_id": item.product_id,
        "name": item.name,
        "quantity": _number(item.quantity, f"{path}.quantity"),
        "price": _number(item.price, f"{path}.price"),
    }
    line.update(_collect(item, _ITEM_FIELDS, path))
    return line


def _collect(value: object, table: tuple[tuple[str, str], ...], path: str) -> Fields:
    fields: Fields = {}
    for name, kind in table:
        field = getattr(value, name)
        if field is None:
            continue
        at = f"{path}.{name}"
        if kind == "string":
            if not isinstance(field, str):
                raise ValidationError(f"{at} must be a string")
            if field.strip():
                fields[name] = field
        elif kind == "number":
            if _number(field, at) != 0:
                fields[name] = field
        elif kind == "integer":
            if isinstance(field, bool) or not isinstance(field, int):
                raise ValidationError(f"{at} must be an integer")
            if field != 0:
                fields[name] = field
        else:
            fields[name] = _datetime(field, at)
    return fields


def _number(value: object, path: str) -> Number:
    if isinstance(value, bool) or not isinstance(value, (int, float, Decimal)):
        raise ValidationError(f"{path} must be a finite number")
    if isinstance(value, Decimal) and not value.is_finite():
        raise ValidationError(f"{path} must be a finite number")
    if isinstance(value, float) and not math.isfinite(value):
        raise ValidationError(f"{path} must be a finite number")
    return value


def _datetime(value: object, path: str) -> str:
    if not isinstance(value, datetime):
        raise ValidationError(f"{path} must be a datetime")
    if value.tzinfo is None or value.utcoffset() is None:
        raise ValidationError(f"{path} must be timezone-aware")
    try:
        utc = value.astimezone(timezone.utc)
    except OverflowError:
        raise ValidationError(f"{path} must be between years 0001 and 9999") from None
    return utc.strftime("%Y-%m-%dT%H:%M:%S.") + f"{utc.microsecond // 1000:03d}Z"


_ORDER_CALLS = {
    "created": ("order_created", "always", ("order_id", "amount", "currency")),
    "paid": ("order_paid", "always", ("order_id", "amount", "currency")),
    "canceled": ("order_canceled", "with_currency", ("order_id",)),
    "refunded": ("order_refunded", "always", ("order_id", "refund_id", "amount", "currency")),
}
_SUBSCRIPTION_CALLS = {
    "started": ("subscription_started", True, ("subscription_id", "plan|plan_id")),
    "changed": ("subscription_changed", False, ("subscription_id", "plan|plan_id")),
    "canceled": ("subscription_canceled", False, ("subscription_id",)),
}


def _order_event(call: str, order: object) -> tuple[str, Fields]:
    event_key, amount, required = _ORDER_CALLS[call]
    return event_key, require(event_key, order_fields(order, amount), *required)


def _subscription_event(call: str, subscription: object) -> tuple[str, Fields]:
    event_key, with_trial, required = _SUBSCRIPTION_CALLS[call]
    return event_key, require(event_key, subscription_fields(subscription, with_trial=with_trial), *required)


Track = Callable[[str, Fields, Event], Acknowledgement]
AsyncTrack = Callable[[str, Fields, Event], Awaitable[Acknowledgement]]


class Orders:
    """Order events: created, paid, canceled and refunded."""

    def __init__(self, track: Track) -> None:
        self._track = track

    def created(self, order: Order, event: Event) -> Acknowledgement:
        """An order was placed and is waiting for payment."""
        return self._track(*_order_event("created", order), event)

    def paid(self, order: Order, event: Event) -> Acknowledgement:
        """An order was paid. This is the revenue event."""
        return self._track(*_order_event("paid", order), event)

    def canceled(self, order: Order, event: Event) -> Acknowledgement:
        """An unpaid order expired or was cancelled."""
        return self._track(*_order_event("canceled", order), event)

    def refunded(self, order: Order, event: Event) -> Acknowledgement:
        """All or part of a paid order was refunded. Send one event per refund."""
        return self._track(*_order_event("refunded", order), event)


class Subscriptions:
    """Subscription events: started, changed and canceled."""

    def __init__(self, track: Track) -> None:
        self._track = track

    def started(self, subscription: Subscription, event: Event) -> Acknowledgement:
        """A subscription started, including a free trial (``is_trial=True``)."""
        return self._track(*_subscription_event("started", subscription), event)

    def changed(self, subscription: Subscription, event: Event) -> Acknowledgement:
        """A subscription changed plan."""
        return self._track(*_subscription_event("changed", subscription), event)

    def canceled(self, subscription: Subscription, event: Event) -> Acknowledgement:
        """A subscription was cancelled; set ``ends_at`` for a cancellation at period end."""
        return self._track(*_subscription_event("canceled", subscription), event)


class AsyncOrders:
    """Order events for :class:`AsyncClient`."""

    def __init__(self, track: AsyncTrack) -> None:
        self._track = track

    async def created(self, order: Order, event: Event) -> Acknowledgement:
        return await self._track(*_order_event("created", order), event)

    async def paid(self, order: Order, event: Event) -> Acknowledgement:
        return await self._track(*_order_event("paid", order), event)

    async def canceled(self, order: Order, event: Event) -> Acknowledgement:
        return await self._track(*_order_event("canceled", order), event)

    async def refunded(self, order: Order, event: Event) -> Acknowledgement:
        return await self._track(*_order_event("refunded", order), event)


class AsyncSubscriptions:
    """Subscription events for :class:`AsyncClient`."""

    def __init__(self, track: AsyncTrack) -> None:
        self._track = track

    async def started(self, subscription: Subscription, event: Event) -> Acknowledgement:
        return await self._track(*_subscription_event("started", subscription), event)

    async def changed(self, subscription: Subscription, event: Event) -> Acknowledgement:
        return await self._track(*_subscription_event("changed", subscription), event)

    async def canceled(self, subscription: Subscription, event: Event) -> Acknowledgement:
        return await self._track(*_subscription_event("canceled", subscription), event)
