<?php

declare(strict_types=1);

namespace Cekat\EventSdk;

/** Billing intervals of a subscription. */
final class BillingInterval
{
    public const DAY = 'day';
    public const WEEK = 'week';
    public const MONTH = 'month';
    public const YEAR = 'year';

    private function __construct() {}
}
