namespace Cekat.EventSdk;

/// <summary>
/// The typed input of an order event. Amounts are in major units (150000 for Rp150.000, 12.50 for $12.50).
/// Dates are sent in UTC. Unset, blank and zero optional values are left out.
/// </summary>
public sealed record Order
{
    /// <summary>Your order ID. Cekat derives the event ID from it, so a resend is stored once.</summary>
    public required string OrderId { get; init; }

    /// <summary>The order total in major units. Required on created, paid and refunded; 0 records a free order.</summary>
    public decimal? Amount { get; init; }

    /// <summary>The ISO 4217 currency code. Required on created, paid and refunded.</summary>
    public string? Currency { get; init; }

    /// <summary>A display number, when it differs from the order ID.</summary>
    public string? OrderNumber { get; init; }

    /// <summary>The total before discounts, shipping and tax.</summary>
    public decimal? Subtotal { get; init; }

    /// <summary>The total discount.</summary>
    public decimal? DiscountAmount { get; init; }

    /// <summary>The shipping charge.</summary>
    public decimal? ShippingAmount { get; init; }

    /// <summary>The tax charged.</summary>
    public decimal? TaxAmount { get; init; }

    /// <summary>The coupon applied.</summary>
    public string? CouponCode { get; init; }

    /// <summary>The product name, when there is a single product and no items.</summary>
    public string? ProductName { get; init; }

    /// <summary>One line per product; credits of a top-up are the quantity.</summary>
    public IReadOnlyList<Item>? Items { get; init; }

    /// <summary>What was bought; see <see cref="PurchaseType"/>.</summary>
    public string? PurchaseType { get; init; }

    /// <summary>Where it was sold; see <see cref="SalesChannel"/>.</summary>
    public string? SalesChannel { get; init; }

    /// <summary>How it was paid; see <see cref="PaymentMethod"/>.</summary>
    public string? PaymentMethod { get; init; }

    /// <summary>The payment provider, such as xendit or midtrans.</summary>
    public string? PaymentProvider { get; init; }

    /// <summary>When an unpaid order must be paid.</summary>
    public DateTimeOffset? PaymentDueAt { get; init; }

    /// <summary>The subscription this charge belongs to.</summary>
    public string? SubscriptionId { get; init; }

    /// <summary>The subscription plan ID.</summary>
    public string? PlanId { get; init; }

    /// <summary>The subscription plan name.</summary>
    public string? Plan { get; init; }

    /// <summary>The billing interval; see <see cref="BillingInterval"/>.</summary>
    public string? BillingInterval { get; init; }

    /// <summary>The number of intervals per charge, such as 3 for quarterly with month.</summary>
    public int? BillingIntervalCount { get; init; }

    /// <summary>The start of the billed period.</summary>
    public DateTimeOffset? PeriodStart { get; init; }

    /// <summary>The end of the billed period.</summary>
    public DateTimeOffset? PeriodEnd { get; init; }

    /// <summary>The refund ID. Required on refunded, one per refund.</summary>
    public string? RefundId { get; init; }

    /// <summary>Why the order was refunded or cancelled.</summary>
    public string? Reason { get; init; }

    /// <summary>Who cancelled: customer, merchant or system.</summary>
    public string? CanceledBy { get; init; }
}
