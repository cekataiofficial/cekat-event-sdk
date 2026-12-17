namespace Cekat.EventSdk.Internal;

/// <summary>
/// Turns typed order and subscription inputs into wire properties. Unset, blank and zero optional
/// values are left out; the amount follows its own rule. Cekat checks everything else.
/// </summary>
internal static class TypedFields
{
    private static readonly (string Name, string Wire, string Kind, Func<Order, object?> Get)[] OrderFields =
    [
        ("OrderId", "order_id", "string", static value => value.OrderId),
        ("Currency", "currency", "string", static value => value.Currency),
        ("OrderNumber", "order_number", "string", static value => value.OrderNumber),
        ("Subtotal", "subtotal", "number", static value => value.Subtotal),
        ("DiscountAmount", "discount_amount", "number", static value => value.DiscountAmount),
        ("ShippingAmount", "shipping_amount", "number", static value => value.ShippingAmount),
        ("TaxAmount", "tax_amount", "number", static value => value.TaxAmount),
        ("CouponCode", "coupon_code", "string", static value => value.CouponCode),
        ("ProductName", "product_name", "string", static value => value.ProductName),
        ("PurchaseType", "purchase_type", "string", static value => value.PurchaseType),
        ("SalesChannel", "sales_channel", "string", static value => value.SalesChannel),
        ("PaymentMethod", "payment_method", "string", static value => value.PaymentMethod),
        ("PaymentProvider", "payment_provider", "string", static value => value.PaymentProvider),
        ("PaymentDueAt", "payment_due_at", "datetime", static value => value.PaymentDueAt),
        ("SubscriptionId", "subscription_id", "string", static value => value.SubscriptionId),
        ("PlanId", "plan_id", "string", static value => value.PlanId),
        ("Plan", "plan", "string", static value => value.Plan),
        ("BillingInterval", "billing_interval", "string", static value => value.BillingInterval),
        ("BillingIntervalCount", "billing_interval_count", "integer", static value => value.BillingIntervalCount),
        ("PeriodStart", "period_start", "datetime", static value => value.PeriodStart),
        ("PeriodEnd", "period_end", "datetime", static value => value.PeriodEnd),
        ("RefundId", "refund_id", "string", static value => value.RefundId),
        ("Reason", "reason", "string", static value => value.Reason),
        ("CanceledBy", "canceled_by", "string", static value => value.CanceledBy),
    ];

    private static readonly (string Name, string Wire, string Kind, Func<Subscription, object?> Get)[] SubscriptionFields =
    [
        ("SubscriptionId", "subscription_id", "string", static value => value.SubscriptionId),
        ("PlanId", "plan_id", "string", static value => value.PlanId),
        ("Plan", "plan", "string", static value => value.Plan),
        ("PreviousPlanId", "previous_plan_id", "string", static value => value.PreviousPlanId),
        ("PreviousPlan", "previous_plan", "string", static value => value.PreviousPlan),
        ("Currency", "currency", "string", static value => value.Currency),
        ("SalesChannel", "sales_channel", "string", static value => value.SalesChannel),
        ("BillingInterval", "billing_interval", "string", static value => value.BillingInterval),
        ("BillingIntervalCount", "billing_interval_count", "integer", static value => value.BillingIntervalCount),
        ("TrialEndsAt", "trial_ends_at", "datetime", static value => value.TrialEndsAt),
        ("EndsAt", "ends_at", "datetime", static value => value.EndsAt),
        ("ChangeType", "change_type", "string", static value => value.ChangeType),
        ("Reason", "reason", "string", static value => value.Reason),
        ("CanceledBy", "canceled_by", "string", static value => value.CanceledBy),
    ];

    private static readonly (string Name, string Wire, string Kind, Func<Item, object?> Get)[] ItemFields =
    [
        ("Sku", "sku", "string", static value => value.Sku),
        ("Variant", "variant", "string", static value => value.Variant),
        ("Category", "category", "string", static value => value.Category),
        ("DiscountAmount", "discount_amount", "number", static value => value.DiscountAmount),
    ];

    /// <summary>
    /// Returns the wire properties of an order. With <paramref name="amountAlways"/> the amount is sent
    /// whenever it is set (created, paid, refunded); otherwise only together with a currency (canceled).
    /// </summary>
    public static List<KeyValuePair<string, object?>> ForOrder(Order? order, bool amountAlways)
    {
        if (order is null)
        {
            throw new CekatValidationException("order is required");
        }

        var fields = Collect(order, OrderFields);
        if (order.Amount is { } amount && (amountAlways || Has(fields, "currency")))
        {
            fields.Add(new("amount", amount));
        }

        if (order.Items is { Count: > 0 } items)
        {
            var lines = new List<object?>(items.Count);
            for (var index = 0; index < items.Count; index++)
            {
                lines.Add(ForItem(items[index], index));
            }

            fields.Add(new("items", lines));
        }

        return fields;
    }

    /// <summary>Returns the wire properties of a subscription; <c>is_trial</c> is sent only when <paramref name="withTrial"/>.</summary>
    public static List<KeyValuePair<string, object?>> ForSubscription(Subscription? subscription, bool withTrial)
    {
        if (subscription is null)
        {
            throw new CekatValidationException("subscription is required");
        }

        var fields = Collect(subscription, SubscriptionFields);
        if (subscription.Amount is { } amount && Has(fields, "currency"))
        {
            fields.Add(new("amount", amount));
        }

        if (withTrial)
        {
            fields.Add(new("is_trial", subscription.IsTrial));
        }

        return fields;
    }

    /// <summary>Throws unless every required field (<c>a|b</c> means either) is present.</summary>
    public static List<KeyValuePair<string, object?>> Require(string eventKey, List<KeyValuePair<string, object?>> fields, params string[] required)
    {
        foreach (var name in required)
        {
            if (!name.Split('|').Any(alternative => Has(fields, alternative)))
            {
                throw new CekatValidationException($"{eventKey} requires {name.Replace("|", " or ", StringComparison.Ordinal)}");
            }
        }

        return fields;
    }

    /// <summary>Returns a copy of <paramref name="input"/> whose properties also hold the typed fields; repeating one is an error.</summary>
    public static EventInput Merge(List<KeyValuePair<string, object?>> fields, EventInput? input)
    {
        if (input is null)
        {
            throw new CekatValidationException("event input is required");
        }

        var properties = new List<KeyValuePair<string, object?>>();
        if (input.Properties is not null)
        {
            foreach (var (key, value) in EventPayload.Members(input.Properties))
            {
                if (Has(fields, key))
                {
                    throw new CekatValidationException($"properties must not contain \"{key}\"; set it on the typed input");
                }

                properties.Add(new(key, value));
            }
        }

        properties.AddRange(fields);
        return input with { Properties = properties };
    }

    private static Dictionary<string, object?> ForItem(Item? item, int index)
    {
        var path = $"order.Items[{index}]";
        if (item is null)
        {
            throw new CekatValidationException($"{path} must not be null");
        }

        if (item.ProductId is null || item.Name is null)
        {
            throw new CekatValidationException($"{path} requires ProductId and Name");
        }

        var line = new Dictionary<string, object?>
        {
            ["product_id"] = item.ProductId,
            ["name"] = item.Name,
            ["quantity"] = item.Quantity,
            ["price"] = item.Price,
        };
        foreach (var (key, value) in Collect(item, ItemFields))
        {
            line[key] = value;
        }

        return line;
    }

    private static List<KeyValuePair<string, object?>> Collect<T>(T input, (string Name, string Wire, string Kind, Func<T, object?> Get)[] table)
    {
        var fields = new List<KeyValuePair<string, object?>>();
        foreach (var (_, wire, kind, get) in table)
        {
            switch (get(input))
            {
                case string text when !string.IsNullOrWhiteSpace(text):
                    fields.Add(new(wire, text));
                    break;
                case decimal number when number != 0:
                    fields.Add(new(wire, number));
                    break;
                case int integer when integer != 0:
                    fields.Add(new(wire, integer));
                    break;
                case DateTimeOffset time when kind == "datetime":
                    fields.Add(new(wire, EventPayload.FormatTimestamp(time)));
                    break;
            }
        }

        return fields;
    }

    private static bool Has(List<KeyValuePair<string, object?>> fields, string key) =>
        fields.Exists(field => string.Equals(field.Key, key, StringComparison.Ordinal));
}
