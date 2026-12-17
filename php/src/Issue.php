<?php

declare(strict_types=1);

namespace Cekat\EventSdk;

/**
 * A remark about one property: a contract violation in a ContractException, or a warning in an
 * Acknowledgement. Optional fields are null when Cekat did not send them.
 */
final readonly class Issue
{
    /**
     * @param string $code Machine-readable issue code, such as missing_required.
     * @param string|null $property The property path, such as items[1].price.
     * @param string|null $expected The expected type or format.
     * @param string|null $received The received type.
     * @param string|null $hint How to fix the value.
     */
    public function __construct(
        public string $code,
        public string $message,
        public ?string $property = null,
        public ?string $expected = null,
        public ?string $received = null,
        public ?string $hint = null,
    ) {}
}
