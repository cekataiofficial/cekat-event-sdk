# frozen_string_literal: true

require "spec_helper"

RSpec.describe CekatEventSdk::Client do
  let(:token) { "token-that-must-not-leak" }

  let(:sleeps) { [] }
  let(:bounds) { [] }
  let(:random) do
    recorded = bounds
    Object.new.tap { |object| object.define_singleton_method(:rand) { |limit| (recorded << (limit - 1)) && 0 } }
  end

  def client(transport, **options)
    recorded = sleeps
    described_class.new(access_token: token, base_url: "https://ingest.example.test/", transport: transport,
                        sleeper: ->(seconds) { recorded << (seconds * 1000).round }, random: random, **options)
  end

  it "posts the fixed endpoint with authorization, content type, and user agent" do
    transport = FakeTransport.new
    ack = client(transport).user_login(email: "ada@example.test")

    expect(ack.message).to eq("accepted")
    request = transport.requests.first
    expect(request[:uri]).to eq("https://ingest.example.test/api/v2/events/ingest")
    expect(request[:headers]).to eq("Authorization" => "Bearer #{token}", "Content-Type" => "application/json",
                                    "User-Agent" => "cekat-event-sdk-ruby/#{CekatEventSdk::VERSION} ruby/#{RUBY_VERSION}")
    expect(request[:timeout]).to eq(3)
    expect(transport.payload).not_to have_key("business_id")
  end

  let(:order) { CekatEventSdk::Order.new(order_id: "ord-1", amount: 125.75, currency: "IDR") }

  it "maps every operation to its key with typed properties and no event_id or is_common" do
    transport = FakeTransport.new
    subject = client(transport)
    event = CekatEventSdk::EventInput.new(email: "ada@example.test", properties: { outlet: "A-1" })
    subscription = CekatEventSdk::Subscription.new(subscription_id: "sub-1", plan_id: "pro")
    subject.user_registration(event)
    subject.user_login({ email: "ada@example.test", properties: { outlet: "A-1" } })
    subject.form_submitted(event)
    subject.orders.created(order, email: "ada@example.test", properties: { outlet: "A-1" })
    subject.orders.paid({ order_id: "ord-1", amount: 125.75, currency: "IDR" }, event)
    subject.orders.canceled(CekatEventSdk::Order.new(order_id: "ord-1", amount: 5), event)
    subject.orders.refunded(order.with(refund_id: "rf-1"), event)
    subject.subscriptions.started(subscription, event)
    subject.subscriptions.changed(subscription, event)
    subject.subscriptions.canceled({ subscription_id: "sub-1" }, event)
    subject.custom_event("webinar_joined", event)

    11.times { |index| expect(transport.payload(index).keys).not_to include("event_id", "is_common") }
    summary = 11.times.map { |index| transport.payload(index).values_at("event_key", "properties") }
    outlet = { "outlet" => "A-1" }
    typed = outlet.merge("order_id" => "ord-1", "currency" => "IDR", "amount" => 125.75)
    expect(summary).to eq([
                            ["user_registration", outlet],
                            ["user_login", outlet],
                            ["form_submitted", outlet],
                            ["order_created", typed],
                            ["order_paid", typed],
                            ["order_canceled", outlet.merge("order_id" => "ord-1")],
                            ["order_refunded", outlet.merge("order_id" => "ord-1", "currency" => "IDR", "refund_id" => "rf-1", "amount" => 125.75)],
                            ["subscription_started", outlet.merge("subscription_id" => "sub-1", "plan_id" => "pro", "is_trial" => false)],
                            ["subscription_changed", outlet.merge("subscription_id" => "sub-1", "plan_id" => "pro")],
                            ["subscription_canceled", outlet.merge("subscription_id" => "sub-1")],
                            ["webinar_joined", outlet]
                          ])
  end

  it "sends items, UTC dates and a free order amount, leaving out blank and zero values" do
    transport = FakeTransport.new
    properties = { outlet: "Jakarta" }
    client(transport).orders.paid(
      CekatEventSdk::Order.new(order_id: "INV-1", amount: 0, currency: "IDR", order_number: " ", discount_amount: 0, coupon_code: "FREE100",
                               payment_due_at: Time.new(2026, 12, 20, 10, 0, 0, "+07:00"),
                               items: [CekatEventSdk::Item.new(product_id: "SKU-1", name: "Kelas", quantity: 2, price: 50_000, variant: "Pro")]),
      email: "a@b.c", properties: properties
    )
    expect(transport.payload["properties"]).to eq(
      "outlet" => "Jakarta", "order_id" => "INV-1", "currency" => "IDR", "coupon_code" => "FREE100", "payment_due_at" => "2026-12-20T03:00:00.000Z",
      "amount" => 0, "items" => [{ "product_id" => "SKU-1", "name" => "Kelas", "quantity" => 2, "price" => 50_000, "variant" => "Pro" }]
    )
    expect(properties).to eq(outlet: "Jakarta")
  end

  it "checks typed inputs before any request" do
    transport = FakeTransport.new
    orders = client(transport).orders
    subscriptions = client(transport).subscriptions
    {
      "order_paid requires order_id" => -> { orders.paid({ order_id: " ", amount: 1, currency: "IDR" }, email: "a@b.c") },
      "order_paid requires amount" => -> { orders.paid({ order_id: "o", currency: "IDR" }, email: "a@b.c") },
      "order_created requires currency" => -> { orders.created({ order_id: "o", amount: 1, currency: " " }, email: "a@b.c") },
      "order_refunded requires refund_id" => -> { orders.refunded(order, email: "a@b.c") },
      "subscription_started requires plan or plan_id" => -> { subscriptions.started({ subscription_id: "s" }, email: "a@b.c") },
      "order.amount" => -> { orders.paid({ order_id: "o", amount: Float::NAN, currency: "IDR" }, email: "a@b.c") },
      "order.items[0].quantity" => -> { orders.paid(order.with(items: [{ product_id: "p", name: "n", quantity: Float::INFINITY, price: 1 }]), email: "a@b.c") },
      "order.currency must be a String" => -> { orders.paid(order.with(currency: :idr), email: "a@b.c") },
      "invalid order attributes" => -> { orders.paid({ order_id: "o", unknown: 1 }, email: "a@b.c") },
      "order must be" => -> { orders.paid("o", email: "a@b.c") },
      '"amount"' => -> { orders.paid(order, email: "a@b.c", properties: { amount: 2 }) },
      "properties.amount" => -> { orders.paid(order.with(amount: 1e16), email: "a@b.c") },
      "email or phone number" => -> { orders.paid(order, contact_name: "Ada") }
    }.each do |message, call|
      expect(&call).to raise_error(CekatEventSdk::ValidationError, a_string_including(message))
    end
    expect(transport.requests).to be_empty
  end

  it "raises ContractError for a 422 without retrying" do
    body = '{"success":false,"error":"invalid","code":"contract_violation",' \
           '"errors":[{"code":"missing_required","property":"order_id","message":"order_id is required"}]}'
    transport = FakeTransport.new([FakeTransport.response(422, body)])
    expect { client(transport).orders.paid(order, email: "a@b.c") }.to raise_error(CekatEventSdk::ContractError) { |error|
      expect(error).to have_attributes(status: 422, code: "contract_violation", attempts: 1)
      expect(error.errors).to eq([CekatEventSdk::Issue.new(code: "missing_required", property: "order_id", message: "order_id is required")])
    }
    expect(transport.requests.size).to eq(1)
  end

  it "validates configuration and input before any request" do
    transport = FakeTransport.new
    subject = client(transport)
    [
      -> { subject.user_login(contact_name: "Ada") },
      -> { subject.user_login(email: "a@b.c", unknown: 1) },
      -> { subject.user_login(CekatEventSdk::EventInput.new(email: "a@b.c"), email: "a@b.c") },
      -> { subject.user_login("a@b.c") },
      -> { subject.custom_event(" ", email: "a@b.c") }
    ].each { |call| expect(&call).to raise_error(CekatEventSdk::ValidationError) }
    expect(transport.requests).to be_empty

    [
      { access_token: " " }, { access_token: nil }, { timeout: 0 }, { timeout: Float::INFINITY }, { retry_count: -1 }, { retry_count: 1.5 },
      { base_url: "t.cekat.ai" }, { base_url: "ftp://t.cekat.ai" }, { base_url: "https://user:pass@t.cekat.ai" },
      { base_url: "https://t.cekat.ai/events" }, { base_url: "https://t.cekat.ai/?q" }, { base_url: "https://t.cekat.ai/#x" }
    ].each do |options|
      expect { described_class.new(access_token: token, **options) }.to raise_error(CekatEventSdk::ValidationError)
    end
    expect(described_class.new(access_token: token, base_url: "HTTP://127.0.0.1:8080/").base_url).to eq("http://127.0.0.1:8080")
    expect(described_class.new(access_token: token).base_url).to eq("https://t.cekat.ai")
  end

  it "uses the visitor scope with explicit visitor precedence" do
    transport = FakeTransport.new
    subject = client(transport)
    subject.with_visitor_id(" scoped ") do
      subject.user_login(email: "a@b.c")
      subject.user_login(email: "a@b.c", visitor_id: " explicit ")
      subject.user_login(email: "a@b.c", visitor_id: " ")
    end
    subject.user_login(email: "a@b.c")
    custom = Struct.new(:current_visitor_id).new("custom")
    client(transport, visitor_context: custom).user_login(email: "a@b.c")

    expect(5.times.map { |index| transport.payload(index)["visitor_id"] }).to eq(["scoped", "explicit", "scoped", nil, "custom"])
  end

  [429, 500, 502, 503, 504].each do |status|
    it "retries transient status #{status} with an identical body" do
      transport = FakeTransport.new([FakeTransport.response(status, "transient"), FakeTransport.success])
      client(transport).orders.paid(order, email: "a@b.c")
      expect(transport.requests.size).to eq(2)
      expect(transport.requests.map { |request| request[:body] }.uniq.size).to eq(1)
    end
  end

  it "does not retry permanent statuses" do
    [400, 401, 404, 409, 422, 501].each do |status|
      transport = FakeTransport.new([FakeTransport.response(status, '{"success":false,"error":"permanent"}')])
      expect { client(transport).user_login(email: "a@b.c") }.to raise_error(CekatEventSdk::ApiError) { |error|
        expect(error).to have_attributes(status: status, attempts: 1)
      }
      expect(transport.requests.size).to eq(1)
    end
    expect(sleeps).to be_empty
  end

  it "exhausts retries using capped exponential jitter bounds" do
    transport = FakeTransport.new(Array.new(7) { FakeTransport.response(500, '{"success":false,"error":"temporary"}') })
    expect { client(transport, retry_count: 6).user_login(email: "a@b.c") }.to raise_error(CekatEventSdk::ApiError) { |error|
      expect(error).to have_attributes(attempts: 7, status: 500)
    }
    expect(bounds).to eq([100, 200, 400, 800, 1000, 1000])
  end

  it "retries transport failures and reports an unknown outcome without leaking the token" do
    transport = FakeTransport.new([
                                    CekatEventSdk::Transport::Failure.new("Errno::ECONNRESET: reset"),
                                    FakeTransport.response(503, ""),
                                    CekatEventSdk::Transport::Failure.new("Net::ReadTimeout: final")
                                  ])
    subject = client(transport)
    expect { subject.user_login(email: "a@b.c") }.to raise_error(CekatEventSdk::TransportError) { |error|
      expect(error).to have_attributes(attempts: 3, delivery_outcome_unknown?: true)
      expect(error.cause.message).to include("final")
      expect([error.message, error.inspect, error.cause.inspect, subject.inspect, subject.to_s].join).not_to include(token)
    }
  end

  it "raises Retry-After delays and stops beyond five seconds" do
    transport = FakeTransport.new([
                                    FakeTransport.response(429, "slow", headers: { "retry-after" => "2" }),
                                    FakeTransport.response(503, "slow", headers: { "Retry-After" => "soon" }),
                                    FakeTransport.success
                                  ])
    client(transport).user_login(email: "a@b.c")
    expect(sleeps).to eq([2000, 0])

    capped = FakeTransport.new([FakeTransport.response(503, "maintenance", headers: { "Retry-After" => "6" }, reason: "Service Unavailable")])
    expect { client(capped).user_login(email: "a@b.c") }.to raise_error(CekatEventSdk::ApiError) { |error|
      expect(error).to have_attributes(status: 503, attempts: 1, message: "Service Unavailable")
    }
    expect(capped.requests.size).to eq(1)
  end

  it "never retries an accepted 200 whose body read failed, but retries a retryable status" do
    failure = CekatEventSdk::Transport::Failure.new("EOFError: end of file reached")
    accepted = FakeTransport.new([FakeTransport.response(200, '{"success":tr', failure: failure)])
    expect { client(accepted).user_login(email: "a@b.c") }.to raise_error(CekatEventSdk::ResponseDecodeError) { |error|
      expect(error).to have_attributes(attempts: 1, delivery_outcome_unknown?: false)
    }
    expect(accepted.requests.size).to eq(1)

    retryable = FakeTransport.new([FakeTransport.response(500, "", failure: failure), FakeTransport.success])
    client(retryable).user_login(email: "a@b.c")
    expect(retryable.requests.size).to eq(2)
  end
end
