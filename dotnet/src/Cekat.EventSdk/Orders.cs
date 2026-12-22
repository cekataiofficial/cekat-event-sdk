using Cekat.EventSdk.Internal;

namespace Cekat.EventSdk;

/// <summary>Order events (created, paid, canceled, refunded) with a typed contract that Cekat checks. Use <see cref="CekatClient.Orders"/>.</summary>
public sealed class Orders
{
    private readonly Func<string, Func<EventInput>, CancellationToken, Task<Acknowledgement>> _track;

    internal Orders(Func<string, Func<EventInput>, CancellationToken, Task<Acknowledgement>> track) => _track = track;

    /// <summary>An order was placed and is waiting for payment. Requires <see cref="Order.OrderId"/>, <see cref="Order.Amount"/> and <see cref="Order.Currency"/>.</summary>
    /// <param name="order">The order.</param>
    /// <param name="input">The contact identity, timestamp and extra properties.</param>
    /// <param name="cancellationToken">Cancels the request or retry delay.</param>
    /// <exception cref="CekatContractException">Cekat rejected the event as breaking its contract (HTTP 422).</exception>
    /// <exception cref="CekatException">The event was invalid, rejected, or could not be delivered.</exception>
    /// <exception cref="OperationCanceledException"><paramref name="cancellationToken"/> was cancelled.</exception>
    public Task<Acknowledgement> CreatedAsync(Order order, EventInput input, CancellationToken cancellationToken = default) =>
        Send("order_created", () => TypedFields.ForOrder(order, amountAlways: true), input, cancellationToken, "order_id", "amount", "currency");

    /// <summary>An order was paid; the revenue event. Requires <see cref="Order.OrderId"/>, <see cref="Order.Amount"/> and <see cref="Order.Currency"/>; an amount of 0 records a free order.</summary>
    /// <param name="order">The order.</param>
    /// <param name="input">The contact identity, timestamp and extra properties.</param>
    /// <param name="cancellationToken">Cancels the request or retry delay.</param>
    /// <exception cref="CekatContractException">Cekat rejected the event as breaking its contract (HTTP 422).</exception>
    /// <exception cref="CekatException">The event was invalid, rejected, or could not be delivered.</exception>
    /// <exception cref="OperationCanceledException"><paramref name="cancellationToken"/> was cancelled.</exception>
    public Task<Acknowledgement> PaidAsync(Order order, EventInput input, CancellationToken cancellationToken = default) =>
        Send("order_paid", () => TypedFields.ForOrder(order, amountAlways: true), input, cancellationToken, "order_id", "amount", "currency");

    /// <summary>An unpaid order expired or was cancelled. Requires <see cref="Order.OrderId"/>; the amount is sent only with a currency.</summary>
    /// <param name="order">The order.</param>
    /// <param name="input">The contact identity, timestamp and extra properties.</param>
    /// <param name="cancellationToken">Cancels the request or retry delay.</param>
    /// <exception cref="CekatContractException">Cekat rejected the event as breaking its contract (HTTP 422).</exception>
    /// <exception cref="CekatException">The event was invalid, rejected, or could not be delivered.</exception>
    /// <exception cref="OperationCanceledException"><paramref name="cancellationToken"/> was cancelled.</exception>
    public Task<Acknowledgement> CanceledAsync(Order order, EventInput input, CancellationToken cancellationToken = default) =>
        Send("order_canceled", () => TypedFields.ForOrder(order, amountAlways: false), input, cancellationToken, "order_id");

    /// <summary>All or part of a paid order was refunded. Requires <see cref="Order.OrderId"/>, <see cref="Order.RefundId"/>, <see cref="Order.Amount"/> and <see cref="Order.Currency"/>.</summary>
    /// <param name="order">The order.</param>
    /// <param name="input">The contact identity, timestamp and extra properties.</param>
    /// <param name="cancellationToken">Cancels the request or retry delay.</param>
    /// <exception cref="CekatContractException">Cekat rejected the event as breaking its contract (HTTP 422).</exception>
    /// <exception cref="CekatException">The event was invalid, rejected, or could not be delivered.</exception>
    /// <exception cref="OperationCanceledException"><paramref name="cancellationToken"/> was cancelled.</exception>
    public Task<Acknowledgement> RefundedAsync(Order order, EventInput input, CancellationToken cancellationToken = default) =>
        Send("order_refunded", () => TypedFields.ForOrder(order, amountAlways: true), input, cancellationToken, "order_id", "refund_id", "amount", "currency");

    private Task<Acknowledgement> Send(string eventKey, Func<List<KeyValuePair<string, object?>>> fields, EventInput input, CancellationToken cancellationToken, params string[] required) =>
        _track(eventKey, () => TypedFields.Merge(TypedFields.Require(eventKey, fields(), required), input), cancellationToken);
}
