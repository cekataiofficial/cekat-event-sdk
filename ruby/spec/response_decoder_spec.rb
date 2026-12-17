# frozen_string_literal: true

require "spec_helper"

RSpec.describe CekatEventSdk::ResponseDecoder do
  success = '{"success":true,"data":{"success":true,"message":"accepted","event_key":"order_paid","validated_properties":["order_id"],"extra":1}}'

  def decode(response)
    described_class.decode(response, 2)
  end

  it "decodes the strict success envelope" do
    ack = decode(FakeTransport.response(200, success))
    expect(ack).to have_attributes(success: true, message: "accepted", event_key: "order_paid", validated_properties: ["order_id"], raw_body: success)
  end

  [
    "{not-json",
    '{"success":false,"data":{"success":true,"message":"a","event_key":"k","validated_properties":[]}}',
    '{"success":true,"data":[]}',
    '{"success":true,"data":{"message":"a","event_key":"k","validated_properties":[]}}',
    '{"success":true,"data":{"success":true,"message":"","event_key":"k","validated_properties":[]}}',
    '{"success":true,"data":{"success":true,"message":"a","event_key":"","validated_properties":[]}}',
    '{"success":true,"data":{"success":true,"message":"a","event_key":"k","validated_properties":{}}}',
    '{"success":true,"data":{"success":true,"message":"a","event_key":"k","validated_properties":[1]}}'
  ].each do |body|
    it "treats #{body} as a decode error" do
      expect { decode(FakeTransport.response(200, body)) }.to raise_error(CekatEventSdk::ResponseDecodeError) { |error|
        expect(error).to have_attributes(raw_body: body, status: 200, attempts: 2, delivery_outcome_unknown?: false)
      }
    end
  end

  it "reports truncated and unreadable success bodies as decode errors" do
    expect { decode(FakeTransport.response(200, "a" * 65_536, truncated: true)) }
      .to raise_error(CekatEventSdk::ResponseDecodeError, /exceeds 65536 bytes/)
    failure = CekatEventSdk::Transport::Failure.new("EOFError: end of file reached")
    expect { decode(FakeTransport.response(200, '{"success":tr', failure: failure)) }
      .to raise_error(CekatEventSdk::ResponseDecodeError, /could not be read/) { |error| expect(error.cause).to eq(failure) }
  end

  it "maps structured errors to typed exceptions" do
    body = '{"success":false,"error":"defined server error","code":"fixture_code"}'
    { 400 => CekatEventSdk::ApiError, 401 => CekatEventSdk::AuthenticationError,
      404 => CekatEventSdk::EventDefinitionNotFoundError, 422 => CekatEventSdk::ContractError }.each do |status, klass|
      expect { decode(FakeTransport.response(status, body, reason: "Fallback")) }.to raise_error(klass) { |error|
        expect(error.class).to eq(klass)
        expect(error).to have_attributes(message: "defined server error", code: "fixture_code", status: status, raw_body: body,
                                         attempts: 2, delivery_outcome_unknown?: false)
      }
    end
  end

  it "decodes contract violations and the v2 acknowledgement fields leniently" do
    violation = '{"success":false,"error":"invalid","code":"contract_violation","errors":[' \
                '{"code":"missing_required","property":"order_id","message":"order_id is required"},{"code":1},' \
                '{"code":"invalid_type","property":"items[0].price","expected":"number","received":"string","hint":"send a number","message":"bad"}]}'
    expect { decode(FakeTransport.response(422, violation)) }.to raise_error(CekatEventSdk::ContractError) { |error|
      expect(error.errors).to eq([
                                   CekatEventSdk::Issue.new(code: "missing_required", message: "order_id is required", property: "order_id"),
                                   CekatEventSdk::Issue.new(code: "invalid_type", message: "bad", property: "items[0].price", expected: "number",
                                                            received: "string", hint: "send a number")
                                 ])
    }
    expect { decode(FakeTransport.response(422, "not json")) }.to raise_error(CekatEventSdk::ContractError) { |error| expect(error.errors).to eq([]) }

    duplicate = '{"success":true,"data":{"success":true,"message":"dup","event_key":"order_paid","validated_properties":[],' \
                '"event_id":"evt-1","duplicate":true,"contract_version":1,' \
                '"warnings":[{"code":"missing_recommended","property":"items","message":"items is recommended"}]}}'
    ack = decode(FakeTransport.response(202, duplicate))
    expect(ack).to have_attributes(event_id: "evt-1", duplicate?: true, contract_version: 1,
                                   warnings: [CekatEventSdk::Issue.new(code: "missing_recommended", property: "items", message: "items is recommended")])

    lenient = '{"success":true,"data":{"success":true,"message":"ok","event_key":"x","validated_properties":[],' \
              '"event_id":7,"duplicate":"yes","contract_version":-1,"warnings":{}}}'
    expect(decode(FakeTransport.response(200, lenient))).to have_attributes(event_id: nil, duplicate: false, contract_version: nil, warnings: [])
    expect { decode(FakeTransport.response(201, "{")) }.to raise_error(CekatEventSdk::ResponseDecodeError) { |error| expect(error.status).to eq(201) }
  end

  it "uses the reason phrase, then status text, for malformed error bodies" do
    {
      FakeTransport.response(418, "not json", reason: " Custom Reason ") => "Custom Reason",
      FakeTransport.response(418, '{"success":false,"error":""}') => "I'm a teapot",
      FakeTransport.response(504, '{"success":false,"error":"x","code":null}') => "Gateway Timeout",
      FakeTransport.response(599, "") => "HTTP 599"
    }.each do |response, message|
      expect { decode(response) }.to raise_error(CekatEventSdk::ApiError) { |error|
        expect(error.message).to eq(message)
        expect(error.code).to be_nil
      }
    end
  end
end
