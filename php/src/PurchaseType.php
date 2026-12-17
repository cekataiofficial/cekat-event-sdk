<?php

declare(strict_types=1);

namespace Cekat\EventSdk;

/** Purchase types Cekat reports on. Any other string is accepted and grouped as other. */
final class PurchaseType
{
    public const ONE_TIME = 'one_time';
    public const SUBSCRIPTION_NEW = 'subscription_new';
    public const SUBSCRIPTION_RENEWAL = 'subscription_renewal';
    public const SUBSCRIPTION_CHANGE = 'subscription_change';
    public const TOP_UP = 'top_up';

    private function __construct() {}
}
