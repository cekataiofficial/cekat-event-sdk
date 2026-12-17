"""Immutable event input and acknowledgement values."""

from __future__ import annotations

from collections.abc import Mapping
from dataclasses import dataclass
from datetime import datetime
from typing import Any


@dataclass(frozen=True, slots=True)
class Event:
    """An identity-bearing event. At least one of ``email`` or ``phone_number`` must be nonblank.

    ``properties`` values may be ``None``, ``bool``, ``str``, finite ``int``/``float``/``Decimal``,
    lists, tuples, and dicts with ``str`` keys. Integers must be within ±(2**53 - 1).

    ``occurred_at`` must be timezone-aware and defaults to the call time. Cekat assigns the event ID.
    """

    email: str | None = None
    phone_number: str | None = None
    contact_name: str | None = None
    visitor_id: str | None = None
    properties: Mapping[str, Any] | None = None
    occurred_at: datetime | None = None


@dataclass(frozen=True, slots=True)
class Issue:
    """A remark about one property: a contract violation (in a ContractError) or a warning."""

    code: str
    message: str
    property: str | None = None
    expected: str | None = None
    received: str | None = None
    hint: str | None = None


@dataclass(frozen=True, slots=True)
class Acknowledgement:
    """Cekat accepted the event for asynchronous processing.

    This does not confirm durable storage, identity resolution, delivery completion, or analytics
    availability.
    """

    success: bool
    message: str
    event_key: str
    validated_properties: tuple[str, ...]
    raw_body: bytes
    #: The event ID Cekat assigned; derived from the order, refund or subscription ID for typed events.
    event_id: str | None = None
    #: True when Cekat already had this event and did not store it again. Still a success.
    duplicate: bool = False
    #: The contract version the event was checked against, for order and subscription events.
    contract_version: int | None = None
    #: Remarks that did not reject the event, such as a missing recommended property.
    warnings: tuple[Issue, ...] = ()
