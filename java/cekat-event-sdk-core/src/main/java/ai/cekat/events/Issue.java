package ai.cekat.events;

/**
 * A remark about one property: a contract violation in a {@link ai.cekat.events.error.ContractException}, or a warning
 * in an {@link Acknowledgement}. Optional components are {@code null} when Cekat did not send them.
 *
 * @param code machine-readable issue code, such as {@code missing_required}
 * @param property the property path, such as {@code items[1].price}, or {@code null}
 * @param expected the expected type or format, or {@code null}
 * @param received the received type, or {@code null}
 * @param hint how to fix the value, or {@code null}
 * @param message a human-readable description
 */
public record Issue(String code, String property, String expected, String received, String hint, String message) {
}
