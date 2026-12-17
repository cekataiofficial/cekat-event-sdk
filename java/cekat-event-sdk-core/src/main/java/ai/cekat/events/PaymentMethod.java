package ai.cekat.events;

/** Payment methods Cekat reports on. Any other string is accepted. */
public final class PaymentMethod {
    /** {@code qris}. */
    public static final String QRIS = "qris";

    /** {@code bank_transfer}. */
    public static final String BANK_TRANSFER = "bank_transfer";

    /** {@code ewallet}. */
    public static final String EWALLET = "ewallet";

    /** {@code card}. */
    public static final String CARD = "card";

    /** {@code va}. */
    public static final String VA = "va";

    /** {@code cod}. */
    public static final String COD = "cod";

    /** {@code paylater}. */
    public static final String PAYLATER = "paylater";

    /** {@code other}. */
    public static final String OTHER = "other";

    private PaymentMethod() {
    }
}
