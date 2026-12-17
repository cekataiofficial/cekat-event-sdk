import { deliver, type DeliveryConfig, type DeliveryDependencies } from './delivery.js';
import { ValidationError } from './errors.js';
import type { Acknowledgement, CallOptions, ClientOptions, EventInput, FetchLike } from './types.js';
import { Orders, Subscriptions, withTypedFields } from './orders.js';
import { buildPayload, validateAccessToken } from './validation.js';
import { currentVisitorId } from './visitor-context.js';

const DEFAULT_ORIGIN = 'https://t.cekat.ai';
const INGEST_PATH = '/api/v2/events/ingest';
const DEFAULT_TIMEOUT_MS = 3_000;
const DEFAULT_RETRY_COUNT = 2;

interface NormalizedOptions {
  readonly delivery: DeliveryConfig;
  readonly dependencies: DeliveryDependencies;
}

/** Test-only delivery controls; this is intentionally not re-exported by the package barrel. */
export interface ClientTestDeliveryDependencies {
  sleep?: DeliveryDependencies['sleep'];
  random?: DeliveryDependencies['random'];
  observeBody?: DeliveryDependencies['observeBody'];
}

const clientOptions = new WeakMap<Client, NormalizedOptions>();

/** Sends Cekat events to the configured ingest origin. */
export class Client {
  readonly #accessToken: string;

  constructor(accessToken: string, options: ClientOptions = {}) {
    validateAccessToken(accessToken);
    this.#accessToken = accessToken;
    clientOptions.set(this, normalizeOptions(this.#accessToken, options));
  }

  /** Order events: created, paid, canceled and refunded, with a typed contract Cekat checks. */
  readonly orders: Orders = new Orders((eventKey, fields, event, options) => this.track(eventKey, withTypedFields(fields, event), options));

  /** Subscription events: started, changed and canceled, with a typed contract Cekat checks. */
  readonly subscriptions: Subscriptions = new Subscriptions((eventKey, fields, event, options) => this.track(eventKey, withTypedFields(fields, event), options));

  userRegistration(event: EventInput, options?: CallOptions): Promise<Acknowledgement> {
    return this.track('user_registration', event, options);
  }

  userLogin(event: EventInput, options?: CallOptions): Promise<Acknowledgement> {
    return this.track('user_login', event, options);
  }

  formSubmitted(event: EventInput, options?: CallOptions): Promise<Acknowledgement> {
    return this.track('form_submitted', event, options);
  }

  /** Submits an event of a definition created in Cekat. For orders use `orders` and `subscriptions`. */
  customEvent(eventKey: string, event: EventInput, options?: CallOptions): Promise<Acknowledgement> {
    return this.track(eventKey, event, options);
  }

  // Async so validation failures reject the returned promise instead of throwing
  // synchronously; the visitor scope is still read before the first await.
  private async track(eventKey: string, event: EventInput, options: CallOptions | undefined): Promise<Acknowledgement> {
    const payload = buildPayload(eventKey, event, currentVisitorId());
    const configured = clientOptions.get(this);
    if (configured === undefined) throw new Error('client delivery configuration is unavailable');
    return deliver(configured.delivery, payload, options ?? {}, configured.dependencies);
  }
}

/**
 * Creates a client with deterministic delivery controls for source-level tests.
 * This helper is deliberately absent from the public node barrel and package exports.
 */
export function createClientForTesting(
  accessToken: string,
  options: ClientOptions,
  dependencies: ClientTestDeliveryDependencies,
): Client {
  const client = new Client(accessToken, options);
  const configured = clientOptions.get(client);
  if (configured === undefined) throw new Error('client delivery configuration is unavailable');
  clientOptions.set(client, {
    delivery: configured.delivery,
    dependencies: {
      ...configured.dependencies,
      ...(dependencies.sleep === undefined ? {} : { sleep: dependencies.sleep }),
      ...(dependencies.random === undefined ? {} : { random: dependencies.random }),
      ...(dependencies.observeBody === undefined ? {} : { observeBody: dependencies.observeBody }),
    },
  });
  return client;
}

function normalizeOptions(accessToken: string, options: ClientOptions): NormalizedOptions {
  const origin = normalizeOrigin(options.baseURL);
  const timeoutMs = options.timeoutMs ?? DEFAULT_TIMEOUT_MS;
  const retryCount = options.retryCount ?? DEFAULT_RETRY_COUNT;
  const fetch = options.fetch ?? globalThis.fetch;

  if (typeof timeoutMs !== 'number' || !Number.isFinite(timeoutMs) || timeoutMs <= 0) {
    throw new ValidationError('timeoutMs must be a finite number greater than 0');
  }
  if (!Number.isInteger(retryCount) || retryCount < 0) {
    throw new ValidationError('retryCount must be a nonnegative integer');
  }
  if (typeof fetch !== 'function') {
    throw new ValidationError('fetch must be callable');
  }

  return {
    delivery: {
      url: `${origin}${INGEST_PATH}`,
      accessToken,
      timeoutMs,
      retryCount,
    },
    dependencies: {
      fetch,
      sleep: (milliseconds, signal) => sleep(milliseconds, signal),
      random: Math.random,
    },
  };
}

function normalizeOrigin(baseURL: string | undefined): string {
  const candidate = baseURL ?? DEFAULT_ORIGIN;
  if (typeof candidate !== 'string') {
    throw new ValidationError('baseURL must be an absolute HTTP(S) origin');
  }
  let parsed: URL;
  try {
    parsed = new URL(candidate);
  } catch {
    throw new ValidationError('baseURL must be an absolute HTTP(S) origin');
  }

  if (
    (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') ||
    parsed.username !== '' ||
    parsed.password !== '' ||
    parsed.pathname !== '/' ||
    parsed.search !== '' ||
    parsed.hash !== ''
  ) {
    throw new ValidationError('baseURL must be an absolute HTTP(S) origin');
  }
  return parsed.origin;
}

function sleep(milliseconds: number, signal?: AbortSignal): Promise<void> {
  return new Promise((resolve, reject) => {
    const finish = () => {
      signal?.removeEventListener('abort', abort);
      resolve();
    };
    const timer = setTimeout(finish, milliseconds);
    const abort = () => {
      clearTimeout(timer);
      signal?.removeEventListener('abort', abort);
      reject(signal?.reason ?? new DOMException('The operation was aborted', 'AbortError'));
    };
    if (signal?.aborted) abort();
    else signal?.addEventListener('abort', abort, { once: true });
  });
}
