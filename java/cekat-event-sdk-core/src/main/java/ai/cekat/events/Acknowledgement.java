package ai.cekat.events;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Cekat accepted the event for asynchronous processing. This does not confirm durable storage, identity resolution,
 * delivery completion, or analytics availability.
 */
public final class Acknowledgement {
    private final String message;
    private final String eventKey;
    private final List<String> validatedProperties;
    private final byte[] rawBody;
    private final String eventId;
    private final boolean duplicate;
    private final Integer contractVersion;
    private final List<Issue> warnings;

    /**
     * Creates an acknowledgement without the v2 fields.
     *
     * @param message the server message
     * @param eventKey the accepted event key
     * @param validatedProperties the properties the server validated
     * @param rawBody the bounded response body
     */
    public Acknowledgement(String message, String eventKey, List<String> validatedProperties, byte[] rawBody) {
        this(message, eventKey, validatedProperties, rawBody, null, false, null, List.of());
    }

    /**
     * Creates an acknowledgement.
     *
     * @param message the server message
     * @param eventKey the accepted event key
     * @param validatedProperties the properties the server validated
     * @param rawBody the bounded response body
     * @param eventId the event ID Cekat assigned, or {@code null}
     * @param duplicate whether Cekat already had this event
     * @param contractVersion the contract version the event was checked against, or {@code null}
     * @param warnings remarks that did not reject the event
     */
    public Acknowledgement(String message, String eventKey, List<String> validatedProperties, byte[] rawBody, String eventId,
            boolean duplicate, Integer contractVersion, List<Issue> warnings) {
        this.message = message;
        this.eventKey = eventKey;
        this.validatedProperties = List.copyOf(validatedProperties);
        this.rawBody = rawBody.clone();
        this.eventId = eventId;
        this.duplicate = duplicate;
        this.contractVersion = contractVersion;
        this.warnings = List.copyOf(warnings);
    }

    /**
     * Always {@code true}; failures are reported as exceptions.
     *
     * @return {@code true}
     */
    public boolean success() {
        return true;
    }

    /**
     * Returns the server message.
     *
     * @return message
     */
    public String message() {
        return message;
    }

    /**
     * Returns the accepted event key.
     *
     * @return event key
     */
    public String eventKey() {
        return eventKey;
    }

    /**
     * Returns the property names the server validated.
     *
     * @return unmodifiable list
     */
    public List<String> validatedProperties() {
        return validatedProperties;
    }

    /**
     * Returns the event ID Cekat assigned; for order and subscription events it is derived from the order, refund or
     * subscription ID.
     *
     * @return the event ID, if the server sent one
     */
    public Optional<String> eventId() {
        return Optional.ofNullable(eventId);
    }

    /**
     * Returns whether Cekat already had this event and did not store it again. A duplicate is still a success.
     *
     * @return {@code true} for a duplicate
     */
    public boolean duplicate() {
        return duplicate;
    }

    /**
     * Returns the contract version the event was checked against, for order and subscription events.
     *
     * @return the contract version, if the server sent one
     */
    public OptionalInt contractVersion() {
        return contractVersion == null ? OptionalInt.empty() : OptionalInt.of(contractVersion);
    }

    /**
     * Returns remarks that did not reject the event, such as a missing recommended property.
     *
     * @return the warnings
     */
    public List<Issue> warnings() {
        return warnings;
    }

    /**
     * Returns a copy of the response body bytes.
     *
     * @return body bytes
     */
    public byte[] rawBody() {
        return rawBody.clone();
    }

    /**
     * Returns the response body decoded as UTF-8.
     *
     * @return body text
     */
    public String rawBodyText() {
        return new String(rawBody, StandardCharsets.UTF_8);
    }

    @Override
    public String toString() {
        return "Acknowledgement[eventKey=" + eventKey + ", message=" + message + ", validatedProperties=" + validatedProperties
                + ", eventId=" + eventId + ", duplicate=" + duplicate + ", contractVersion=" + contractVersion + ", warnings=" + warnings + "]";
    }
}
