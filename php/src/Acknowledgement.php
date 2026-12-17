<?php

declare(strict_types=1);

namespace Cekat\EventSdk;

/**
 * Cekat accepted the event for asynchronous processing. This does not confirm durable
 * storage, identity resolution, delivery completion, or analytics availability.
 */
final readonly class Acknowledgement
{
    /**
     * @param list<string> $validatedProperties
     * @param string|null $eventId The event ID Cekat assigned; for order and subscription events it
     *                             is derived from the order, refund or subscription ID.
     * @param bool $duplicate Cekat already had this event and did not store it again. Still a success.
     * @param int|null $contractVersion The contract version the event was checked against.
     * @param list<Issue> $warnings Remarks that did not reject the event, such as a missing recommended property.
     */
    public function __construct(
        public bool $success,
        public string $message,
        public string $eventKey,
        public array $validatedProperties,
        public string $rawBody,
        public ?string $eventId = null,
        public bool $duplicate = false,
        public ?int $contractVersion = null,
        public array $warnings = [],
    ) {}
}
