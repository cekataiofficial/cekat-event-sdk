namespace Cekat.EventSdk;

/// <summary>Purchase types Cekat reports on. Any other string is accepted and grouped as other.</summary>
public static class PurchaseType
{
    /// <summary><c>one_time</c>.</summary>
    public const string OneTime = "one_time";

    /// <summary><c>subscription_new</c>.</summary>
    public const string SubscriptionNew = "subscription_new";

    /// <summary><c>subscription_renewal</c>.</summary>
    public const string SubscriptionRenewal = "subscription_renewal";

    /// <summary><c>subscription_change</c>.</summary>
    public const string SubscriptionChange = "subscription_change";

    /// <summary><c>top_up</c>.</summary>
    public const string TopUp = "top_up";
}
