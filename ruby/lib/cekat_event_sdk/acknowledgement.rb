# frozen_string_literal: true

module CekatEventSdk
  # Cekat accepted the event for asynchronous processing. This does not confirm durable
  # storage, identity resolution, delivery completion, or analytics availability.
  #
  # event_id is the ID Cekat assigned; for order and subscription events it is derived from the
  # order, refund or subscription ID. duplicate is true when Cekat already had the event and did not
  # store it again (still a success). contract_version is the contract the event was checked against,
  # and warnings lists Issues that did not reject the event, such as a missing recommended property.
  Acknowledgement = Data.define(:success, :message, :event_key, :validated_properties, :raw_body, :event_id, :duplicate, :contract_version, :warnings) do
    def initialize(success:, message:, event_key:, validated_properties:, raw_body:, event_id: nil, duplicate: false, contract_version: nil, warnings: [])
      super
    end

    alias_method :duplicate?, :duplicate
  end

  # A remark about one property: a contract violation in a ContractError, or a warning in an
  # Acknowledgement. Optional members are nil when Cekat did not send them.
  Issue = Data.define(:code, :message, :property, :expected, :received, :hint) do
    def initialize(code:, message:, property: nil, expected: nil, received: nil, hint: nil)
      super
    end
  end
end
