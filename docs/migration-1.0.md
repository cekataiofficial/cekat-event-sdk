# Migrating to 1.0

SDK 1.0 sends events to `POST /api/v2/events/ingest`, where order and subscription events have a typed contract that Cekat checks. SDK 0.x keeps working against `POST /api/events/ingest`; nothing breaks if you stay on 0.x, but 0.x order events are stored as unvalidated (`contract_version: 0`) and are not deduplicated.

Every SDK (Go, Node.js and Bun, Python, PHP, Java, .NET and Ruby) follows the same 1.0 contract; the Go example below shows the shape, and each language README shows its own spelling.

## What changes

| 0.x | 1.0 |
| --- | --- |
| `POST /api/events/ingest`, `200 OK` | `POST /api/v2/events/ingest`, `202 Accepted` (any 2xx is success) |
| `OrderCreated(ctx, amount, currency, event)`, `OrderPaid(ctx, amount, currency, event)` | `Orders.Created(ctx, cekat.Order{...}, event)`, `Orders.Paid(ctx, cekat.Order{...}, event)` |
| No cancel, refund or subscription methods | `Orders.Canceled`, `Orders.Refunded`, `Subscriptions.Started`, `Subscriptions.Changed`, `Subscriptions.Canceled` |
| `Event.EventID`, sent as `event_id` | Removed. Cekat derives the ID of order and subscription events from `order_id`, `refund_id` or `subscription_id` |
| `is_common` sent by the SDK | Removed. Cekat chooses the contract from `event_key` |
| An order event needed a tenant event definition | Not needed: the contract is built in |
| Amounts of `0` or less were dropped from analytics | `Amount: 0` is a free order and is stored as `0` |
| Invalid properties were accepted silently | HTTP 422, returned as `ContractError` with every invalid property |
| Retried or repeated orders were stored twice | Stored once; the repeat is acknowledged with `Duplicate: true` |
| `occurred_at` any time | Accepted within the last 24 hours and up to 1 hour ahead; older events return 422 |

## Platform requirements

1.0 drops runtimes that reached end of support, and the Go adapters require framework versions with security fixes. On an older runtime, stay on 0.x or upgrade first.

| SDK | 0.x | 1.0 |
| --- | --- | --- |
| Python | 3.10 or later | 3.11 or later |
| .NET | .NET 8 or later | .NET 10 or later |
| Go `middleware/echo` | Go 1.25, Echo v4.15.4 or later | Go 1.26, Echo v4.16.3 or later |
| Go `middleware/chi` | Go 1.23, Chi v5.3.2 or later | Go 1.24, Chi v5.4.0 or later |

## Go

```go
// 0.x
_, err := client.OrderPaid(ctx, 2235000, "IDR", cekat.Event{
    Email:      order.Email,
    EventID:    "order-paid-" + order.ID,
    Properties: map[string]any{"order_id": order.ID, "payment_method": "qris"},
})

// 1.0
_, err := client.Orders.Paid(ctx, cekat.Order{
    OrderID:       order.ID,
    Amount:        2235000,
    Currency:      "IDR",
    PurchaseType:  cekat.PurchaseOneTime,
    PaymentMethod: cekat.PaymentQRIS,
    Items:         []cekat.Item{{ProductID: "SKU-01", Name: "Kelas Bisnis Online", Quantity: 1, Price: 2235000}},
}, cekat.Event{Email: order.Email})
```

Move `order_id`, `payment_method` and the other order fields out of `Event.Properties` into the typed input: repeating a typed field in `Properties` is a validation error. Keep only your own extra fields in `Properties`; they are stored as sent. Handle the new error:

```go
var contractErr *cekat.ContractError
if errors.As(err, &contractErr) {
    for _, issue := range contractErr.Errors {
        log.Printf("%s: %s", issue.Property, issue.Message) // e.g. "items[1].price: items[1].price must be a number, but received string"
    }
}
```

`ContractError` is never retried: fix the data and send again. A 422 is not a duplicate risk, because nothing was stored.

## Which event to send

| Situation | Event |
| --- | --- |
| One-time purchase paid at checkout | `order_paid` with `purchase_type: one_time` |
| Order placed, paid later | `order_created`, then `order_paid` with the same `order_id` |
| Subscription paid at signup | `order_paid` with `purchase_type: subscription_new`, `subscription_id`, `plan_id`, `billing_interval` |
| Free trial, then first charge | `subscription_started` with `is_trial: true`; when it converts, `order_paid` with `purchase_type: subscription_new` |
| Renewal | `order_paid` with `purchase_type: subscription_renewal` and a new `order_id` |
| Upgrade or downgrade | `subscription_changed`; a proration charge is `order_paid` with `purchase_type: subscription_change` |
| Credit top-up | `order_paid` with `purchase_type: top_up`; the credits as `items[].quantity` |
| Refund | `order_refunded`, one per refund, with its own `refund_id` |

Revenue is always `order_paid`; subscription events describe the subscription's state and carry no revenue of their own.
