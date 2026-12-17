namespace Cekat.EventSdk;

/// <summary>The typed input of a subscription event. Revenue is always an order_paid event.</summary>
public sealed record Subscription
{
    /// <summary>Your subscription ID.</summary>
    public required string SubscriptionId { get; init; }

    /// <summary>The plan ID. Starts and changes require it or <see cref="Plan"/>.</summary>
    public string? PlanId { get; init; }

    /// <summary>The plan name. Starts and changes require it or <see cref="PlanId"/>.</summary>
    public string? Plan { get; init; }

    /// <summary>The plan ID before a change.</summary>
    public string? PreviousPlanId { get; init; }

    /// <summary>The plan name before a change.</summary>
    public string? PreviousPlan { get; init; }

    /// <summary>The recurring price in major units; sent only together with a currency.</summary>
    public decimal? Amount { get; init; }

    /// <summary>The ISO 4217 currency code.</summary>
    public string? Currency { get; init; }

    /// <summary>Where it was sold; see <see cref="SalesChannel"/>.</summary>
    public string? SalesChannel { get; init; }

    /// <summary>The billing interval; see <see cref="BillingInterval"/>.</summary>
    public string? BillingInterval { get; init; }

    /// <summary>The number of intervals per charge.</summary>
    public int? BillingIntervalCount { get; init; }

    /// <summary>Whether the subscription starts with a free trial. Always sent on starts.</summary>
    public bool IsTrial { get; init; }

    /// <summary>When the free trial ends.</summary>
    public DateTimeOffset? TrialEndsAt { get; init; }

    /// <summary>When a cancelled subscription ends.</summary>
    public DateTimeOffset? EndsAt { get; init; }

    /// <summary>upgrade, downgrade or other.</summary>
    public string? ChangeType { get; init; }

    /// <summary>Why the subscription changed or was cancelled.</summary>
    public string? Reason { get; init; }

    /// <summary>Who cancelled: customer, merchant or system.</summary>
    public string? CanceledBy { get; init; }
}
