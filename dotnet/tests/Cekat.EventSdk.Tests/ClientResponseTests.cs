using System.Net;
using System.Text;

namespace Cekat.EventSdk.Tests;

public sealed class ClientResponseTests
{
    [Theory]
    [InlineData("""{"data":{"success":true,"message":"m","event_key":"k","validated_properties":[]}}""")]
    [InlineData("""{"success":true}""")]
    [InlineData("""{"success":true,"data":[]}""")]
    [InlineData("""{"success":true,"data":{"success":false,"message":"m","event_key":"k","validated_properties":[]}}""")]
    [InlineData("""{"success":true,"data":{"success":"true","message":"m","event_key":"k","validated_properties":[]}}""")]
    [InlineData("""{"success":true,"data":{"success":true,"message":"","event_key":"k","validated_properties":[]}}""")]
    [InlineData("""{"success":true,"data":{"success":true,"message":"m","event_key":null,"validated_properties":[]}}""")]
    [InlineData("""{"success":true,"data":{"success":true,"message":"m","event_key":"k","validated_properties":{}}}""")]
    [InlineData("""{"success":true,"data":{"success":true,"message":"m","event_key":"k","validated_properties":["a",1]}}""")]
    [InlineData("not json")]
    public async Task Nonconforming_success_bodies_are_decode_errors(string body)
    {
        var handler = new TestHttpMessageHandler().Respond(HttpStatusCode.OK, body);
        using var client = TestClients.Create(handler);
        var error = await Assert.ThrowsAsync<CekatResponseDecodeException>(() => client.UserLoginAsync(new EventInput(Email: "a")));
        Assert.Equal((1, false, HttpStatusCode.OK, body), (error.Attempts, error.DeliveryOutcomeUnknown, error.StatusCode, error.RawBody));
    }

    [Fact]
    public async Task Unknown_success_fields_are_ignored()
    {
        const string body = """{"success":true,"extra":1,"data":{"success":true,"message":"m","event_key":"k","validated_properties":[],"more":{}}}""";
        var handler = new TestHttpMessageHandler().Respond(HttpStatusCode.OK, body);
        using var client = TestClients.Create(handler);
        var acknowledgement = await client.UserLoginAsync(new EventInput(Email: "a"));
        Assert.Equal(body, acknowledgement.RawBody);
    }

    [Fact]
    public async Task Oversized_success_body_is_rejected_and_bounded()
    {
        var stream = new ChunkedStream(new byte[16_384], new byte[16_384], new byte[16_384], new byte[16_384], new byte[10], new byte[5]);
        var handler = new TestHttpMessageHandler().Respond(HttpStatusCode.OK, stream);
        using var client = TestClients.Create(handler);
        var error = await Assert.ThrowsAsync<CekatResponseDecodeException>(() => client.UserLoginAsync(new EventInput(Email: "a")));
        Assert.Equal(65_536, error.GetRawBodyBytes().Length);
        Assert.Equal(5, stream.Consumed);
    }

    [Fact]
    public async Task Interrupted_success_body_is_a_decode_error_without_retry()
    {
        var handler = new TestHttpMessageHandler()
            .Respond(HttpStatusCode.OK, new InterruptedStream(Encoding.UTF8.GetBytes("""{"success":tr""")))
            .Respond(HttpStatusCode.OK);
        using var client = TestClients.Create(handler);
        var error = await Assert.ThrowsAsync<CekatResponseDecodeException>(() => client.UserLoginAsync(new EventInput(Email: "a")));
        Assert.IsType<IOException>(error.InnerException);
        Assert.Equal("""{"success":tr""", error.RawBody);
        Assert.Single(handler.Requests);
    }

    [Fact]
    public async Task Contract_violations_and_v2_acknowledgement_fields_are_decoded()
    {
        const string violation = """{"success":false,"error":"invalid","code":"contract_violation","errors":[{"code":"missing_required","property":"order_id","message":"order_id is required"},{"code":1},{"code":"invalid_type","property":"items[0].price","expected":"number","received":"string","hint":"send a number","message":"bad"}]}""";
        const string duplicate = """{"success":true,"data":{"success":true,"message":"dup","event_key":"order_paid","validated_properties":[],"event_id":"evt-1","duplicate":true,"contract_version":1,"warnings":[{"code":"missing_recommended","property":"items","message":"items is recommended"}]}}""";
        const string lenient = """{"success":true,"data":{"success":true,"message":"ok","event_key":"x","validated_properties":[],"event_id":7,"duplicate":"yes","contract_version":-1,"warnings":{}}}""";
        var handler = new TestHttpMessageHandler()
            .Respond(HttpStatusCode.UnprocessableContent, violation)
            .Respond(HttpStatusCode.UnprocessableContent, "not json")
            .Respond(HttpStatusCode.Accepted, duplicate)
            .Respond(HttpStatusCode.OK, lenient)
            .Respond(HttpStatusCode.Created, "{");
        using var client = TestClients.Create(handler);
        var input = new EventInput(Email: "a");

        var error = await Assert.ThrowsAsync<CekatContractException>(() => client.UserLoginAsync(input));
        Assert.Equal((HttpStatusCode.UnprocessableContent, "contract_violation", 1), (error.StatusCode, error.Code, error.Attempts));
        Assert.Equal([new Issue("missing_required", "order_id is required", "order_id"), new Issue("invalid_type", "bad", "items[0].price", "number", "string", "send a number")], error.Errors);
        Assert.Empty((await Assert.ThrowsAsync<CekatContractException>(() => client.UserLoginAsync(input))).Errors);

        var acknowledgement = await client.UserLoginAsync(input);
        Assert.Equal(("evt-1", true, (int?)1), (acknowledgement.EventId, acknowledgement.Duplicate, acknowledgement.ContractVersion));
        Assert.Equal([new Issue("missing_recommended", "items is recommended", "items")], acknowledgement.Warnings);

        var plain = await client.UserLoginAsync(input);
        Assert.Equal(((string?)null, false, (int?)null), (plain.EventId, plain.Duplicate, plain.ContractVersion));
        Assert.Empty(plain.Warnings);

        var decode = await Assert.ThrowsAsync<CekatResponseDecodeException>(() => client.UserLoginAsync(input));
        Assert.Equal(HttpStatusCode.Created, decode.StatusCode);
    }

    [Theory]
    [InlineData(HttpStatusCode.BadRequest, typeof(CekatApiException))]
    [InlineData(HttpStatusCode.Unauthorized, typeof(CekatAuthenticationException))]
    [InlineData(HttpStatusCode.NotFound, typeof(CekatEventDefinitionNotFoundException))]
    [InlineData(HttpStatusCode.Conflict, typeof(CekatApiException))]
    public async Task Structured_errors_are_typed(HttpStatusCode status, Type errorType)
    {
        const string body = """{"success":false,"error":"nope","code":"bad_thing"}""";
        var handler = new TestHttpMessageHandler().Respond(status, body);
        using var client = TestClients.Create(handler);
        var error = await Assert.ThrowsAnyAsync<CekatApiException>(() => client.UserLoginAsync(new EventInput(Email: "a")));
        Assert.IsType(errorType, error);
        Assert.Equal((status, "nope", "bad_thing", body, 1, false), (error.StatusCode, error.Message, error.Code, error.RawBody, error.Attempts, error.DeliveryOutcomeUnknown));
    }

    [Theory]
    [InlineData(418, "not json", null, "I'm a teapot")]
    [InlineData(422, """{"success":false,"error":""}""", null, "Unprocessable Content")]
    [InlineData(413, """{"success":false,"error":"x","code":5}""", null, "Content Too Large")]
    [InlineData(400, """{"success":true,"error":"x"}""", "Custom Reason", "Custom Reason")]
    [InlineData(599, "", null, "HTTP 599")]
    public async Task Error_messages_fall_back_to_reason_phrase_then_status_text(int status, string body, string? reason, string message)
    {
        var handler = new TestHttpMessageHandler().Respond((HttpStatusCode)status, body, response =>
        {
            // HTTP/2 has no reason phrase on the wire; HTTP/1.1 responses carry the server's phrase.
            response.Version = reason is null ? HttpVersion.Version20 : HttpVersion.Version11;
            response.ReasonPhrase = reason;
        });
        using var client = TestClients.Create(handler);
        var error = await Assert.ThrowsAnyAsync<CekatApiException>(() => client.UserLoginAsync(new EventInput(Email: "a")));
        Assert.Equal(message, error.Message);
        Assert.Null(error.Code);
    }

    [Fact]
    public async Task Error_body_is_truncated_to_the_limit()
    {
        var handler = new TestHttpMessageHandler().Respond(HttpStatusCode.BadRequest, new string('€', 30_000));
        using var client = TestClients.Create(handler);
        var error = await Assert.ThrowsAsync<CekatApiException>(() => client.UserLoginAsync(new EventInput(Email: "a")));
        Assert.Equal(65_536, error.GetRawBodyBytes().Length);
        Assert.Equal("Bad Request", error.Message);
    }
}
