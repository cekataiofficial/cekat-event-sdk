<?php

declare(strict_types=1);

namespace Cekat\EventSdk;

use Cekat\EventSdk\Internal\TypedFields;

/**
 * Order events (created, paid, canceled, refunded) with a typed contract that Cekat checks.
 * Use $client->orders. Each method throws like Client::customEvent, plus ContractException (422).
 */
final class Orders
{
    /**
     * @param \Closure(string, EventInput): Acknowledgement $track
     *
     * @internal Created by Client.
     */
    public function __construct(private readonly \Closure $track) {}

    /** An order was placed and is waiting for payment. Requires orderId, amount and currency. */
    public function created(Order $order, EventInput $event): Acknowledgement
    {
        return $this->send('order_created', TypedFields::order($order, true), $event, 'order_id', 'amount', 'currency');
    }

    /** An order was paid; the revenue event. Requires orderId, amount and currency; amount 0 is a free order. */
    public function paid(Order $order, EventInput $event): Acknowledgement
    {
        return $this->send('order_paid', TypedFields::order($order, true), $event, 'order_id', 'amount', 'currency');
    }

    /** An unpaid order expired or was cancelled. Requires orderId; amount is sent only with a currency. */
    public function canceled(Order $order, EventInput $event): Acknowledgement
    {
        return $this->send('order_canceled', TypedFields::order($order, false), $event, 'order_id');
    }

    /** All or part of a paid order was refunded. Requires orderId, refundId, amount and currency. */
    public function refunded(Order $order, EventInput $event): Acknowledgement
    {
        return $this->send('order_refunded', TypedFields::order($order, true), $event, 'order_id', 'refund_id', 'amount', 'currency');
    }

    /**
     * @param array<string, mixed> $fields
     */
    private function send(string $eventKey, array $fields, EventInput $event, string ...$required): Acknowledgement
    {
        return ($this->track)($eventKey, TypedFields::merge(TypedFields::require($eventKey, $fields, ...$required), $event));
    }
}
