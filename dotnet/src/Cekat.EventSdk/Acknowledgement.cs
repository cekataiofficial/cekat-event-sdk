namespace Cekat.EventSdk;

/// <summary>
/// Cekat accepted the event for asynchronous processing. This does not confirm durable storage,
/// identity resolution, or analytics availability.
/// </summary>
/// <param name="Success">Always <see langword="true"/>.</param>
/// <param name="Message">The server message.</param>
/// <param name="EventKey">The accepted event key.</param>
/// <param name="ValidatedProperties">The property names the server validated.</param>
/// <param name="RawBody">The response body.</param>
public sealed record Acknowledgement(
    bool Success,
    string Message,
    string EventKey,
    IReadOnlyList<string> ValidatedProperties,
    string RawBody)
{
    /// <summary>
    /// The event ID Cekat assigned. For order and subscription events it is derived from the order, refund or
    /// subscription ID.
    /// </summary>
    public string? EventId { get; init; }

    /// <summary>Cekat already had this event and did not store it again. A duplicate is still a success.</summary>
    public bool Duplicate { get; init; }

    /// <summary>The contract version the event was checked against, for order and subscription events.</summary>
    public int? ContractVersion { get; init; }

    /// <summary>Remarks that did not reject the event, such as a missing recommended property.</summary>
    public IReadOnlyList<Issue> Warnings { get; init; } = [];
}
