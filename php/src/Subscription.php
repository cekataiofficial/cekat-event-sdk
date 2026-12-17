<?php

declare(strict_types=1);

namespace Cekat\EventSdk;

/**
 * The typed input of a subscription event. Use named arguments. Revenue is always an order_paid event.
 */
final readonly class Subscription
{
    public function __construct(
        public string $subscriptionId,
        public ?string $planId = null,
        public ?string $plan = null,
        public ?string $previousPlanId = null,
        public ?string $previousPlan = null,
        public int|float|null $amount = null,
        public ?string $currency = null,
        public ?string $salesChannel = null,
        public ?string $billingInterval = null,
        public ?int $billingIntervalCount = null,
        public bool $isTrial = false,
        public ?\DateTimeInterface $trialEndsAt = null,
        public ?\DateTimeInterface $endsAt = null,
        public ?string $changeType = null,
        public ?string $reason = null,
        public ?string $canceledBy = null,
    ) {}
}
