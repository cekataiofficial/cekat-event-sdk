// Package cekat provides synchronous Cekat event submission.
//
// A successful acknowledgement means that Cekat accepted an event for asynchronous
// processing; it does not confirm durable storage, identity resolution, delivery
// completion, or analytics availability.
//
// Order and subscription events (Client.Orders, Client.Subscriptions) carry a
// typed contract that Cekat checks; a violation is a *ContractError listing
// every invalid property. Cekat derives their event ID from the natural key,
// so a retry or resend is acknowledged as a duplicate instead of stored twice.
// Other events get a new ID per call, so a retry after a lost response can
// store them twice.
package cekat
