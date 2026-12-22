<?php

declare(strict_types=1);

namespace Cekat\EventSdk;

/**
 * The typed input of an order event. Use named arguments.
 *
 * Amounts are numbers in major units (150000 for Rp150.000, 12.5 for $12.50). amount is required
 * on created, paid and refunded, so 0 records a free order. Dates are sent in UTC. Unset, blank and
 * zero optional fields are left out. The constants of PurchaseType, SalesChannel, PaymentMethod and
 * BillingInterval are the values Cekat reports on; any string is accepted.
 */
final readonly class Order
{
    /**
     * @param list<Item>|null $items One line per product; credits of a top-up are the quantity.
     */
    public function __construct(
        public string $orderId,
        public int|float|null $amount = null,
        public ?string $currency = null,
        public ?string $orderNumber = null,
        public int|float|null $subtotal = null,
        public int|float|null $discountAmount = null,
        public int|float|null $shippingAmount = null,
        public int|float|null $taxAmount = null,
        public ?string $couponCode = null,
        public ?string $productName = null,
        public ?array $items = null,
        public ?string $purchaseType = null,
        public ?string $salesChannel = null,
        public ?string $paymentMethod = null,
        public ?string $paymentProvider = null,
        public ?\DateTimeInterface $paymentDueAt = null,
        public ?string $subscriptionId = null,
        public ?string $planId = null,
        public ?string $plan = null,
        public ?string $billingInterval = null,
        public ?int $billingIntervalCount = null,
        public ?\DateTimeInterface $periodStart = null,
        public ?\DateTimeInterface $periodEnd = null,
        public ?string $refundId = null,
        public ?string $reason = null,
        public ?string $canceledBy = null,
    ) {}
}
