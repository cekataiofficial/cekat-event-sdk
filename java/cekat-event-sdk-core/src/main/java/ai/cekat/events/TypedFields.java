package ai.cekat.events;

import ai.cekat.events.error.ValidationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds the wire properties of typed order and subscription events. */
final class TypedFields {
    private static final DateTimeFormatter UTC_MILLIS = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'")
            .withZone(ZoneOffset.UTC);
    private static final Instant MIN_TIME = Instant.parse("0001-01-01T00:00:00Z");
    private static final Instant MAX_TIME = Instant.parse("9999-12-31T23:59:59.999Z");

    private TypedFields() {
    }

    static Map<String, Object> order(Order order, boolean amountAlways) {
        if (order == null) {
            throw new ValidationException("order must not be null");
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        TypedFields.string(fields, "order_id", order.orderId(), "order.orderId");
        TypedFields.string(fields, "currency", order.currency(), "order.currency");
        TypedFields.string(fields, "order_number", order.orderNumber(), "order.orderNumber");
        TypedFields.number(fields, "subtotal", order.subtotal(), "order.subtotal");
        TypedFields.number(fields, "discount_amount", order.discountAmount(), "order.discountAmount");
        TypedFields.number(fields, "shipping_amount", order.shippingAmount(), "order.shippingAmount");
        TypedFields.number(fields, "tax_amount", order.taxAmount(), "order.taxAmount");
        TypedFields.string(fields, "coupon_code", order.couponCode(), "order.couponCode");
        TypedFields.string(fields, "product_name", order.productName(), "order.productName");
        TypedFields.string(fields, "purchase_type", order.purchaseType(), "order.purchaseType");
        TypedFields.string(fields, "sales_channel", order.salesChannel(), "order.salesChannel");
        TypedFields.string(fields, "payment_method", order.paymentMethod(), "order.paymentMethod");
        TypedFields.string(fields, "payment_provider", order.paymentProvider(), "order.paymentProvider");
        TypedFields.time(fields, "payment_due_at", order.paymentDueAt(), "order.paymentDueAt");
        TypedFields.string(fields, "subscription_id", order.subscriptionId(), "order.subscriptionId");
        TypedFields.string(fields, "plan_id", order.planId(), "order.planId");
        TypedFields.string(fields, "plan", order.plan(), "order.plan");
        TypedFields.string(fields, "billing_interval", order.billingInterval(), "order.billingInterval");
        TypedFields.integer(fields, "billing_interval_count", order.billingIntervalCount(), "order.billingIntervalCount");
        TypedFields.time(fields, "period_start", order.periodStart(), "order.periodStart");
        TypedFields.time(fields, "period_end", order.periodEnd(), "order.periodEnd");
        TypedFields.string(fields, "refund_id", order.refundId(), "order.refundId");
        TypedFields.string(fields, "reason", order.reason(), "order.reason");
        TypedFields.string(fields, "canceled_by", order.canceledBy(), "order.canceledBy");
        if (order.amount() != null && (amountAlways || fields.containsKey("currency"))) {
            fields.put("amount", finite(order.amount(), "order.amount"));
        }
        if (order.items() != null && !order.items().isEmpty()) {
            List<Object> items = new ArrayList<>();
            for (int index = 0; index < order.items().size(); index++) {
                items.add(item(order.items().get(index), "order.items[" + index + "]"));
            }
            fields.put("items", items);
        }
        return fields;
    }

    static Map<String, Object> subscription(Subscription subscription, boolean withTrial) {
        if (subscription == null) {
            throw new ValidationException("subscription must not be null");
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        TypedFields.string(fields, "subscription_id", subscription.subscriptionId(), "subscription.subscriptionId");
        TypedFields.string(fields, "plan_id", subscription.planId(), "subscription.planId");
        TypedFields.string(fields, "plan", subscription.plan(), "subscription.plan");
        TypedFields.string(fields, "previous_plan_id", subscription.previousPlanId(), "subscription.previousPlanId");
        TypedFields.string(fields, "previous_plan", subscription.previousPlan(), "subscription.previousPlan");
        TypedFields.string(fields, "currency", subscription.currency(), "subscription.currency");
        TypedFields.string(fields, "sales_channel", subscription.salesChannel(), "subscription.salesChannel");
        TypedFields.string(fields, "billing_interval", subscription.billingInterval(), "subscription.billingInterval");
        TypedFields.integer(fields, "billing_interval_count", subscription.billingIntervalCount(), "subscription.billingIntervalCount");
        TypedFields.time(fields, "trial_ends_at", subscription.trialEndsAt(), "subscription.trialEndsAt");
        TypedFields.time(fields, "ends_at", subscription.endsAt(), "subscription.endsAt");
        TypedFields.string(fields, "change_type", subscription.changeType(), "subscription.changeType");
        TypedFields.string(fields, "reason", subscription.reason(), "subscription.reason");
        TypedFields.string(fields, "canceled_by", subscription.canceledBy(), "subscription.canceledBy");
        if (subscription.amount() != null && fields.containsKey("currency")) {
            fields.put("amount", finite(subscription.amount(), "subscription.amount"));
        }
        if (withTrial) {
            fields.put("is_trial", subscription.isTrial());
        }
        return fields;
    }

    static Map<String, Object> require(String eventKey, Map<String, Object> fields, String... required) {
        for (String name : required) {
            boolean present = false;
            for (String alternative : name.split("\\|")) {
                present = present || fields.containsKey(alternative);
            }
            if (!present) {
                throw new ValidationException(eventKey + " requires " + name.replace("|", " or "));
            }
        }
        return fields;
    }

    static Event merge(Map<String, Object> fields, Event event) {
        if (event == null) {
            throw new ValidationException("event must not be null");
        }
        for (String key : fields.keySet()) {
            if (event.properties().containsKey(key)) {
                throw new ValidationException("properties must not contain \"" + key + "\"; set it on the typed input");
            }
        }
        Map<String, Object> properties = new LinkedHashMap<>(event.properties());
        properties.putAll(fields);
        return event.toBuilder().properties(properties).build();
    }

    private static Map<String, Object> item(Item item, String path) {
        if (item == null) {
            throw new ValidationException(path + " must not be null");
        }
        if (item.productId() == null || item.name() == null) {
            throw new ValidationException(path + " requires productId and name");
        }
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("product_id", item.productId());
        line.put("name", item.name());
        line.put("quantity", finite(item.quantity(), path + ".quantity"));
        line.put("price", finite(item.price(), path + ".price"));
        TypedFields.string(line, "sku", item.sku(), path + ".sku");
        TypedFields.string(line, "variant", item.variant(), path + ".variant");
        TypedFields.string(line, "category", item.category(), path + ".category");
        TypedFields.number(line, "discount_amount", item.discountAmount(), path + ".discountAmount");
        return line;
    }

    static void string(Map<String, Object> fields, String key, String value, String path) {
        if (value != null && !value.isBlank()) {
            fields.put(key, value);
        }
    }

    static void number(Map<String, Object> fields, String key, Number value, String path) {
        if (value != null && decimal(finite(value, path)).signum() != 0) {
            fields.put(key, value);
        }
    }

    static void integer(Map<String, Object> fields, String key, Integer value, String path) {
        if (value != null && value != 0) {
            fields.put(key, value);
        }
    }

    static void time(Map<String, Object> fields, String key, Instant value, String path) {
        if (value == null) {
            return;
        }
        if (value.isBefore(MIN_TIME) || value.isAfter(MAX_TIME)) {
            throw new ValidationException(path + " must be between years 0001 and 9999");
        }
        fields.put(key, UTC_MILLIS.format(value));
    }

    private static Number finite(Number value, String path) {
        boolean nonFinite = value instanceof Double d && !Double.isFinite(d) || value instanceof Float f && !Float.isFinite(f);
        if (value == null || nonFinite) {
            throw new ValidationException(path + " must be a finite number");
        }
        try {
            decimal(value);
        } catch (NumberFormatException invalid) {
            throw new ValidationException(path + " must be a finite number");
        }
        return value;
    }

    private static BigDecimal decimal(Number value) {
        return value instanceof BigDecimal number ? number : new BigDecimal(value.toString());
    }
}
