package ai.cekat.events;

/** Order events (created, paid, canceled, refunded) with a typed contract that Cekat checks. */
public final class Orders {
    private final CekatClient client;

    Orders(CekatClient client) {
        this.client = client;
    }

    /**
     * An order was placed and is waiting for payment.
     *
     * @param order the order; {@code orderId}, {@code amount} and {@code currency} are required
     * @param event the contact identity, timestamp and extra properties
     * @return the acknowledgement
     * @throws InterruptedException if the calling thread is interrupted
     */
    public Acknowledgement created(Order order, Event event) throws InterruptedException {
        return client.typed("order_created", TypedFields.order(order, true), event, "order_id", "amount", "currency");
    }

    /**
     * An order was paid. This is the revenue event; {@code amount} 0 records a free order.
     *
     * @param order the order; {@code orderId}, {@code amount} and {@code currency} are required
     * @param event the contact identity, timestamp and extra properties
     * @return the acknowledgement
     * @throws InterruptedException if the calling thread is interrupted
     */
    public Acknowledgement paid(Order order, Event event) throws InterruptedException {
        return client.typed("order_paid", TypedFields.order(order, true), event, "order_id", "amount", "currency");
    }

    /**
     * An unpaid order expired or was cancelled. The amount is sent only together with a currency.
     *
     * @param order the order; {@code orderId} is required
     * @param event the contact identity, timestamp and extra properties
     * @return the acknowledgement
     * @throws InterruptedException if the calling thread is interrupted
     */
    public Acknowledgement canceled(Order order, Event event) throws InterruptedException {
        return client.typed("order_canceled", TypedFields.order(order, false), event, "order_id");
    }

    /**
     * All or part of a paid order was refunded. Send one event per refund.
     *
     * @param order the order; {@code orderId}, {@code refundId}, {@code amount} and {@code currency} are required
     * @param event the contact identity, timestamp and extra properties
     * @return the acknowledgement
     * @throws InterruptedException if the calling thread is interrupted
     */
    public Acknowledgement refunded(Order order, Event event) throws InterruptedException {
        return client.typed("order_refunded", TypedFields.order(order, true), event, "order_id", "refund_id", "amount", "currency");
    }
}
