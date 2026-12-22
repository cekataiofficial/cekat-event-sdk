package ai.cekat.events;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The typed input of an order event. Amounts are numbers in major units ({@code 150000} for Rp150.000). Unset, blank and
 * zero optional fields are left out.
 */
public final class Order {
    private final String orderId;
    private final Number amount;
    private final String currency;
    private final String orderNumber;
    private final Number subtotal;
    private final Number discountAmount;
    private final Number shippingAmount;
    private final Number taxAmount;
    private final String couponCode;
    private final String productName;
    private final List<Item> items;
    private final String purchaseType;
    private final String salesChannel;
    private final String paymentMethod;
    private final String paymentProvider;
    private final Instant paymentDueAt;
    private final String subscriptionId;
    private final String planId;
    private final String plan;
    private final String billingInterval;
    private final Integer billingIntervalCount;
    private final Instant periodStart;
    private final Instant periodEnd;
    private final String refundId;
    private final String reason;
    private final String canceledBy;

    private Order(Builder builder) {
        this.orderId = builder.orderId;
        this.amount = builder.amount;
        this.currency = builder.currency;
        this.orderNumber = builder.orderNumber;
        this.subtotal = builder.subtotal;
        this.discountAmount = builder.discountAmount;
        this.shippingAmount = builder.shippingAmount;
        this.taxAmount = builder.taxAmount;
        this.couponCode = builder.couponCode;
        this.productName = builder.productName;
        this.items = builder.items == null ? null : Collections.unmodifiableList(new ArrayList<>(builder.items));
        this.purchaseType = builder.purchaseType;
        this.salesChannel = builder.salesChannel;
        this.paymentMethod = builder.paymentMethod;
        this.paymentProvider = builder.paymentProvider;
        this.paymentDueAt = builder.paymentDueAt;
        this.subscriptionId = builder.subscriptionId;
        this.planId = builder.planId;
        this.plan = builder.plan;
        this.billingInterval = builder.billingInterval;
        this.billingIntervalCount = builder.billingIntervalCount;
        this.periodStart = builder.periodStart;
        this.periodEnd = builder.periodEnd;
        this.refundId = builder.refundId;
        this.reason = builder.reason;
        this.canceledBy = builder.canceledBy;
    }

    /**
     * Starts a builder.
     *
     * @return a new builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * The order ID; required. Also the key Cekat derives the event ID from.
     *
     * @return the order id
     */
    public String orderId() {
        return orderId;
    }

    /**
     * The order total in major units; required on created, paid and refunded, {@code 0} for a free order.
     *
     * @return the amount
     */
    public Number amount() {
        return amount;
    }

    /**
     * ISO 4217 currency code.
     *
     * @return the currency
     */
    public String currency() {
        return currency;
    }

    /**
     * Returns {@code order_number}, or {@code null} when unset.
     *
     * @return the order number
     */
    public String orderNumber() {
        return orderNumber;
    }

    /**
     * Returns {@code subtotal}, or {@code null} when unset.
     *
     * @return the subtotal
     */
    public Number subtotal() {
        return subtotal;
    }

    /**
     * Returns {@code discount_amount}, or {@code null} when unset.
     *
     * @return the discount amount
     */
    public Number discountAmount() {
        return discountAmount;
    }

    /**
     * Returns {@code shipping_amount}, or {@code null} when unset.
     *
     * @return the shipping amount
     */
    public Number shippingAmount() {
        return shippingAmount;
    }

    /**
     * Returns {@code tax_amount}, or {@code null} when unset.
     *
     * @return the tax amount
     */
    public Number taxAmount() {
        return taxAmount;
    }

    /**
     * Returns {@code coupon_code}, or {@code null} when unset.
     *
     * @return the coupon code
     */
    public String couponCode() {
        return couponCode;
    }

    /**
     * Returns {@code product_name}, or {@code null} when unset.
     *
     * @return the product name
     */
    public String productName() {
        return productName;
    }

    /**
     * Product lines; credits of a top-up are {@link Item#quantity()}.
     *
     * @return the items
     */
    public List<Item> items() {
        return items;
    }

    /**
     * See {@link PurchaseType}.
     *
     * @return the purchase type
     */
    public String purchaseType() {
        return purchaseType;
    }

    /**
     * See {@link SalesChannel}.
     *
     * @return the sales channel
     */
    public String salesChannel() {
        return salesChannel;
    }

    /**
     * See {@link PaymentMethod}.
     *
     * @return the payment method
     */
    public String paymentMethod() {
        return paymentMethod;
    }

    /**
     * Returns {@code payment_provider}, or {@code null} when unset.
     *
     * @return the payment provider
     */
    public String paymentProvider() {
        return paymentProvider;
    }

    /**
     * Returns {@code payment_due_at}, or {@code null} when unset.
     *
     * @return the payment due at
     */
    public Instant paymentDueAt() {
        return paymentDueAt;
    }

    /**
     * For a subscription purchase type.
     *
     * @return the subscription id
     */
    public String subscriptionId() {
        return subscriptionId;
    }

    /**
     * Returns {@code plan_id}, or {@code null} when unset.
     *
     * @return the plan id
     */
    public String planId() {
        return planId;
    }

    /**
     * Returns {@code plan}, or {@code null} when unset.
     *
     * @return the plan
     */
    public String plan() {
        return plan;
    }

    /**
     * See {@link BillingInterval}.
     *
     * @return the billing interval
     */
    public String billingInterval() {
        return billingInterval;
    }

    /**
     * Returns {@code billing_interval_count}, or {@code null} when unset.
     *
     * @return the billing interval count
     */
    public Integer billingIntervalCount() {
        return billingIntervalCount;
    }

    /**
     * Returns {@code period_start}, or {@code null} when unset.
     *
     * @return the period start
     */
    public Instant periodStart() {
        return periodStart;
    }

    /**
     * Returns {@code period_end}, or {@code null} when unset.
     *
     * @return the period end
     */
    public Instant periodEnd() {
        return periodEnd;
    }

    /**
     * Required on refunds; one event per refund.
     *
     * @return the refund id
     */
    public String refundId() {
        return refundId;
    }

    /**
     * Returns {@code reason}, or {@code null} when unset.
     *
     * @return the reason
     */
    public String reason() {
        return reason;
    }

    /**
     * Returns {@code canceled_by}, or {@code null} when unset.
     *
     * @return the canceled by
     */
    public String canceledBy() {
        return canceledBy;
    }

    /** Builds an immutable value. */
    public static final class Builder {
        private String orderId;
        private Number amount;
        private String currency;
        private String orderNumber;
        private Number subtotal;
        private Number discountAmount;
        private Number shippingAmount;
        private Number taxAmount;
        private String couponCode;
        private String productName;
        private List<Item> items;
        private String purchaseType;
        private String salesChannel;
        private String paymentMethod;
        private String paymentProvider;
        private Instant paymentDueAt;
        private String subscriptionId;
        private String planId;
        private String plan;
        private String billingInterval;
        private Integer billingIntervalCount;
        private Instant periodStart;
        private Instant periodEnd;
        private String refundId;
        private String reason;
        private String canceledBy;

        private Builder() {
        }

        /**
         * Sets {@code order_id}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder orderId(String value) {
            this.orderId = value;
            return this;
        }

        /**
         * Sets {@code amount}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder amount(Number value) {
            this.amount = value;
            return this;
        }

        /**
         * Sets {@code currency}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder currency(String value) {
            this.currency = value;
            return this;
        }

        /**
         * Sets {@code order_number}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder orderNumber(String value) {
            this.orderNumber = value;
            return this;
        }

        /**
         * Sets {@code subtotal}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder subtotal(Number value) {
            this.subtotal = value;
            return this;
        }

        /**
         * Sets {@code discount_amount}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder discountAmount(Number value) {
            this.discountAmount = value;
            return this;
        }

        /**
         * Sets {@code shipping_amount}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder shippingAmount(Number value) {
            this.shippingAmount = value;
            return this;
        }

        /**
         * Sets {@code tax_amount}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder taxAmount(Number value) {
            this.taxAmount = value;
            return this;
        }

        /**
         * Sets {@code coupon_code}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder couponCode(String value) {
            this.couponCode = value;
            return this;
        }

        /**
         * Sets {@code product_name}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder productName(String value) {
            this.productName = value;
            return this;
        }

        /**
         * Sets {@code items}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder items(List<Item> value) {
            this.items = value == null ? null : new ArrayList<>(value);
            return this;
        }

        /**
         * Sets {@code purchase_type}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder purchaseType(String value) {
            this.purchaseType = value;
            return this;
        }

        /**
         * Sets {@code sales_channel}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder salesChannel(String value) {
            this.salesChannel = value;
            return this;
        }

        /**
         * Sets {@code payment_method}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder paymentMethod(String value) {
            this.paymentMethod = value;
            return this;
        }

        /**
         * Sets {@code payment_provider}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder paymentProvider(String value) {
            this.paymentProvider = value;
            return this;
        }

        /**
         * Sets {@code payment_due_at}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder paymentDueAt(Instant value) {
            this.paymentDueAt = value;
            return this;
        }

        /**
         * Sets {@code subscription_id}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder subscriptionId(String value) {
            this.subscriptionId = value;
            return this;
        }

        /**
         * Sets {@code plan_id}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder planId(String value) {
            this.planId = value;
            return this;
        }

        /**
         * Sets {@code plan}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder plan(String value) {
            this.plan = value;
            return this;
        }

        /**
         * Sets {@code billing_interval}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder billingInterval(String value) {
            this.billingInterval = value;
            return this;
        }

        /**
         * Sets {@code billing_interval_count}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder billingIntervalCount(Integer value) {
            this.billingIntervalCount = value;
            return this;
        }

        /**
         * Sets {@code period_start}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder periodStart(Instant value) {
            this.periodStart = value;
            return this;
        }

        /**
         * Sets {@code period_end}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder periodEnd(Instant value) {
            this.periodEnd = value;
            return this;
        }

        /**
         * Sets {@code refund_id}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder refundId(String value) {
            this.refundId = value;
            return this;
        }

        /**
         * Sets {@code reason}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder reason(String value) {
            this.reason = value;
            return this;
        }

        /**
         * Sets {@code canceled_by}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder canceledBy(String value) {
            this.canceledBy = value;
            return this;
        }

        /**
         * Builds the order.
         *
         * @return the order
         */
        public Order build() {
            return new Order(this);
        }
    }
}
