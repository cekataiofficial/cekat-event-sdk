using System.Net;

namespace Cekat.EventSdk.Tests;

public sealed class ClientPayloadTests
{
    private static readonly Order Paid = new() { OrderId = "ord_123", Amount = 125.75m, Currency = "IDR" };

    [Fact]
    public async Task Order_paid_sends_the_typed_contract_without_event_id_or_is_common()
    {
        var handler = new TestHttpMessageHandler().Respond(HttpStatusCode.OK);
        using var client = TestClients.Create(handler, context: new FixedVisitorContext("context-visitor"), time: new FixedTimeProvider(new DateTimeOffset(2026, 9, 13, 8, 15, 30, 250, TimeSpan.FromHours(7)).AddTicks(9999)));
        var acknowledgement = await client.Orders.PaidAsync(
            Paid,
            new EventInput(Email: " ada@example.com ", ContactName: " Ada ", Properties: new Dictionary<string, object?> { ["outlet"] = "Jakarta" }));

        Assert.Equal(new AcknowledgementShape(true, "accepted", "order_paid", ["order_id"]), new AcknowledgementShape(acknowledgement.Success, acknowledgement.Message, acknowledgement.EventKey, [.. acknowledgement.ValidatedProperties]));
        Assert.Null(acknowledgement.EventId);
        Assert.False(acknowledgement.Duplicate);
        Assert.Empty(acknowledgement.Warnings);
        var request = Assert.Single(handler.Requests);
        Assert.Equal(HttpMethod.Post, request.Method);
        Assert.Equal("https://example.test/api/v2/events/ingest", request.RequestUri!.ToString());
        Assert.Equal("Bearer", request.Headers.Authorization!.Scheme);
        Assert.Equal("secret-token", request.Headers.Authorization.Parameter);
        Assert.Equal("application/json", request.Content!.Headers.ContentType!.ToString());
        Assert.Matches(@"^cekat-event-sdk-dotnet/1\.0\.0 dotnet/\d+\.\d+\.\d+", string.Join(" ", request.Headers.GetValues("User-Agent")));

        var body = handler.Body;
        Assert.Equal("order_paid", body.GetProperty("event_key").GetString());
        Assert.False(body.TryGetProperty("is_common", out _));
        Assert.False(body.TryGetProperty("event_id", out _));
        Assert.Equal(" ada@example.com ", body.GetProperty("email").GetString());
        Assert.Equal(" Ada ", body.GetProperty("contact_name").GetString());
        Assert.Equal("context-visitor", body.GetProperty("visitor_id").GetString());
        Assert.Equal("2026-09-13T01:15:30.250Z", body.GetProperty("occurred_at").GetString());
        Assert.Equal("""{"outlet":"Jakarta","order_id":"ord_123","currency":"IDR","amount":125.75}""", body.GetProperty("properties").GetRawText());
        Assert.False(body.TryGetProperty("business_id", out _));
        Assert.False(body.TryGetProperty("phone_number", out _));
    }

    [Theory]
    [InlineData("user_registration", "{}")]
    [InlineData("user_login", "{}")]
    [InlineData("form_submitted", "{}")]
    [InlineData("order_created", """{"order_id":"ord_123","currency":"IDR","amount":125.75}""")]
    [InlineData("order_canceled", """{"order_id":"ord_123"}""")]
    [InlineData("order_refunded", """{"order_id":"ord_123","currency":"IDR","refund_id":"rf-1","amount":125.75}""")]
    [InlineData("subscription_started", """{"subscription_id":"sub-1","plan_id":"pro","is_trial":true}""")]
    [InlineData("subscription_changed", """{"subscription_id":"sub-1","plan_id":"pro"}""")]
    [InlineData("subscription_canceled", """{"subscription_id":"sub-1"}""")]
    [InlineData("signup_step", "{}")]
    public async Task Wrappers_send_fixed_keys_and_typed_properties(string eventKey, string properties)
    {
        var handler = new TestHttpMessageHandler().Respond(HttpStatusCode.OK);
        using var client = TestClients.Create(handler);
        var input = new EventInput(PhoneNumber: "+62", Properties: new Dictionary<string, object?>());
        var subscription = new Subscription { SubscriptionId = "sub-1", PlanId = "pro" };
        await (eventKey switch
        {
            "user_registration" => client.UserRegistrationAsync(input),
            "user_login" => client.UserLoginAsync(input),
            "form_submitted" => client.FormSubmittedAsync(input),
            "order_created" => client.Orders.CreatedAsync(Paid, input),
            "order_canceled" => client.Orders.CanceledAsync(new Order { OrderId = "ord_123", Amount = 5 }, input),
            "order_refunded" => client.Orders.RefundedAsync(Paid with { RefundId = "rf-1" }, input),
            "subscription_started" => client.Subscriptions.StartedAsync(subscription with { IsTrial = true }, input),
            "subscription_changed" => client.Subscriptions.ChangedAsync(subscription, input),
            "subscription_canceled" => client.Subscriptions.CanceledAsync(new Subscription { SubscriptionId = "sub-1" }, input),
            _ => client.CustomEventAsync(eventKey, input),
        });
        Assert.Equal(eventKey, handler.Body.GetProperty("event_key").GetString());
        Assert.Equal(properties, handler.Body.GetProperty("properties").GetRawText());
        Assert.False(handler.Body.TryGetProperty("is_common", out _));
    }

    [Fact]
    public async Task Items_utc_dates_blank_and_zero_values_and_free_orders()
    {
        var handler = new TestHttpMessageHandler().Respond(HttpStatusCode.OK);
        using var client = TestClients.Create(handler);
        await client.Orders.PaidAsync(
            new Order
            {
                OrderId = "INV-1",
                Amount = 0,
                Currency = "IDR",
                OrderNumber = " ",
                DiscountAmount = 0,
                CouponCode = "FREE100",
                PaymentDueAt = new DateTimeOffset(2026, 12, 20, 10, 0, 0, TimeSpan.FromHours(7)),
                Items = [new Item { ProductId = "SKU-1", Name = "Kelas", Quantity = 2, Price = 50000, Variant = "Pro" }],
            },
            new EventInput(Email: "a"));
        Assert.Equal(
            """{"order_id":"INV-1","currency":"IDR","coupon_code":"FREE100","payment_due_at":"2026-12-20T03:00:00.000Z","amount":0,"items":[{"product_id":"SKU-1","name":"Kelas","quantity":2,"price":50000,"variant":"Pro"}]}""",
            handler.Body.GetProperty("properties").GetRawText());
    }

    [Fact]
    public async Task Explicit_visitor_wins_and_scopes_precede_context()
    {
        var handler = new TestHttpMessageHandler().Respond(HttpStatusCode.OK).Respond(HttpStatusCode.OK).Respond(HttpStatusCode.OK);
        using var client = TestClients.Create(handler, context: new FixedVisitorContext("context"));
        await client.UserLoginAsync(new EventInput(Email: "a", VisitorId: " explicit "));
        Assert.Equal("explicit", handler.Body.GetProperty("visitor_id").GetString());

        using (AsyncLocalVisitorContext.Push("scoped"))
        {
            await client.UserLoginAsync(new EventInput(Email: "a", VisitorId: "  "));
        }

        Assert.Equal("scoped", handler.Body.GetProperty("visitor_id").GetString());
        await client.UserLoginAsync(new EventInput(Email: "a"));
        Assert.Equal("context", handler.Body.GetProperty("visitor_id").GetString());
    }

    [Fact]
    public async Task No_visitor_is_omitted()
    {
        var handler = new TestHttpMessageHandler().Respond(HttpStatusCode.OK);
        using var client = TestClients.Create(handler);
        await client.UserLoginAsync(new EventInput(Email: "a"));
        Assert.False(handler.Body.TryGetProperty("visitor_id", out _));
        Assert.False(handler.Body.TryGetProperty("properties", out _));
    }

    [Fact]
    public async Task Injected_http_client_is_not_disposed_and_owned_client_is()
    {
        var handler = new TestHttpMessageHandler().Respond(HttpStatusCode.OK);
        var http = new HttpClient(handler);
        using (var client = new CekatClient(TestHttpMessageHandler.Options(), http))
        {
            await client.UserLoginAsync(new EventInput(Email: "a"));
        }

        Assert.False(handler.Disposed);
        http.Dispose();
    }

    private sealed record AcknowledgementShape(bool Success, string Message, string EventKey, string[] Properties)
    {
        public bool Equals(AcknowledgementShape? other) =>
            other is not null && Success == other.Success && Message == other.Message && EventKey == other.EventKey && Properties.SequenceEqual(other.Properties);

        public override int GetHashCode() => HashCode.Combine(Success, Message, EventKey);
    }
}
