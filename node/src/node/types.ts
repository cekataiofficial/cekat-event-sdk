/** A value that can be represented in a JSON event property. */
export type JsonValue = null | boolean | string | number | JsonValue[] | { [key: string]: JsonValue };

export interface EventInput {
  email?: string;
  phoneNumber?: string;
  contactName?: string;
  visitorId?: string;
  /** When the event happened. Defaults to the time of the call; sent as UTC milliseconds. */
  occurredAt?: Date;
  properties?: Record<string, JsonValue>;
}

/** A remark about one property: a contract violation (in a ContractError) or a warning. */
export interface Issue {
  code: string;
  property?: string;
  expected?: string;
  received?: string;
  hint?: string;
  message: string;
}

export interface Acknowledgement {
  success: true;
  message: string;
  eventKey: string;
  validatedProperties: string[];
  /** The event ID Cekat assigned; derived from the order, refund or subscription ID for typed events. */
  eventId?: string;
  /** True when Cekat already had this event and did not store it again. Still a success. */
  duplicate: boolean;
  /** The contract version the event was checked against, for order and subscription events. */
  contractVersion?: number;
  /** Remarks that did not reject the event, such as a missing recommended property. */
  warnings: Issue[];
  rawBody: string;
}

export type FetchLike = (input: string | URL | Request, init?: RequestInit) => Promise<Response>;

export interface ClientOptions {
  baseURL?: string;
  timeoutMs?: number;
  retryCount?: number;
  fetch?: FetchLike;
}

export interface CallOptions {
  signal?: AbortSignal;
}

/** Internal representation sent to the ingest endpoint. */
export interface WirePayload {
  event_key: string;
  occurred_at: string;
  email?: string;
  phone_number?: string;
  contact_name?: string;
  visitor_id?: string;
  properties?: Record<string, JsonValue>;
}
