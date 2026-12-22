package ai.cekat.events;

import java.time.Instant;

/**
 * The typed input of a subscription event. Revenue is always an {@code order_paid} event.
 */
public final class Subscription {
    private final String subscriptionId;
    private final String planId;
    private final String plan;
    private final String previousPlanId;
    private final String previousPlan;
    private final Number amount;
    private final String currency;
    private final String salesChannel;
    private final String billingInterval;
    private final Integer billingIntervalCount;
    private final boolean isTrial;
    private final Instant trialEndsAt;
    private final Instant endsAt;
    private final String changeType;
    private final String reason;
    private final String canceledBy;

    private Subscription(Builder builder) {
        this.subscriptionId = builder.subscriptionId;
        this.planId = builder.planId;
        this.plan = builder.plan;
        this.previousPlanId = builder.previousPlanId;
        this.previousPlan = builder.previousPlan;
        this.amount = builder.amount;
        this.currency = builder.currency;
        this.salesChannel = builder.salesChannel;
        this.billingInterval = builder.billingInterval;
        this.billingIntervalCount = builder.billingIntervalCount;
        this.isTrial = builder.isTrial;
        this.trialEndsAt = builder.trialEndsAt;
        this.endsAt = builder.endsAt;
        this.changeType = builder.changeType;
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
     * The subscription ID; required.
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
     * Returns {@code previous_plan_id}, or {@code null} when unset.
     *
     * @return the previous plan id
     */
    public String previousPlanId() {
        return previousPlanId;
    }

    /**
     * Returns {@code previous_plan}, or {@code null} when unset.
     *
     * @return the previous plan
     */
    public String previousPlan() {
        return previousPlan;
    }

    /**
     * Sent only together with the currency.
     *
     * @return the amount
     */
    public Number amount() {
        return amount;
    }

    /**
     * Returns {@code currency}, or {@code null} when unset.
     *
     * @return the currency
     */
    public String currency() {
        return currency;
    }

    /**
     * Returns {@code sales_channel}, or {@code null} when unset.
     *
     * @return the sales channel
     */
    public String salesChannel() {
        return salesChannel;
    }

    /**
     * Returns {@code billing_interval}, or {@code null} when unset.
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
     * Whether the subscription starts with a free trial.
     *
     * @return the is trial
     */
    public boolean isTrial() {
        return isTrial;
    }

    /**
     * Returns {@code trial_ends_at}, or {@code null} when unset.
     *
     * @return the trial ends at
     */
    public Instant trialEndsAt() {
        return trialEndsAt;
    }

    /**
     * For a cancellation at period end.
     *
     * @return the ends at
     */
    public Instant endsAt() {
        return endsAt;
    }

    /**
     * Returns {@code change_type}, or {@code null} when unset.
     *
     * @return the change type
     */
    public String changeType() {
        return changeType;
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
        private String subscriptionId;
        private String planId;
        private String plan;
        private String previousPlanId;
        private String previousPlan;
        private Number amount;
        private String currency;
        private String salesChannel;
        private String billingInterval;
        private Integer billingIntervalCount;
        private boolean isTrial;
        private Instant trialEndsAt;
        private Instant endsAt;
        private String changeType;
        private String reason;
        private String canceledBy;

        private Builder() {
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
         * Sets {@code previous_plan_id}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder previousPlanId(String value) {
            this.previousPlanId = value;
            return this;
        }

        /**
         * Sets {@code previous_plan}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder previousPlan(String value) {
            this.previousPlan = value;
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
         * Sets {@code is_trial}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder isTrial(boolean value) {
            this.isTrial = value;
            return this;
        }

        /**
         * Sets {@code trial_ends_at}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder trialEndsAt(Instant value) {
            this.trialEndsAt = value;
            return this;
        }

        /**
         * Sets {@code ends_at}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder endsAt(Instant value) {
            this.endsAt = value;
            return this;
        }

        /**
         * Sets {@code change_type}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder changeType(String value) {
            this.changeType = value;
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
         * Builds the subscription.
         *
         * @return the subscription
         */
        public Subscription build() {
            return new Subscription(this);
        }
    }
}
