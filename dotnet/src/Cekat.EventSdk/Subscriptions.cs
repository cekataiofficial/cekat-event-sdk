using Cekat.EventSdk.Internal;

namespace Cekat.EventSdk;

/// <summary>Subscription events (started, changed, canceled) with a typed contract that Cekat checks. Use <see cref="CekatClient.Subscriptions"/>.</summary>
public sealed class Subscriptions
{
    private readonly Func<string, Func<EventInput>, CancellationToken, Task<Acknowledgement>> _track;

    internal Subscriptions(Func<string, Func<EventInput>, CancellationToken, Task<Acknowledgement>> track) => _track = track;

    /// <summary>A subscription started, including a free trial (<see cref="Subscription.IsTrial"/>). Requires <see cref="Subscription.SubscriptionId"/> and a plan or plan ID.</summary>
    /// <param name="subscription">The subscription.</param>
    /// <param name="input">The contact identity, timestamp and extra properties.</param>
    /// <param name="cancellationToken">Cancels the request or retry delay.</param>
    /// <exception cref="CekatContractException">Cekat rejected the event as breaking its contract (HTTP 422).</exception>
    /// <exception cref="CekatException">The event was invalid, rejected, or could not be delivered.</exception>
    /// <exception cref="OperationCanceledException"><paramref name="cancellationToken"/> was cancelled.</exception>
    public Task<Acknowledgement> StartedAsync(Subscription subscription, EventInput input, CancellationToken cancellationToken = default) =>
        Send("subscription_started", () => TypedFields.ForSubscription(subscription, withTrial: true), input, cancellationToken, "subscription_id", "plan|plan_id");

    /// <summary>A subscription changed plan. Requires <see cref="Subscription.SubscriptionId"/> and a plan or plan ID.</summary>
    /// <param name="subscription">The subscription.</param>
    /// <param name="input">The contact identity, timestamp and extra properties.</param>
    /// <param name="cancellationToken">Cancels the request or retry delay.</param>
    /// <exception cref="CekatContractException">Cekat rejected the event as breaking its contract (HTTP 422).</exception>
    /// <exception cref="CekatException">The event was invalid, rejected, or could not be delivered.</exception>
    /// <exception cref="OperationCanceledException"><paramref name="cancellationToken"/> was cancelled.</exception>
    public Task<Acknowledgement> ChangedAsync(Subscription subscription, EventInput input, CancellationToken cancellationToken = default) =>
        Send("subscription_changed", () => TypedFields.ForSubscription(subscription, withTrial: false), input, cancellationToken, "subscription_id", "plan|plan_id");

    /// <summary>A subscription was cancelled; set <see cref="Subscription.EndsAt"/> for a cancellation at period end. Requires <see cref="Subscription.SubscriptionId"/>.</summary>
    /// <param name="subscription">The subscription.</param>
    /// <param name="input">The contact identity, timestamp and extra properties.</param>
    /// <param name="cancellationToken">Cancels the request or retry delay.</param>
    /// <exception cref="CekatContractException">Cekat rejected the event as breaking its contract (HTTP 422).</exception>
    /// <exception cref="CekatException">The event was invalid, rejected, or could not be delivered.</exception>
    /// <exception cref="OperationCanceledException"><paramref name="cancellationToken"/> was cancelled.</exception>
    public Task<Acknowledgement> CanceledAsync(Subscription subscription, EventInput input, CancellationToken cancellationToken = default) =>
        Send("subscription_canceled", () => TypedFields.ForSubscription(subscription, withTrial: false), input, cancellationToken, "subscription_id");

    private Task<Acknowledgement> Send(string eventKey, Func<List<KeyValuePair<string, object?>>> fields, EventInput input, CancellationToken cancellationToken, params string[] required) =>
        _track(eventKey, () => TypedFields.Merge(TypedFields.Require(eventKey, fields(), required), input), cancellationToken);
}
