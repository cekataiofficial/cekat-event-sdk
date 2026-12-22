"""Cekat event SDK for Python backends."""

from ._version import __version__
from .async_client import AsyncClient
from .client import Client
from .context import current_visitor_id, extract_visitor_id, visitor_from_request, visitor_scope
from .errors import (
    ApiError,
    AuthenticationError,
    CekatError,
    ContractError,
    EventDefinitionNotFoundError,
    HttpError,
    ResponseDecodeError,
    TransportError,
    ValidationError,
)
from .models import Acknowledgement, Event, Issue
from .orders import (
    AsyncOrders,
    AsyncSubscriptions,
    BillingInterval,
    Item,
    Order,
    Orders,
    PaymentMethod,
    PurchaseType,
    SalesChannel,
    Subscription,
    Subscriptions,
)

__all__ = [
    "Acknowledgement",
    "ApiError",
    "AsyncClient",
    "AsyncOrders",
    "AsyncSubscriptions",
    "AuthenticationError",
    "BillingInterval",
    "CekatError",
    "Client",
    "ContractError",
    "Event",
    "EventDefinitionNotFoundError",
    "HttpError",
    "Issue",
    "Item",
    "Order",
    "Orders",
    "PaymentMethod",
    "PurchaseType",
    "ResponseDecodeError",
    "SalesChannel",
    "Subscription",
    "Subscriptions",
    "TransportError",
    "ValidationError",
    "__version__",
    "current_visitor_id",
    "extract_visitor_id",
    "visitor_from_request",
    "visitor_scope",
]
