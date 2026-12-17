# frozen_string_literal: true

module CekatEventSdk
  # An identity-bearing event. At least one of email or phone_number must be nonblank.
  #
  # properties is nil (omitted) or a Hash with String or Symbol keys. Values may be nil, true,
  # false, Strings, Symbols, finite numbers (Integer, Float, BigDecimal, Rational), Arrays, and
  # Hashes of those. occurred_at (a Time or DateTime) defaults to the time of the call. Cekat
  # assigns the event ID.
  EventInput = Data.define(:email, :phone_number, :contact_name, :visitor_id, :properties, :occurred_at) do
    def initialize(email: nil, phone_number: nil, contact_name: nil, visitor_id: nil, properties: nil, occurred_at: nil)
      super
    end
  end
end
