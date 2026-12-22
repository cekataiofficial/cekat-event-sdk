package ai.cekat.events;

/** Subscription events (started, changed, canceled) with a typed contract that Cekat checks. */
public final class Subscriptions {
    private final CekatClient client;

    Subscriptions(CekatClient client) {
        this.client = client;
    }

    /**
     * A subscription started, including a free trial ({@code isTrial(true)}).
     *
     * @param subscription the subscription; {@code subscriptionId} and {@code plan} or {@code planId} are required
     * @param event the contact identity, timestamp and extra properties
     * @return the acknowledgement
     * @throws InterruptedException if the calling thread is interrupted
     */
    public Acknowledgement started(Subscription subscription, Event event) throws InterruptedException {
        return client.typed("subscription_started", TypedFields.subscription(subscription, true), event, "subscription_id", "plan|plan_id");
    }

    /**
     * A subscription changed plan.
     *
     * @param subscription the subscription; {@code subscriptionId} and {@code plan} or {@code planId} are required
     * @param event the contact identity, timestamp and extra properties
     * @return the acknowledgement
     * @throws InterruptedException if the calling thread is interrupted
     */
    public Acknowledgement changed(Subscription subscription, Event event) throws InterruptedException {
        return client.typed("subscription_changed", TypedFields.subscription(subscription, false), event, "subscription_id", "plan|plan_id");
    }

    /**
     * A subscription was cancelled; set {@code endsAt} for a cancellation at period end.
     *
     * @param subscription the subscription; {@code subscriptionId} is required
     * @param event the contact identity, timestamp and extra properties
     * @return the acknowledgement
     * @throws InterruptedException if the calling thread is interrupted
     */
    public Acknowledgement canceled(Subscription subscription, Event event) throws InterruptedException {
        return client.typed("subscription_canceled", TypedFields.subscription(subscription, false), event, "subscription_id");
    }
}
