package ai.cekat.events.error;

import ai.cekat.events.Issue;
import java.util.List;

/** HTTP 422: the event breaks its contract. Nothing was stored; fix the data and send again. Never retried. */
public final class ContractException extends ApiException {
    private static final long serialVersionUID = 1L;

    /** Every invalid property, in the order Cekat reported them. */
    private final transient List<Issue> errors;

    /**
     * Creates the exception.
     *
     * @param message the server's error text, or the HTTP reason phrase
     * @param serverCode the server's error code, or {@code null}
     * @param errors every invalid property
     * @param rawBody the bounded response body
     * @param attempts the number of requests made
     */
    public ContractException(String message, String serverCode, List<Issue> errors, byte[] rawBody, int attempts) {
        super(message, 422, serverCode, rawBody, attempts);
        this.errors = List.copyOf(errors);
    }

    /**
     * Returns every invalid property, in the order Cekat reported them.
     *
     * @return the issues
     */
    public List<Issue> errors() {
        return errors;
    }
}
