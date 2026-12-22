package ai.cekat.events;

/** Purchase types Cekat reports on. Any other string is accepted and grouped as other. */
public final class PurchaseType {
    /** {@code one_time}. */
    public static final String ONE_TIME = "one_time";

    /** {@code subscription_new}. */
    public static final String SUBSCRIPTION_NEW = "subscription_new";

    /** {@code subscription_renewal}. */
    public static final String SUBSCRIPTION_RENEWAL = "subscription_renewal";

    /** {@code subscription_change}. */
    public static final String SUBSCRIPTION_CHANGE = "subscription_change";

    /** {@code top_up}. */
    public static final String TOP_UP = "top_up";

    private PurchaseType() {
    }
}
