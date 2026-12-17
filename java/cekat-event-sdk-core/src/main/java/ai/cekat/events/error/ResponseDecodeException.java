package ai.cekat.events.error;

/**
 * Cekat returned HTTP 200 but the body was not a valid success envelope, exceeded 65,536 bytes, or could not be read.
 * The event was received; it is never retried.
 */
public final class ResponseDecodeException extends CekatException {
    private static final long serialVersionUID = 1L;

    private final int statusCode;
    private final byte[] rawBody;
    private final int attempts;

    /**
     * Creates a response decode exception.
     *
     * @param message safe message
     * @param rawBody retained response bytes
     * @param attempts attempts made
     * @param cause decode or read failure, or {@code null}
     */
    public ResponseDecodeException(String message, byte[] rawBody, int attempts, Throwable cause) {
        this(message, 200, rawBody, attempts, cause);
    }

    /**
     * Creates a response decode exception for a 2xx status.
     *
     * @param message safe message
     * @param statusCode the 2xx status of the response
     * @param rawBody retained response bytes
     * @param attempts attempts made
     * @param cause decode or read failure, or {@code null}
     */
    public ResponseDecodeException(String message, int statusCode, byte[] rawBody, int attempts, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
        this.rawBody = rawBody.clone();
        this.attempts = attempts;
    }

    /**
     * Returns the 2xx status of the response that could not be decoded.
     *
     * @return the status code
     */
    public int statusCode() {
        return statusCode;
    }

    /**
     * Returns a copy of the retained response bytes.
     *
     * @return body bytes
     */
    public byte[] rawBody() {
        return rawBody.clone();
    }

    @Override
    public int attempts() {
        return attempts;
    }

    @Override
    public boolean deliveryOutcomeUnknown() {
        return false;
    }
}
