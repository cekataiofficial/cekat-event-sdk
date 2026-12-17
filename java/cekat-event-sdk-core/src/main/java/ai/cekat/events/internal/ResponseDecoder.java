package ai.cekat.events.internal;

import ai.cekat.events.Acknowledgement;
import ai.cekat.events.Issue;
import ai.cekat.events.error.ApiException;
import ai.cekat.events.error.AuthenticationException;
import ai.cekat.events.error.ContractException;
import ai.cekat.events.error.EventDefinitionNotFoundException;
import ai.cekat.events.error.ResponseDecodeException;
import ai.cekat.events.transport.TransportResponse;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Maps a received response to an acknowledgement or a typed exception. Not public API. */
public final class ResponseDecoder {
    private ResponseDecoder() {
    }

    /**
     * Decodes a response.
     *
     * @param response received response
     * @param attempts attempts made
     * @return the acknowledgement for a valid 200
     */
    public static Acknowledgement decode(TransportResponse response, int attempts) {
        byte[] body = response.body();
        if (response.statusCode() >= 200 && response.statusCode() < 300) {
            return acknowledgement(response, body, attempts);
        }
        String text = new String(body, StandardCharsets.UTF_8);
        String message = HttpStatusText.forStatus(response.statusCode());
        String code = null;
        Object parsed = parseOrNull(text);
        if (parsed instanceof Map<?, ?> envelope && Boolean.FALSE.equals(envelope.get("success"))
                && envelope.get("error") instanceof String error && !error.isEmpty()
                && (!envelope.containsKey("code") || envelope.get("code") instanceof String)) {
            message = error;
            code = (String) envelope.get("code");
        }
        throw switch (response.statusCode()) {
            case 401 -> new AuthenticationException(message, code, body, attempts);
            case 404 -> new EventDefinitionNotFoundException(message, code, body, attempts);
            case 422 -> new ContractException(message, code,
                    issues(parsed instanceof Map<?, ?> envelope ? envelope.get("errors") : null), body, attempts);
            default -> new ApiException(message, response.statusCode(), code, body, attempts);
        };
    }

    private static Acknowledgement acknowledgement(TransportResponse response, byte[] body, int attempts) {
        if (response.bodyReadFailure() != null) {
            throw new ResponseDecodeException("response body could not be read", response.statusCode(), body, attempts,
                    response.bodyReadFailure());
        }
        if (response.bodyTruncated()) {
            throw new ResponseDecodeException("response body exceeds 65536 bytes", response.statusCode(), body, attempts, null);
        }
        Object parsed;
        try {
            parsed = Json.parse(new String(body, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException invalid) {
            throw new ResponseDecodeException("response body is not valid JSON", response.statusCode(), body, attempts, invalid);
        }
        if (parsed instanceof Map<?, ?> envelope && Boolean.TRUE.equals(envelope.get("success"))
                && envelope.get("data") instanceof Map<?, ?> data && Boolean.TRUE.equals(data.get("success"))
                && data.get("message") instanceof String message && !message.isEmpty()
                && data.get("event_key") instanceof String eventKey && !eventKey.isEmpty()
                && data.get("validated_properties") instanceof List<?> properties
                && properties.stream().allMatch(String.class::isInstance)) {
            String eventId = data.get("event_id") instanceof String id && !id.isEmpty() ? id : null;
            Integer contractVersion = data.get("contract_version") instanceof BigDecimal version ? intOrNull(version) : null;
            return new Acknowledgement(message, eventKey, properties.stream().map(String.class::cast).toList(), body, eventId,
                    Boolean.TRUE.equals(data.get("duplicate")), contractVersion, issues(data.get("warnings")));
        }
        throw new ResponseDecodeException("response body is not a valid success envelope", response.statusCode(), body, attempts, null);
    }

    private static Integer intOrNull(BigDecimal value) {
        try {
            int version = value.intValueExact();
            return version >= 0 ? version : null;
        } catch (ArithmeticException notAnInteger) {
            return null;
        }
    }

    /** Reads a list of issues; entries without a string code and message are skipped. */
    private static List<Issue> issues(Object value) {
        List<Issue> issues = new ArrayList<>();
        if (!(value instanceof List<?> entries)) {
            return issues;
        }
        for (Object entry : entries) {
            if (entry instanceof Map<?, ?> issue && issue.get("code") instanceof String code && issue.get("message") instanceof String text) {
                issues.add(new Issue(code, string(issue.get("property")), string(issue.get("expected")), string(issue.get("received")),
                        string(issue.get("hint")), text));
            }
        }
        return issues;
    }

    private static String string(Object value) {
        return value instanceof String text ? text : null;
    }

    private static Object parseOrNull(String text) {
        try {
            return Json.parse(text);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }
}
