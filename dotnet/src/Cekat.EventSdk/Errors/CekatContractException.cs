using System.Net;

namespace Cekat.EventSdk;

/// <summary>HTTP 422: the event breaks its contract. Nothing was stored; fix the data and send again. Never retried.</summary>
public sealed class CekatContractException : CekatApiException
{
    internal CekatContractException(string message, string? code, IReadOnlyList<Issue> errors, byte[] rawBody, int attempts)
        : base(HttpStatusCode.UnprocessableContent, message, code, rawBody, attempts)
    {
        Errors = errors;
    }

    /// <summary>Every invalid property, in the order Cekat reported them.</summary>
    public IReadOnlyList<Issue> Errors { get; }
}
