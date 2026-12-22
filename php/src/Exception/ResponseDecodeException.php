<?php

declare(strict_types=1);

namespace Cekat\EventSdk\Exception;

/**
 * Cekat returned a 2xx status but the body was not a valid success envelope, exceeded 65,536
 * bytes, or could not be read. The event was received; it is never retried.
 */
final class ResponseDecodeException extends CekatException
{
    public readonly bool $deliveryOutcomeUnknown;

    public function __construct(
        string $message,
        public readonly string $rawBody,
        public readonly int $attempts,
        ?\Throwable $previous = null,
        public readonly int $statusCode = 200,
    ) {
        parent::__construct($message, 0, $previous);
        $this->deliveryOutcomeUnknown = false;
    }
}
