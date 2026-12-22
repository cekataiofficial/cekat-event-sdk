<?php

declare(strict_types=1);

namespace Cekat\EventSdk;

/** Sales channels Cekat reports on. Any other string is accepted. */
final class SalesChannel
{
    public const WHATSAPP = 'whatsapp';
    public const WEBSITE = 'website';
    public const APP = 'app';
    public const MARKETPLACE = 'marketplace';
    public const OFFLINE = 'offline';
    public const OTHER = 'other';

    private function __construct() {}
}
