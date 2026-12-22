package cekat

import (
	"context"
	"math"
	"strconv"
	"strings"
	"time"
)

// Purchase types. Any other string is accepted and grouped as other by Cekat.
const (
	PurchaseOneTime             = "one_time"
	PurchaseSubscriptionNew     = "subscription_new"
	PurchaseSubscriptionRenewal = "subscription_renewal"
	PurchaseSubscriptionChange  = "subscription_change"
	PurchaseTopUp               = "top_up"
)

// Sales channels.
const (
	ChannelWhatsApp    = "whatsapp"
	ChannelWebsite     = "website"
	ChannelApp         = "app"
	ChannelMarketplace = "marketplace"
	ChannelOffline     = "offline"
	ChannelOther       = "other"
)

// Payment methods.
const (
	PaymentQRIS         = "qris"
	PaymentBankTransfer = "bank_transfer"
	PaymentEWallet      = "ewallet"
	PaymentCard         = "card"
	PaymentVA           = "va"
	PaymentCOD          = "cod"
	PaymentPayLater     = "paylater"
	PaymentOther        = "other"
)

// Billing intervals.
const (
	IntervalDay   = "day"
	IntervalWeek  = "week"
	IntervalMonth = "month"
	IntervalYear  = "year"
)

// Item is one product line of an order. Price is the unit price in the
// order's currency; DiscountAmount is the discount on the whole line.
type Item struct {
	ProductID      string  `json:"product_id"`
	Name           string  `json:"name"`
	Quantity       float64 `json:"quantity"`
	Price          float64 `json:"price"`
	SKU            string  `json:"sku,omitempty"`
	Variant        string  `json:"variant,omitempty"`
	Category       string  `json:"category,omitempty"`
	DiscountAmount float64 `json:"discount_amount,omitempty"`
}

// Order is the typed input of the order events. Amounts are in major units
// (150000 for Rp150.000, 12.5 for $12.50). Amount is always sent on
// Orders.Created, Orders.Paid and Orders.Refunded, so 0 records a free order;
// on Orders.Canceled it is sent when Currency is set. Other zero values are
// left out. See https://github.com/cekataiofficial/cekat-event-sdk for which
// fields each event requires.
type Order struct {
	OrderID         string    `json:"order_id"`
	OrderNumber     string    `json:"order_number,omitempty"`
	Amount          float64   `json:"amount"`
	Currency        string    `json:"currency,omitempty"`
	Subtotal        float64   `json:"subtotal,omitempty"`
	DiscountAmount  float64   `json:"discount_amount,omitempty"`
	ShippingAmount  float64   `json:"shipping_amount,omitempty"`
	TaxAmount       float64   `json:"tax_amount,omitempty"`
	CouponCode      string    `json:"coupon_code,omitempty"`
	ProductName     string    `json:"product_name,omitempty"`
	Items           []Item    `json:"items,omitempty"`
	PurchaseType    string    `json:"purchase_type,omitempty"`
	SalesChannel    string    `json:"sales_channel,omitempty"`
	PaymentMethod   string    `json:"payment_method,omitempty"`
	PaymentProvider string    `json:"payment_provider,omitempty"`
	PaymentDueAt    time.Time `json:"payment_due_at,omitempty"`
	// Subscription fields, required when PurchaseType is subscription_*.
	SubscriptionID       string    `json:"subscription_id,omitempty"`
	PlanID               string    `json:"plan_id,omitempty"`
	Plan                 string    `json:"plan,omitempty"`
	BillingInterval      string    `json:"billing_interval,omitempty"`
	BillingIntervalCount int       `json:"billing_interval_count,omitempty"`
	PeriodStart          time.Time `json:"period_start,omitempty"`
	PeriodEnd            time.Time `json:"period_end,omitempty"`
	// Refund and cancellation fields.
	RefundID   string `json:"refund_id,omitempty"`
	Reason     string `json:"reason,omitempty"`
	CanceledBy string `json:"canceled_by,omitempty"`
}

// Subscription is the typed input of the subscription events. Use them only
// for what has no payment: a paid start or renewal is Orders.Paid.
type Subscription struct {
	SubscriptionID       string    `json:"subscription_id"`
	PlanID               string    `json:"plan_id,omitempty"`
	Plan                 string    `json:"plan,omitempty"`
	PreviousPlanID       string    `json:"previous_plan_id,omitempty"`
	PreviousPlan         string    `json:"previous_plan,omitempty"`
	Amount               float64   `json:"amount,omitempty"`
	Currency             string    `json:"currency,omitempty"`
	SalesChannel         string    `json:"sales_channel,omitempty"`
	BillingInterval      string    `json:"billing_interval,omitempty"`
	BillingIntervalCount int       `json:"billing_interval_count,omitempty"`
	IsTrial              bool      `json:"is_trial,omitempty"`
	TrialEndsAt          time.Time `json:"trial_ends_at,omitempty"`
	EndsAt               time.Time `json:"ends_at,omitempty"`
	ChangeType           string    `json:"change_type,omitempty"`
	Reason               string    `json:"reason,omitempty"`
	CanceledBy           string    `json:"canceled_by,omitempty"`
}

// Orders submits the predefined order events.
type Orders struct{ client *Client }

// Subscriptions submits the predefined subscription events.
type Subscriptions struct{ client *Client }

// Created records an order placed but not yet paid (bank transfer, virtual
// account, cash on delivery). Requires OrderID and Currency.
func (o *Orders) Created(ctx context.Context, order Order, event Event) (*Acknowledgement, error) {
	return o.client.typed(ctx, "order_created", orderFields(order, true), event, "order_id", "currency")
}

// Paid records a payment: a one-time purchase, a subscription start or
// renewal, a top-up, or a free order (Amount 0). Requires OrderID and
// Currency; a renewal needs a new OrderID.
func (o *Orders) Paid(ctx context.Context, order Order, event Event) (*Acknowledgement, error) {
	return o.client.typed(ctx, "order_paid", orderFields(order, true), event, "order_id", "currency")
}

// Canceled records an order that will not be paid. Requires OrderID.
func (o *Orders) Canceled(ctx context.Context, order Order, event Event) (*Acknowledgement, error) {
	return o.client.typed(ctx, "order_canceled", orderFields(order, strings.TrimSpace(order.Currency) != ""), event, "order_id")
}

// Refunded records one full or partial refund; Amount is the refunded
// amount. Requires OrderID, RefundID and Currency.
func (o *Orders) Refunded(ctx context.Context, order Order, event Event) (*Acknowledgement, error) {
	return o.client.typed(ctx, "order_refunded", orderFields(order, true), event, "order_id", "refund_id", "currency")
}

// Started records a subscription that starts without a payment, such as a
// free trial (IsTrial). Requires SubscriptionID and Plan or PlanID.
func (s *Subscriptions) Started(ctx context.Context, subscription Subscription, event Event) (*Acknowledgement, error) {
	fields := subscriptionFields(subscription)
	fields["is_trial"] = subscription.IsTrial
	return s.client.typed(ctx, "subscription_started", fields, event, "subscription_id", "plan|plan_id")
}

// Changed records a plan change. Requires SubscriptionID and Plan or PlanID.
// A proration charge is a separate Orders.Paid.
func (s *Subscriptions) Changed(ctx context.Context, subscription Subscription, event Event) (*Acknowledgement, error) {
	return s.client.typed(ctx, "subscription_changed", subscriptionFields(subscription), event, "subscription_id", "plan|plan_id")
}

// Canceled records a cancellation; EndsAt is when access ends for a cancel
// at period end. Requires SubscriptionID.
func (s *Subscriptions) Canceled(ctx context.Context, subscription Subscription, event Event) (*Acknowledgement, error) {
	return s.client.typed(ctx, "subscription_canceled", subscriptionFields(subscription), event, "subscription_id")
}

func orderFields(order Order, withAmount bool) map[string]any {
	fields := map[string]any{}
	putString(fields, "order_id", order.OrderID)
	putString(fields, "order_number", order.OrderNumber)
	if withAmount {
		fields["amount"] = order.Amount
	}
	putString(fields, "currency", order.Currency)
	putNumber(fields, "subtotal", order.Subtotal)
	putNumber(fields, "discount_amount", order.DiscountAmount)
	putNumber(fields, "shipping_amount", order.ShippingAmount)
	putNumber(fields, "tax_amount", order.TaxAmount)
	putString(fields, "coupon_code", order.CouponCode)
	putString(fields, "product_name", order.ProductName)
	if len(order.Items) > 0 {
		items := make([]any, len(order.Items))
		for index, item := range order.Items {
			line := map[string]any{"product_id": item.ProductID, "name": item.Name, "quantity": item.Quantity, "price": item.Price}
			putString(line, "sku", item.SKU)
			putString(line, "variant", item.Variant)
			putString(line, "category", item.Category)
			putNumber(line, "discount_amount", item.DiscountAmount)
			items[index] = line
		}
		fields["items"] = items
	}
	putString(fields, "purchase_type", order.PurchaseType)
	putString(fields, "sales_channel", order.SalesChannel)
	putString(fields, "payment_method", order.PaymentMethod)
	putString(fields, "payment_provider", order.PaymentProvider)
	putTime(fields, "payment_due_at", order.PaymentDueAt)
	putString(fields, "subscription_id", order.SubscriptionID)
	putString(fields, "plan_id", order.PlanID)
	putString(fields, "plan", order.Plan)
	putString(fields, "billing_interval", order.BillingInterval)
	putInt(fields, "billing_interval_count", order.BillingIntervalCount)
	putTime(fields, "period_start", order.PeriodStart)
	putTime(fields, "period_end", order.PeriodEnd)
	putString(fields, "refund_id", order.RefundID)
	putString(fields, "reason", order.Reason)
	putString(fields, "canceled_by", order.CanceledBy)
	return fields
}

func subscriptionFields(subscription Subscription) map[string]any {
	fields := map[string]any{}
	putString(fields, "subscription_id", subscription.SubscriptionID)
	putString(fields, "plan_id", subscription.PlanID)
	putString(fields, "plan", subscription.Plan)
	putString(fields, "previous_plan_id", subscription.PreviousPlanID)
	putString(fields, "previous_plan", subscription.PreviousPlan)
	if strings.TrimSpace(subscription.Currency) != "" {
		fields["amount"] = subscription.Amount
	}
	putString(fields, "currency", subscription.Currency)
	putString(fields, "sales_channel", subscription.SalesChannel)
	putString(fields, "billing_interval", subscription.BillingInterval)
	putInt(fields, "billing_interval_count", subscription.BillingIntervalCount)
	putTime(fields, "trial_ends_at", subscription.TrialEndsAt)
	putTime(fields, "ends_at", subscription.EndsAt)
	putString(fields, "change_type", subscription.ChangeType)
	putString(fields, "reason", subscription.Reason)
	putString(fields, "canceled_by", subscription.CanceledBy)
	return fields
}

func putString(fields map[string]any, key, value string) {
	if strings.TrimSpace(value) != "" {
		fields[key] = value
	}
}

func putNumber(fields map[string]any, key string, value float64) {
	if value != 0 {
		fields[key] = value
	}
}

func putInt(fields map[string]any, key string, value int) {
	if value != 0 {
		fields[key] = value
	}
}

func putTime(fields map[string]any, key string, value time.Time) {
	if !value.IsZero() {
		fields[key] = value.UTC().Format(occurredAtLayout)
	}
}

// typed checks the required fields, merges the typed fields with
// event.Properties (whose keys must not repeat a typed field) and submits.
// Formats, bounds and enum values are checked by Cekat, which answers with a
// ContractError listing every invalid property.
func (c *Client) typed(ctx context.Context, eventKey string, fields map[string]any, event Event, required ...string) (*Acknowledgement, error) {
	for _, name := range required {
		present := false
		for _, alternative := range strings.Split(name, "|") {
			_, ok := fields[alternative]
			present = present || ok
		}
		if !present {
			return nil, &ValidationError{Message: eventKey + " requires " + strings.ReplaceAll(name, "|", " or ")}
		}
	}
	for _, key := range []string{"amount", "subtotal", "discount_amount", "shipping_amount", "tax_amount"} {
		if value, ok := fields[key].(float64); ok && (math.IsNaN(value) || math.IsInf(value, 0)) {
			return nil, &ValidationError{Message: key + " must be a finite number"}
		}
	}
	properties := make(map[string]any, len(fields)+len(event.Properties))
	for key, value := range event.Properties {
		if _, typed := fields[key]; typed {
			return nil, &ValidationError{Message: "properties must not contain " + strconv.Quote(key) + "; set it on the typed input"}
		}
		properties[key] = value
	}
	for key, value := range fields {
		properties[key] = value
	}
	event.Properties = properties
	return c.track(ctx, eventKey, event)
}
