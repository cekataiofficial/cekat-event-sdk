<?php

declare(strict_types=1);

namespace Cekat\EventSdk;

use Cekat\EventSdk\Internal\TypedFields;

/**
 * Subscription events (started, changed, canceled) with a typed contract that Cekat checks.
 * Use $client->subscriptions. Each method throws like Client::customEvent, plus ContractException (422).
 */
final class Subscriptions
{
    /**
     * @param \Closure(string, EventInput): Acknowledgement $track
     *
     * @internal Created by Client.
     */
    public function __construct(private readonly \Closure $track) {}

    /** A subscription started, including a free trial (isTrial: true). Requires subscriptionId and plan or planId. */
    public function started(Subscription $subscription, EventInput $event): Acknowledgement
    {
        return $this->send('subscription_started', TypedFields::subscription($subscription, true), $event, 'subscription_id', 'plan|plan_id');
    }

    /** A subscription changed plan. Requires subscriptionId and plan or planId. */
    public function changed(Subscription $subscription, EventInput $event): Acknowledgement
    {
        return $this->send('subscription_changed', TypedFields::subscription($subscription, false), $event, 'subscription_id', 'plan|plan_id');
    }

    /** A subscription was cancelled; set endsAt for a cancellation at period end. Requires subscriptionId. */
    public function canceled(Subscription $subscription, EventInput $event): Acknowledgement
    {
        return $this->send('subscription_canceled', TypedFields::subscription($subscription, false), $event, 'subscription_id');
    }

    /**
     * @param array<string, mixed> $fields
     */
    private function send(string $eventKey, array $fields, EventInput $event, string ...$required): Acknowledgement
    {
        return ($this->track)($eventKey, TypedFields::merge(TypedFields::require($eventKey, $fields, ...$required), $event));
    }
}
