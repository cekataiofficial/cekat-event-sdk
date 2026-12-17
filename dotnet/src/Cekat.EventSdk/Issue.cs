namespace Cekat.EventSdk;

/// <summary>
/// A remark about one property: a contract violation in a <see cref="CekatContractException"/>, or a warning in an
/// <see cref="Acknowledgement"/>. Optional values are <see langword="null"/> when Cekat did not send them.
/// </summary>
/// <param name="Code">A machine-readable issue code, such as <c>missing_required</c>.</param>
/// <param name="Message">A human-readable description.</param>
/// <param name="Property">The property path, such as <c>items[1].price</c>.</param>
/// <param name="Expected">The expected type or format.</param>
/// <param name="Received">The received type.</param>
/// <param name="Hint">How to fix the value.</param>
public sealed record Issue(string Code, string Message, string? Property = null, string? Expected = null, string? Received = null, string? Hint = null);
