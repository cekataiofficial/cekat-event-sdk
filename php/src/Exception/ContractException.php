<?php

declare(strict_types=1);

namespace Cekat\EventSdk\Exception;

use Cekat\EventSdk\Issue;

/**
 * HTTP 422: the event breaks its contract. Nothing was stored; fix the data and send again.
 * Never retried. $errors lists every invalid property, in the order Cekat reported them.
 */
final class ContractException extends ApiException
{
    /**
     * @param list<Issue> $errors
     * @param string $rawBody The first 65,536 bytes of the response body.
     */
    public function __construct(
        string $message,
        ?string $serverCode,
        public readonly array $errors,
        string $rawBody,
        int $attempts,
    ) {
        parent::__construct($message, 422, $serverCode, $rawBody, $attempts);
    }
}
