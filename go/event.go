package cekat

import "time"

// Event is an identity-bearing event submitted to Cekat.
type Event struct {
	Email       string
	PhoneNumber string
	ContactName string
	VisitorID   string
	// OccurredAt is when the event happened. When zero, the SDK uses the time of
	// the call. It is sent in UTC with millisecond precision. Cekat accepts it
	// within the last 24 hours and at most 1 hour ahead.
	OccurredAt time.Time
	// Properties are extra event data. On Orders and Subscriptions they are
	// stored next to the typed fields and must not repeat them. They are
	// encoded with encoding/json, so values such as time.Time,
	// pointers, structs, and types implementing json.Marshaler use their standard
	// JSON form. The encoded result must contain only finite numbers and integers
	// within ±(2^53-1).
	Properties map[string]any
}

// Acknowledgement is Cekat's response to a successfully accepted event.
type Acknowledgement struct {
	Success             bool
	Message             string
	EventKey            string
	ValidatedProperties []string
	// EventID is the ID Cekat stored the event under. For order and
	// subscription events it is derived from the natural key (order_id,
	// refund_id or subscription_id), so a resend returns the same ID.
	EventID string
	// Duplicate is true when the event was already accepted earlier; this
	// call stored nothing new. It is a success.
	Duplicate bool
	// ContractVersion is set on order and subscription events.
	ContractVersion *int
	// Warnings are remarks that did not block the event, such as a missing
	// recommended property or an unknown one.
	Warnings []Issue
	RawBody  []byte
}

// Issue is one property-level remark from Cekat: a warning on an accepted
// event, or a violation in a ContractError. Property is a path such as
// "items[1].price".
type Issue struct {
	Code     string `json:"code"`
	Property string `json:"property,omitempty"`
	Expected string `json:"expected,omitempty"`
	Received string `json:"received,omitempty"`
	Hint     string `json:"hint,omitempty"`
	Message  string `json:"message"`
}

// Client submits Cekat events using its configured access token.
type Client struct {
	// Orders submits order_created, order_paid, order_canceled and
	// order_refunded.
	Orders *Orders
	// Subscriptions submits subscription_started, subscription_changed and
	// subscription_canceled.
	Subscriptions *Subscriptions
	accessToken   string
	config        config
}

type wirePayload struct {
	EventKey    string         `json:"event_key"`
	OccurredAt  string         `json:"occurred_at"`
	ContactName string         `json:"contact_name,omitempty"`
	PhoneNumber string         `json:"phone_number,omitempty"`
	Email       string         `json:"email,omitempty"`
	VisitorID   string         `json:"visitor_id,omitempty"`
	Properties  map[string]any `json:"properties,omitempty"`
}
