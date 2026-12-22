package ai.cekat.events;

/**
 * One product line of an order.
 */
public final class Item {
    private final String productId;
    private final String name;
    private final Number quantity;
    private final Number price;
    private final String sku;
    private final String variant;
    private final String category;
    private final Number discountAmount;

    private Item(Builder builder) {
        this.productId = builder.productId;
        this.name = builder.name;
        this.quantity = builder.quantity;
        this.price = builder.price;
        this.sku = builder.sku;
        this.variant = builder.variant;
        this.category = builder.category;
        this.discountAmount = builder.discountAmount;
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
     * The product ID.
     *
     * @return the product id
     */
    public String productId() {
        return productId;
    }

    /**
     * The product name.
     *
     * @return the name
     */
    public String name() {
        return name;
    }

    /**
     * The quantity; for a top-up, the credits.
     *
     * @return the quantity
     */
    public Number quantity() {
        return quantity;
    }

    /**
     * The unit price in major units.
     *
     * @return the price
     */
    public Number price() {
        return price;
    }

    /**
     * Returns {@code sku}, or {@code null} when unset.
     *
     * @return the sku
     */
    public String sku() {
        return sku;
    }

    /**
     * Returns {@code variant}, or {@code null} when unset.
     *
     * @return the variant
     */
    public String variant() {
        return variant;
    }

    /**
     * Returns {@code category}, or {@code null} when unset.
     *
     * @return the category
     */
    public String category() {
        return category;
    }

    /**
     * Returns {@code discount_amount}, or {@code null} when unset.
     *
     * @return the discount amount
     */
    public Number discountAmount() {
        return discountAmount;
    }

    /** Builds an immutable value. */
    public static final class Builder {
        private String productId;
        private String name;
        private Number quantity;
        private Number price;
        private String sku;
        private String variant;
        private String category;
        private Number discountAmount;

        private Builder() {
        }

        /**
         * Sets {@code product_id}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder productId(String value) {
            this.productId = value;
            return this;
        }

        /**
         * Sets {@code name}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder name(String value) {
            this.name = value;
            return this;
        }

        /**
         * Sets {@code quantity}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder quantity(Number value) {
            this.quantity = value;
            return this;
        }

        /**
         * Sets {@code price}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder price(Number value) {
            this.price = value;
            return this;
        }

        /**
         * Sets {@code sku}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder sku(String value) {
            this.sku = value;
            return this;
        }

        /**
         * Sets {@code variant}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder variant(String value) {
            this.variant = value;
            return this;
        }

        /**
         * Sets {@code category}.
         *
         * @param value the value
         * @return this builder
         */
        public Builder category(String value) {
            this.category = value;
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
         * Builds the item.
         *
         * @return the item
         */
        public Item build() {
            return new Item(this);
        }
    }
}
