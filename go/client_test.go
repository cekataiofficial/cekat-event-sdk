package cekat

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"math"
	"net/http"
	"net/http/httptest"
	"strings"
	"sync"
	"testing"
	"time"
)

type countingRoundTripper struct {
	mu    sync.Mutex
	calls int
}

func (rt *countingRoundTripper) RoundTrip(*http.Request) (*http.Response, error) {
	rt.mu.Lock()
	defer rt.mu.Unlock()
	rt.calls++
	return nil, errors.New("transport should not be called for invalid events")
}

func (rt *countingRoundTripper) Calls() int {
	rt.mu.Lock()
	defer rt.mu.Unlock()
	return rt.calls
}

func TestPayloadVisitorPrecedence(t *testing.T) {
	tests := []struct {
		name     string
		explicit string
		context  string
		want     string
	}{
		{name: "trimmed explicit visitor takes precedence", explicit: "  event-visitor  ", context: "context-visitor", want: "event-visitor"},
		{name: "blank explicit visitor falls back to context", explicit: " \t ", context: "context-visitor", want: "context-visitor"},
		{name: "no visitor omits payload visitor", want: ""},
	}

	for _, test := range tests {
		t.Run(test.name, func(t *testing.T) {
			payload, err := buildPayload(WithVisitorID(context.Background(), test.context), "order_paid", Event{
				Email:     "ada@example.test",
				VisitorID: test.explicit,
			})
			if err != nil {
				t.Fatalf("buildPayload() error = %v", err)
			}
			if payload.VisitorID != test.want {
				t.Errorf("payload.VisitorID = %q, want %q", payload.VisitorID, test.want)
			}
		})
	}
}

func TestBuildPayloadNilContextOmitsBlankVisitor(t *testing.T) {
	payload, err := buildPayload(nil, "order_paid", Event{
		Email:     "ada@example.test",
		VisitorID: " \t ",
	})
	if err != nil {
		t.Fatalf("buildPayload() error = %v", err)
	}
	if payload.VisitorID != "" {
		t.Errorf("payload.VisitorID = %q, want empty string", payload.VisitorID)
	}
}

func TestClientRequestInvalidInputPrecedesRoundTripper(t *testing.T) {
	roundTripper := &countingRoundTripper{}
	client, err := New("access-token", WithHTTPClient(&http.Client{Transport: roundTripper}))
	if err != nil {
		t.Fatalf("New() error = %v", err)
	}
	for _, event := range []Event{{ContactName: "Ada"}, {Email: "ada@example.test", Properties: map[string]any{"secret": func() {}}}} {
		_, err := client.Orders.Paid(context.Background(), Order{OrderID: "ord-1", Amount: 125.75, Currency: "IDR"}, event)
		var validationErr *ValidationError
		if !errors.As(err, &validationErr) {
			t.Fatalf("OrderPaid() error = %T %v, want *ValidationError", err, err)
		}
	}
	if got := roundTripper.Calls(); got != 0 {
		t.Errorf("RoundTripper calls = %d, want 0", got)
	}
}

func TestBuildPayloadValidationPrecedesRoundTripper(t *testing.T) {
	roundTripper := &countingRoundTripper{}
	client, err := New("access-token", WithHTTPClient(&http.Client{Transport: roundTripper}))
	if err != nil {
		t.Fatalf("New() error = %v", err)
	}
	if client.config.httpClient.Transport != roundTripper {
		t.Fatal("client did not retain test RoundTripper")
	}

	invalidEvents := []Event{
		{ContactName: "Ada"},
		{Email: "ada@example.test", Properties: map[string]any{"secret": func() {}}},
	}
	for _, event := range invalidEvents {
		_, err := buildPayload(context.Background(), "order_paid", event)
		var validationErr *ValidationError
		if !errors.As(err, &validationErr) {
			t.Fatalf("buildPayload() error = %T %v, want *ValidationError", err, err)
		}
	}
	if got := roundTripper.Calls(); got != 0 {
		t.Errorf("RoundTripper calls = %d, want 0", got)
	}
}

type closingBody struct {
	io.Reader
	closed bool
}

func (body *closingBody) Close() error {
	body.closed = true
	return nil
}

func TestClientOperationsMapToExpectedPayload(t *testing.T) {
	customer := Event{Email: "ada@example.test"}
	order := Order{OrderID: "ord-1", Amount: 125.75, Currency: "IDR"}
	subscription := Subscription{SubscriptionID: "sub-1", PlanID: "pro"}
	tests := []struct {
		name    string
		invoke  func(*Client) (*Acknowledgement, error)
		wantKey string
	}{
		{"user registration", func(c *Client) (*Acknowledgement, error) { return c.UserRegistration(context.Background(), customer) }, "user_registration"},
		{"user login", func(c *Client) (*Acknowledgement, error) { return c.UserLogin(context.Background(), customer) }, "user_login"},
		{"form submitted", func(c *Client) (*Acknowledgement, error) { return c.FormSubmitted(context.Background(), customer) }, "form_submitted"},
		{"order created", func(c *Client) (*Acknowledgement, error) {
			return c.Orders.Created(context.Background(), order, customer)
		}, "order_created"},
		{"order paid", func(c *Client) (*Acknowledgement, error) { return c.Orders.Paid(context.Background(), order, customer) }, "order_paid"},
		{"order canceled", func(c *Client) (*Acknowledgement, error) {
			return c.Orders.Canceled(context.Background(), order, customer)
		}, "order_canceled"},
		{"order refunded", func(c *Client) (*Acknowledgement, error) {
			refund := order
			refund.RefundID = "rf-1"
			return c.Orders.Refunded(context.Background(), refund, customer)
		}, "order_refunded"},
		{"subscription started", func(c *Client) (*Acknowledgement, error) {
			return c.Subscriptions.Started(context.Background(), subscription, customer)
		}, "subscription_started"},
		{"subscription changed", func(c *Client) (*Acknowledgement, error) {
			return c.Subscriptions.Changed(context.Background(), subscription, customer)
		}, "subscription_changed"},
		{"subscription canceled", func(c *Client) (*Acknowledgement, error) {
			return c.Subscriptions.Canceled(context.Background(), subscription, customer)
		}, "subscription_canceled"},
		{"custom event", func(c *Client) (*Acknowledgement, error) {
			return c.CustomEvent(context.Background(), "trial_requested", customer)
		}, "trial_requested"},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			roundTripper := roundTripperFunc(func(request *http.Request) (*http.Response, error) {
				var payload map[string]any
				if err := json.NewDecoder(request.Body).Decode(&payload); err != nil {
					t.Fatalf("decode request payload: %v", err)
				}
				if payload["event_key"] != tt.wantKey {
					t.Errorf("event_key = %v, want %q", payload["event_key"], tt.wantKey)
				}
				for _, removed := range []string{"event_id", "is_common"} {
					if _, sent := payload[removed]; sent {
						t.Errorf("payload sends %s, which v2 does not accept from clients", removed)
					}
				}
				return &http.Response{StatusCode: http.StatusAccepted, Body: io.NopCloser(strings.NewReader(canonicalSuccess)), Header: make(http.Header), Request: request}, nil
			})
			if _, err := tt.invoke(newScriptedClient(t, roundTripper)); err != nil {
				t.Errorf("operation error = %v", err)
			}
		})
	}
}

func TestClientRequestConstructionAndResponseClose(t *testing.T) {
	var body *closingBody
	roundTripper := roundTripperFunc(func(request *http.Request) (*http.Response, error) {
		if request.Method != http.MethodPost || request.URL.String() != "https://ingest.example.test/api/v2/events/ingest" {
			t.Errorf("request = %s %s, want POST fixed ingest endpoint", request.Method, request.URL)
		}
		if got := request.Header.Get("Authorization"); got != "Bearer access-token" {
			t.Errorf("Authorization = %q, want bearer token", got)
		}
		if got := request.Header.Get("Content-Type"); got != "application/json" {
			t.Errorf("Content-Type = %q, want application/json", got)
		}
		if got, want := request.Header.Get("User-Agent"), "cekat-event-sdk-go/"+Version+" "; !strings.HasPrefix(got, want) {
			t.Errorf("User-Agent = %q, want prefix %q", got, want)
		}
		if deadline, ok := request.Context().Deadline(); !ok || time.Until(deadline) > 3*time.Second || time.Until(deadline) < 2*time.Second {
			t.Errorf("attempt deadline = %v (present %t), want approximately 3 seconds", deadline, ok)
		}
		body = &closingBody{Reader: strings.NewReader(canonicalSuccess)}
		return &http.Response{StatusCode: http.StatusOK, Body: body, Header: make(http.Header), Request: request}, nil
	})
	client := newScriptedClient(t, roundTripper)
	ack, err := client.Orders.Paid(context.Background(), Order{OrderID: "ord-1", Amount: 125.75, Currency: "IDR"}, Event{Email: "ada@example.test"})
	if err != nil || ack == nil {
		t.Fatalf("OrderPaid() = %#v, %v", ack, err)
	}
	if !body.closed {
		t.Error("response body was not closed")
	}
}

func TestClientDoesNotFollowRedirects(t *testing.T) {
	for _, status := range []int{http.StatusFound, http.StatusTemporaryRedirect, http.StatusPermanentRedirect} {
		t.Run(http.StatusText(status), func(t *testing.T) {
			initialRequests := 0
			redirectTargetRequests := 0
			server := httptest.NewServer(http.HandlerFunc(func(writer http.ResponseWriter, request *http.Request) {
				switch request.URL.Path {
				case ingestPath:
					initialRequests++
					if request.Method != http.MethodPost {
						t.Errorf("initial request method = %s, want POST", request.Method)
					}
					http.Redirect(writer, request, "/redirect-target", status)
				case "/redirect-target":
					redirectTargetRequests++
					writer.WriteHeader(http.StatusOK)
				default:
					t.Errorf("request path = %q, want %q", request.URL.Path, ingestPath)
					writer.WriteHeader(http.StatusNotFound)
				}
			}))
			defer server.Close()

			checkRedirectCalls := 0
			injected := &http.Client{CheckRedirect: func(*http.Request, []*http.Request) error {
				checkRedirectCalls++
				return nil
			}}
			client, err := New("access-token", WithBaseURL(server.URL), WithHTTPClient(injected), WithRetryCount(8))
			if err != nil {
				t.Fatalf("New() error = %v", err)
			}
			client.config.sleep = func(context.Context, time.Duration) error {
				t.Fatal("sleep called after redirect response")
				return nil
			}

			_, err = client.Orders.Paid(context.Background(), Order{OrderID: "ord-1", Amount: 125.75, Currency: "IDR"}, Event{Email: "ada@example.test"})
			var apiErr *APIError
			if !errors.As(err, &apiErr) || apiErr.StatusCode != status || apiErr.Attempts != 1 {
				t.Errorf("OrderPaid() error = %#v, want known-outcome *APIError for status %d on attempt 1", err, status)
			}
			if initialRequests != 1 || redirectTargetRequests != 0 {
				t.Errorf("requests initial=%d target=%d, want initial=1 target=0", initialRequests, redirectTargetRequests)
			}
			if checkRedirectCalls != 0 {
				t.Errorf("injected CheckRedirect calls = %d, want 0", checkRedirectCalls)
			}
		})
	}
}

func TestTimeoutUsesEarlierInjectedClientDeadlineWithoutMutation(t *testing.T) {
	injected := &http.Client{Timeout: 20 * time.Millisecond, Transport: roundTripperFunc(func(request *http.Request) (*http.Response, error) {
		<-request.Context().Done()
		return nil, request.Context().Err()
	})}
	client, err := New("access-token", WithBaseURL("https://ingest.example.test"), WithHTTPClient(injected), WithRetryCount(0))
	if err != nil {
		t.Fatalf("New() error = %v", err)
	}
	started := time.Now()
	_, err = client.Orders.Paid(context.Background(), Order{OrderID: "ord-1", Amount: 125.75, Currency: "IDR"}, Event{Email: "ada@example.test"})
	var transportErr *TransportError
	if !errors.As(err, &transportErr) || !transportErr.DeliveryOutcomeUnknown {
		t.Errorf("OrderPaid() error = %T %v, want unknown *TransportError", err, err)
	}
	if elapsed := time.Since(started); elapsed > time.Second {
		t.Errorf("injected client timeout did not apply promptly: %v", elapsed)
	}
	if injected.Timeout != 20*time.Millisecond {
		t.Errorf("injected client timeout = %v, want unchanged 20ms", injected.Timeout)
	}
}

func TestClientConcurrent(t *testing.T) {
	client := newScriptedClient(t, roundTripperFunc(func(request *http.Request) (*http.Response, error) {
		return &http.Response{StatusCode: http.StatusOK, Body: io.NopCloser(strings.NewReader(canonicalSuccess)), Header: make(http.Header), Request: request}, nil
	}))
	const workers = 32
	errors := make(chan error, workers)
	var waitGroup sync.WaitGroup
	for index := 0; index < workers; index++ {
		waitGroup.Add(1)
		go func() {
			defer waitGroup.Done()
			_, err := client.Orders.Paid(context.Background(), Order{OrderID: "ord-1", Amount: 125.75, Currency: "IDR"}, Event{Email: "ada@example.test", Properties: map[string]any{"nested": []any{"value"}}})
			errors <- err
		}()
	}
	waitGroup.Wait()
	close(errors)
	for err := range errors {
		if err != nil {
			t.Errorf("concurrent OrderPaid() error = %v", err)
		}
	}
}

func TestOrderPaidSendsTypedFieldsWithExtraProperties(t *testing.T) {
	var bodies []map[string]any
	roundTripper := roundTripperFunc(func(request *http.Request) (*http.Response, error) {
		var payload map[string]any
		if err := json.NewDecoder(request.Body).Decode(&payload); err != nil {
			t.Fatalf("decode request payload: %v", err)
		}
		bodies = append(bodies, payload)
		return &http.Response{StatusCode: http.StatusAccepted, Body: io.NopCloser(strings.NewReader(canonicalSuccess)), Header: make(http.Header), Request: request}, nil
	})
	client := newScriptedClient(t, roundTripper)
	properties := map[string]any{"outlet": "Jakarta"}
	order := Order{
		OrderID: "ord-1", Amount: 125000, Currency: " IDR ", PurchaseType: PurchaseOneTime,
		Items:        []Item{{ProductID: "SKU-1", Name: "Kelas", Quantity: 2, Price: 62500, Variant: "Pro"}},
		PaymentDueAt: time.Date(2026, 12, 20, 10, 0, 0, 0, time.FixedZone("WIB", 7*3600)),
	}
	if _, err := client.Orders.Paid(context.Background(), order, Event{Email: "ada@example.test", Properties: properties}); err != nil {
		t.Fatalf("Orders.Paid() error = %v", err)
	}
	if _, err := client.Orders.Paid(context.Background(), Order{OrderID: "free-1", Amount: 0, Currency: "USD"}, Event{Email: "ada@example.test"}); err != nil {
		t.Fatalf("free order error = %v", err)
	}
	want := []map[string]any{
		{"order_id": "ord-1", "amount": float64(125000), "currency": " IDR ", "purchase_type": "one_time", "outlet": "Jakarta",
			"payment_due_at": "2026-12-20T03:00:00.000Z",
			"items":          []any{map[string]any{"product_id": "SKU-1", "name": "Kelas", "quantity": float64(2), "price": float64(62500), "variant": "Pro"}}},
		{"order_id": "free-1", "amount": float64(0), "currency": "USD"},
	}
	for index, body := range bodies {
		if got := body["properties"]; !jsonValuesEqual(got, want[index]) {
			t.Errorf("request %d properties = %#v, want %#v", index, got, want[index])
		}
	}
	if len(properties) != 1 {
		t.Errorf("caller properties were mutated: %#v", properties)
	}
}

func TestTypedEventsRequireTheirKeys(t *testing.T) {
	roundTripper := &countingRoundTripper{}
	client, err := New("access-token", WithHTTPClient(&http.Client{Transport: roundTripper}))
	if err != nil {
		t.Fatal(err)
	}
	customer := Event{Email: "ada@example.test"}
	for name, call := range map[string]func() (*Acknowledgement, error){
		"order_id": func() (*Acknowledgement, error) {
			return client.Orders.Paid(context.Background(), Order{Currency: "IDR"}, customer)
		},
		"refund_id": func() (*Acknowledgement, error) {
			return client.Orders.Refunded(context.Background(), Order{OrderID: "o", Currency: "IDR"}, customer)
		},
		"subscription_id": func() (*Acknowledgement, error) {
			return client.Subscriptions.Canceled(context.Background(), Subscription{}, customer)
		},
		"plan or plan_id": func() (*Acknowledgement, error) {
			return client.Subscriptions.Started(context.Background(), Subscription{SubscriptionID: "s"}, customer)
		},
	} {
		if _, err := call(); err == nil || !strings.Contains(err.Error(), name) {
			t.Errorf("missing %s: error = %v", name, err)
		}
	}
	if got := roundTripper.Calls(); got != 0 {
		t.Errorf("RoundTripper calls = %d, want 0", got)
	}
}

func TestContractErrorCarriesIssues(t *testing.T) {
	body := `{"success":false,"error":"order_paid violates its contract: 1 invalid property","code":"contract_violation","errors":[{"code":"invalid_type","property":"items[0].price","expected":"number","received":"string","message":"items[0].price must be a number"}]}`
	calls := 0
	client := newScriptedClient(t, roundTripperFunc(func(request *http.Request) (*http.Response, error) {
		calls++
		return &http.Response{StatusCode: http.StatusUnprocessableEntity, Body: io.NopCloser(strings.NewReader(body)), Header: make(http.Header), Request: request}, nil
	}))
	_, err := client.Orders.Paid(context.Background(), Order{OrderID: "o", Currency: "IDR"}, Event{Email: "ada@example.test"})
	var contractErr *ContractError
	if !errors.As(err, &contractErr) || calls != 1 {
		t.Fatalf("error = %T %v after %d calls, want one *ContractError", err, err, calls)
	}
	if contractErr.Code != "contract_violation" || len(contractErr.Errors) != 1 || contractErr.Errors[0].Property != "items[0].price" || contractErr.Error() != "order_paid violates its contract: 1 invalid property" {
		t.Fatalf("contract error = %+v", contractErr)
	}
}

func TestAcknowledgementCarriesV2Fields(t *testing.T) {
	body := `{"success":true,"data":{"success":true,"message":"Event 'order_paid' was already accepted","event_key":"order_paid","validated_properties":["order_id"],"event_id":"5b0f6c2e-8d0e-5a54-9a3c-6f1d2a7e4b11","duplicate":true,"contract_version":1,"warnings":[{"code":"missing_recommended","property":"items","message":"items is recommended"}]}}`
	client := newScriptedClient(t, roundTripperFunc(func(request *http.Request) (*http.Response, error) {
		return &http.Response{StatusCode: http.StatusAccepted, Body: io.NopCloser(strings.NewReader(body)), Header: make(http.Header), Request: request}, nil
	}))
	ack, err := client.Orders.Paid(context.Background(), Order{OrderID: "o", Currency: "IDR"}, Event{Email: "ada@example.test"})
	if err != nil {
		t.Fatal(err)
	}
	if ack.EventID != "5b0f6c2e-8d0e-5a54-9a3c-6f1d2a7e4b11" || !ack.Duplicate || ack.ContractVersion == nil || *ack.ContractVersion != 1 || len(ack.Warnings) != 1 || ack.Warnings[0].Property != "items" {
		t.Fatalf("ack = %+v", ack)
	}
}

func TestOrderPaidValidatesAmountAndCurrency(t *testing.T) {
	roundTripper := &countingRoundTripper{}
	client, err := New("access-token", WithHTTPClient(&http.Client{Transport: roundTripper}))
	if err != nil {
		t.Fatalf("New() error = %v", err)
	}
	for _, test := range []struct {
		name     string
		amount   float64
		currency string
		event    Event
		wantText string
	}{
		{name: "NaN amount", amount: math.NaN(), currency: "IDR", event: Event{Email: "ada@example.test"}, wantText: "amount"},
		{name: "infinite amount", amount: math.Inf(1), currency: "IDR", event: Event{Email: "ada@example.test"}, wantText: "amount"},
		{name: "unsafe integral amount", amount: 1e16, currency: "IDR", event: Event{Email: "ada@example.test"}, wantText: "properties.amount"},
		{name: "blank currency", amount: 1, currency: " \t", event: Event{Email: "ada@example.test"}, wantText: "currency"},
		{name: "amount property conflict", amount: 1, currency: "IDR", event: Event{Email: "ada@example.test", Properties: map[string]any{"amount": 2}}, wantText: `"amount"`},
		{name: "currency property conflict", amount: 1, currency: "IDR", event: Event{Email: "ada@example.test", Properties: map[string]any{"currency": "USD"}}, wantText: `"currency"`},
	} {
		t.Run(test.name, func(t *testing.T) {
			_, err := client.Orders.Paid(context.Background(), Order{OrderID: "ord-1", Amount: test.amount, Currency: test.currency}, test.event)
			var validationErr *ValidationError
			if !errors.As(err, &validationErr) || !strings.Contains(err.Error(), test.wantText) {
				t.Errorf("OrderPaid() error = %v, want *ValidationError mentioning %q", err, test.wantText)
			}
		})
	}
	if got := roundTripper.Calls(); got != 0 {
		t.Errorf("RoundTripper calls = %d, want 0", got)
	}
}
