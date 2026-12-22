<?php

declare(strict_types=1);

namespace Cekat\EventSdk\Internal;

use Cekat\EventSdk\EventInput;
use Cekat\EventSdk\Exception\ValidationException;
use Cekat\EventSdk\Item;
use Cekat\EventSdk\Order;
use Cekat\EventSdk\Subscription;

/**
 * Turns typed order and subscription inputs into wire properties.
 *
 * Unset, blank and zero optional fields are left out; amount follows its own rule. Cekat checks
 * everything else, so the SDK checks only presence of required fields and PHP types.
 *
 * @internal
 */
final class TypedFields
{
    private const ORDER = [
        ['orderId', 'order_id', 'string'],
        ['currency', 'currency', 'string'],
        ['orderNumber', 'order_number', 'string'],
        ['subtotal', 'subtotal', 'number'],
        ['discountAmount', 'discount_amount', 'number'],
        ['shippingAmount', 'shipping_amount', 'number'],
        ['taxAmount', 'tax_amount', 'number'],
        ['couponCode', 'coupon_code', 'string'],
        ['productName', 'product_name', 'string'],
        ['purchaseType', 'purchase_type', 'string'],
        ['salesChannel', 'sales_channel', 'string'],
        ['paymentMethod', 'payment_method', 'string'],
        ['paymentProvider', 'payment_provider', 'string'],
        ['paymentDueAt', 'payment_due_at', 'datetime'],
        ['subscriptionId', 'subscription_id', 'string'],
        ['planId', 'plan_id', 'string'],
        ['plan', 'plan', 'string'],
        ['billingInterval', 'billing_interval', 'string'],
        ['billingIntervalCount', 'billing_interval_count', 'integer'],
        ['periodStart', 'period_start', 'datetime'],
        ['periodEnd', 'period_end', 'datetime'],
        ['refundId', 'refund_id', 'string'],
        ['reason', 'reason', 'string'],
        ['canceledBy', 'canceled_by', 'string'],
    ];

    private const SUBSCRIPTION = [
        ['subscriptionId', 'subscription_id', 'string'],
        ['planId', 'plan_id', 'string'],
        ['plan', 'plan', 'string'],
        ['previousPlanId', 'previous_plan_id', 'string'],
        ['previousPlan', 'previous_plan', 'string'],
        ['currency', 'currency', 'string'],
        ['salesChannel', 'sales_channel', 'string'],
        ['billingInterval', 'billing_interval', 'string'],
        ['billingIntervalCount', 'billing_interval_count', 'integer'],
        ['trialEndsAt', 'trial_ends_at', 'datetime'],
        ['endsAt', 'ends_at', 'datetime'],
        ['changeType', 'change_type', 'string'],
        ['reason', 'reason', 'string'],
        ['canceledBy', 'canceled_by', 'string'],
    ];

    private const ITEM = [
        ['sku', 'sku', 'string'],
        ['variant', 'variant', 'string'],
        ['category', 'category', 'string'],
        ['discountAmount', 'discount_amount', 'number'],
    ];

    /**
     * Returns the wire properties of an order. With $amountAlways the amount is sent whenever it
     * is set (created, paid, refunded); otherwise only together with a currency (canceled).
     *
     * @return array<string, mixed>
     */
    public static function order(Order $order, bool $amountAlways): array
    {
        $fields = self::collect($order, self::ORDER, 'order');
        if ($order->amount !== null && ($amountAlways || isset($fields['currency']))) {
            $fields['amount'] = self::number($order->amount, 'order.amount');
        }
        if ($order->items !== null) {
            if (!array_is_list($order->items)) {
                throw new ValidationException('order.items must be a list of Cekat\EventSdk\Item');
            }
            if ($order->items !== []) {
                $fields['items'] = array_map(self::item(...), $order->items, array_keys($order->items));
            }
        }

        return $fields;
    }

    /**
     * Returns the wire properties of a subscription; is_trial is sent only when $withTrial.
     *
     * @return array<string, mixed>
     */
    public static function subscription(Subscription $subscription, bool $withTrial): array
    {
        $fields = self::collect($subscription, self::SUBSCRIPTION, 'subscription');
        if ($subscription->amount !== null && isset($fields['currency'])) {
            $fields['amount'] = self::number($subscription->amount, 'subscription.amount');
        }
        if ($withTrial) {
            $fields['is_trial'] = $subscription->isTrial;
        }

        return $fields;
    }

    /**
     * Throws unless every required field ("a|b" means either) is present.
     *
     * @param array<string, mixed> $fields
     *
     * @return array<string, mixed>
     */
    public static function require(string $eventKey, array $fields, string ...$required): array
    {
        foreach ($required as $name) {
            $present = array_filter(explode('|', $name), static fn(string $alternative): bool => array_key_exists($alternative, $fields));
            if ($present === []) {
                throw new ValidationException(sprintf('%s requires %s', $eventKey, str_replace('|', ' or ', $name)));
            }
        }

        return $fields;
    }

    /**
     * Returns a copy of $event whose properties also hold the typed fields; repeating one is an error.
     *
     * @param array<string, mixed> $fields
     */
    public static function merge(array $fields, EventInput $event): EventInput
    {
        $properties = $event->properties instanceof \stdClass ? clone $event->properties : ($event->properties ?? []);
        foreach (array_keys($fields) as $key) {
            if (is_array($properties) ? array_key_exists($key, $properties) : property_exists($properties, $key)) {
                throw new ValidationException(sprintf('properties must not contain "%s"; set it on the typed input', $key));
            }
        }
        if (is_array($properties)) {
            $properties = array_merge($properties, $fields);
        } else {
            foreach ($fields as $key => $value) {
                $properties->{$key} = $value;
            }
        }

        return new EventInput(
            email: $event->email,
            phoneNumber: $event->phoneNumber,
            contactName: $event->contactName,
            visitorId: $event->visitorId,
            properties: $properties,
            occurredAt: $event->occurredAt,
        );
    }

    /**
     * @return array<string, mixed>
     */
    private static function item(mixed $item, int $index): array
    {
        $path = sprintf('order.items[%d]', $index);
        if (!$item instanceof Item) {
            throw new ValidationException($path . ' must be a Cekat\EventSdk\Item');
        }

        return [
            'product_id' => $item->productId,
            'name' => $item->name,
            'quantity' => self::number($item->quantity, $path . '.quantity'),
            'price' => self::number($item->price, $path . '.price'),
        ] + self::collect($item, self::ITEM, $path);
    }

    /**
     * @param list<array{string, string, string}> $table
     *
     * @return array<string, mixed>
     */
    private static function collect(object $input, array $table, string $path): array
    {
        $fields = [];
        foreach ($table as [$property, $wire, $kind]) {
            $value = $input->{$property};
            if ($value === null) {
                continue;
            }
            $at = $path . '.' . $property;
            if ($kind === 'string') {
                if (trim((string) $value) !== '') {
                    $fields[$wire] = $value;
                }
            } elseif ($kind === 'number' || $kind === 'integer') {
                if (self::number($value, $at) != 0) {
                    $fields[$wire] = $value;
                }
            } else {
                $fields[$wire] = self::time($value, $at);
            }
        }

        return $fields;
    }

    private static function number(mixed $value, string $path): int|float
    {
        if (!is_int($value) && !(is_float($value) && is_finite($value))) {
            throw new ValidationException($path . ' must be a finite number');
        }

        return $value;
    }

    private static function time(mixed $value, string $path): string
    {
        if (!$value instanceof \DateTimeInterface) {
            throw new ValidationException($path . ' must be a DateTimeInterface');
        }
        $utc = \DateTimeImmutable::createFromInterface($value)->setTimezone(new \DateTimeZone('UTC'));
        $year = (int) $utc->format('Y');
        if ($year < 1 || $year > 9999) {
            throw new ValidationException($path . ' must be between years 0001 and 9999');
        }

        return $utc->format('Y-m-d\TH:i:s.v\Z');
    }
}
