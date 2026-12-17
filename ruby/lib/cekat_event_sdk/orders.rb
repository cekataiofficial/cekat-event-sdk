# frozen_string_literal: true

module CekatEventSdk
  # Purchase types Cekat reports on. Any other string is accepted and grouped as other.
  module PurchaseType
    ONE_TIME = "one_time"
    SUBSCRIPTION_NEW = "subscription_new"
    SUBSCRIPTION_RENEWAL = "subscription_renewal"
    SUBSCRIPTION_CHANGE = "subscription_change"
    TOP_UP = "top_up"
  end

  # Sales channels Cekat reports on. Any other string is accepted.
  module SalesChannel
    WHATSAPP = "whatsapp"
    WEBSITE = "website"
    APP = "app"
    MARKETPLACE = "marketplace"
    OFFLINE = "offline"
    OTHER = "other"
  end

  # Payment methods Cekat reports on. Any other string is accepted.
  module PaymentMethod
    QRIS = "qris"
    BANK_TRANSFER = "bank_transfer"
    EWALLET = "ewallet"
    CARD = "card"
    VA = "va"
    COD = "cod"
    PAYLATER = "paylater"
    OTHER = "other"
  end

  # Billing intervals of a subscription.
  module BillingInterval
    DAY = "day"
    WEEK = "week"
    MONTH = "month"
    YEAR = "year"
  end

  # One product line of an order. Credits of a top-up are the quantity; price is per unit.
  Item = Data.define(:product_id, :name, :quantity, :price, :sku, :variant, :category, :discount_amount) do
    def initialize(product_id:, name:, quantity:, price:, sku: nil, variant: nil, category: nil, discount_amount: nil)
      super
    end
  end

  ORDER_MEMBERS = %i[
    order_id amount currency order_number subtotal discount_amount shipping_amount tax_amount coupon_code product_name items
    purchase_type sales_channel payment_method payment_provider payment_due_at subscription_id plan_id plan billing_interval
    billing_interval_count period_start period_end refund_id reason canceled_by
  ].freeze
  private_constant :ORDER_MEMBERS

  # The typed input of an order event. Amounts are numbers in major units (150000 for Rp150.000,
  # 12.5 for $12.50); amount is required on created, paid and refunded, so 0 records a free order.
  # Dates are Time or DateTime values, sent in UTC. Unset, blank and zero optional values are left out.
  Order = Data.define(*ORDER_MEMBERS) do
    def initialize(order_id:, **optional)
      super(order_id: order_id, **ORDER_MEMBERS.drop(1).to_h { |name| [name, nil] }.merge(optional))
    end
  end

  SUBSCRIPTION_MEMBERS = %i[
    subscription_id plan_id plan previous_plan_id previous_plan amount currency sales_channel billing_interval
    billing_interval_count is_trial trial_ends_at ends_at change_type reason canceled_by
  ].freeze
  private_constant :SUBSCRIPTION_MEMBERS

  # The typed input of a subscription event. Revenue is always an order_paid event.
  Subscription = Data.define(*SUBSCRIPTION_MEMBERS) do
    def initialize(subscription_id:, **optional)
      defaults = SUBSCRIPTION_MEMBERS.drop(1).to_h { |name| [name, nil] }.merge(is_trial: false)
      super(subscription_id: subscription_id, **defaults.merge(optional))
    end
  end

  # Turns typed order and subscription inputs into wire properties. Cekat checks everything else,
  # so only presence of required fields and Ruby types are checked here.
  # @api private
  module TypedFields
    ORDER_FIELDS = {
      order_id: :string, order_number: :string, currency: :string, subtotal: :number, discount_amount: :number,
      shipping_amount: :number, tax_amount: :number, coupon_code: :string, product_name: :string, purchase_type: :string,
      sales_channel: :string, payment_method: :string, payment_provider: :string, payment_due_at: :time,
      subscription_id: :string, plan_id: :string, plan: :string, billing_interval: :string, billing_interval_count: :integer,
      period_start: :time, period_end: :time, refund_id: :string, reason: :string, canceled_by: :string
    }.freeze
    SUBSCRIPTION_FIELDS = {
      subscription_id: :string, plan_id: :string, plan: :string, previous_plan_id: :string, previous_plan: :string,
      currency: :string, sales_channel: :string, billing_interval: :string, billing_interval_count: :integer,
      trial_ends_at: :time, ends_at: :time, change_type: :string, reason: :string, canceled_by: :string
    }.freeze
    ITEM_FIELDS = { sku: :string, variant: :string, category: :string, discount_amount: :number }.freeze

    module_function

    # Returns the wire properties of an order. With amount_always the amount is sent whenever it
    # is set (created, paid, refunded); otherwise only together with a currency (canceled).
    def order(order, amount_always:)
      order = coerce(order, Order, "order")
      fields = collect(order, ORDER_FIELDS, "order")
      fields["amount"] = number(order.amount, "order.amount") if !order.amount.nil? && (amount_always || fields.key?("currency"))
      unless order.items.nil?
        raise ValidationError, "order.items must be an Array of CekatEventSdk::Item" unless order.items.is_a?(Array)

        fields["items"] = order.items.each_with_index.map { |line, index| item(line, index) } unless order.items.empty?
      end
      fields
    end

    # Returns the wire properties of a subscription; is_trial is sent only with_trial.
    def subscription(subscription, with_trial:)
      subscription = coerce(subscription, Subscription, "subscription")
      fields = collect(subscription, SUBSCRIPTION_FIELDS, "subscription")
      fields["amount"] = number(subscription.amount, "subscription.amount") if !subscription.amount.nil? && fields.key?("currency")
      if with_trial
        raise ValidationError, "subscription.is_trial must be true or false" unless [true, false].include?(subscription.is_trial)

        fields["is_trial"] = subscription.is_trial
      end
      fields
    end

    # Raises unless every required field ("a|b" means either) is present.
    def require(event_key, fields, *required)
      required.each do |name|
        alternatives = name.split("|")
        raise ValidationError, "#{event_key} requires #{alternatives.join(' or ')}" unless alternatives.any? { |key| fields.key?(key) }
      end
      fields
    end

    # Returns a copy of event whose properties also hold the typed fields; repeating one is an error.
    def merge(fields, event)
      # Anything else is returned unchanged so ordinary event validation reports it.
      return event unless event.is_a?(EventInput) && (event.properties.nil? || event.properties.is_a?(Hash))

      properties = event.properties || {}
      fields.each_key do |key|
        raise ValidationError, "properties must not contain #{key.inspect}; set it on the typed input" if properties.key?(key) || properties.key?(key.to_sym)
      end
      event.with(properties: properties.merge(fields))
    end

    def coerce(value, type, name)
      case value
      when type then value
      when Hash then type.new(**value.transform_keys(&:to_sym))
      else raise ValidationError, "#{name} must be a #{type.name} or Hash"
      end
    rescue ArgumentError => e
      raise ValidationError, "invalid #{name} attributes: #{e.message}"
    end

    def item(line, index)
      path = "order.items[#{index}]"
      line = coerce(line, Item, path)
      %i[product_id name].each do |name|
        raise ValidationError, "#{path}.#{name} must be a String" unless line.public_send(name).is_a?(String)
      end
      {
        "product_id" => line.product_id,
        "name" => line.name,
        "quantity" => number(line.quantity, "#{path}.quantity"),
        "price" => number(line.price, "#{path}.price")
      }.merge(collect(line, ITEM_FIELDS, path))
    end

    def collect(input, table, path)
      table.each_with_object({}) do |(name, kind), fields|
        value = input.public_send(name)
        next if value.nil?

        at = "#{path}.#{name}"
        case kind
        when :string
          raise ValidationError, "#{at} must be a String" unless value.is_a?(String)

          fields[name.to_s] = value unless value.strip.empty?
        when :number
          fields[name.to_s] = value unless number(value, at).zero?
        when :integer
          raise ValidationError, "#{at} must be an Integer" unless value.is_a?(Integer)

          fields[name.to_s] = value unless value.zero?
        else
          fields[name.to_s] = time(value, at)
        end
      end
    end

    def number(value, path)
      finite = value.is_a?(Integer) || (value.is_a?(Numeric) && value.real? && value.to_f.finite?)
      raise ValidationError, "#{path} must be a finite number" unless finite

      value
    end

    def time(value, path)
      raise ValidationError, "#{path} must be a Time or DateTime" unless value.is_a?(Time) || (defined?(::DateTime) && value.is_a?(::DateTime))

      utc = value.is_a?(Time) ? value.getutc : value.to_time.utc
      raise ValidationError, "#{path} must be between years 0001 and 9999" unless (1..9999).cover?(utc.year)

      utc.strftime("%Y-%m-%dT%H:%M:%S.%LZ")
    end
  end

  # Order events (created, paid, canceled, refunded) with a typed contract that Cekat checks.
  # Each method takes an Order (or Hash) and an EventInput, Hash, or keyword attributes, and raises
  # like Client#custom_event, plus ContractError (422).
  class Orders
    # @api private
    def initialize(track)
      @track = track
    end

    # An order was placed and is waiting for payment. Requires order_id, amount and currency.
    def created(order, event = nil, **attributes)
      send_event("order_created", TypedFields.order(order, amount_always: true), event, attributes, "order_id", "amount", "currency")
    end

    # An order was paid; the revenue event. Requires order_id, amount and currency; amount 0 is a free order.
    def paid(order, event = nil, **attributes)
      send_event("order_paid", TypedFields.order(order, amount_always: true), event, attributes, "order_id", "amount", "currency")
    end

    # An unpaid order expired or was cancelled. Requires order_id; amount is sent only with a currency.
    def canceled(order, event = nil, **attributes)
      send_event("order_canceled", TypedFields.order(order, amount_always: false), event, attributes, "order_id")
    end

    # All or part of a paid order was refunded. Requires order_id, refund_id, amount and currency.
    def refunded(order, event = nil, **attributes)
      send_event("order_refunded", TypedFields.order(order, amount_always: true), event, attributes, "order_id", "refund_id", "amount", "currency")
    end

    private

    def send_event(event_key, fields, event, attributes, *required)
      @track.call(event_key, fields, required, event, attributes)
    end
  end

  # Subscription events (started, changed, canceled) with a typed contract that Cekat checks.
  class Subscriptions
    # @api private
    def initialize(track)
      @track = track
    end

    # A subscription started, including a free trial (is_trial: true). Requires subscription_id and plan or plan_id.
    def started(subscription, event = nil, **attributes)
      @track.call("subscription_started", TypedFields.subscription(subscription, with_trial: true), %w[subscription_id plan|plan_id], event, attributes)
    end

    # A subscription changed plan. Requires subscription_id and plan or plan_id.
    def changed(subscription, event = nil, **attributes)
      @track.call("subscription_changed", TypedFields.subscription(subscription, with_trial: false), %w[subscription_id plan|plan_id], event, attributes)
    end

    # A subscription was cancelled; set ends_at for a cancellation at period end. Requires subscription_id.
    def canceled(subscription, event = nil, **attributes)
      @track.call("subscription_canceled", TypedFields.subscription(subscription, with_trial: false), %w[subscription_id], event, attributes)
    end
  end
end
