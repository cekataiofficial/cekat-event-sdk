import type { Issue } from './types.js';

export class ValidationError extends Error {
  override readonly name = 'ValidationError';

  constructor(message: string) {
    super(message);
  }
}

interface ApiErrorOptions {
  code?: string;
  rawBody: string;
  attempts: number;
}

export class AuthenticationError extends Error {
  readonly status = 401 as const;
  declare readonly code?: string;
  readonly rawBody: string;
  readonly attempts: number;
  readonly deliveryOutcomeUnknown = false as const;

  constructor(message: string, options: ApiErrorOptions) {
    super(message);
    this.name = 'AuthenticationError';
    if (options.code !== undefined) this.code = options.code;
    this.rawBody = options.rawBody;
    this.attempts = options.attempts;
  }
}

export class EventDefinitionNotFoundError extends Error {
  readonly status = 404 as const;
  declare readonly code?: string;
  readonly rawBody: string;
  readonly attempts: number;
  readonly deliveryOutcomeUnknown = false as const;

  constructor(message: string, options: ApiErrorOptions) {
    super(message);
    this.name = 'EventDefinitionNotFoundError';
    if (options.code !== undefined) this.code = options.code;
    this.rawBody = options.rawBody;
    this.attempts = options.attempts;
  }
}

/** HTTP 422: the event breaks its contract. Nothing was stored; fix the data and send again. */
export class ContractError extends Error {
  readonly status = 422 as const;
  declare readonly code?: string;
  /** Every invalid property, in the order Cekat reported them. */
  readonly errors: Issue[];
  readonly rawBody: string;
  readonly attempts: number;
  readonly deliveryOutcomeUnknown = false as const;

  constructor(message: string, errors: Issue[], options: ApiErrorOptions) {
    super(message);
    this.name = 'ContractError';
    if (options.code !== undefined) this.code = options.code;
    this.errors = errors;
    this.rawBody = options.rawBody;
    this.attempts = options.attempts;
  }
}

export class ApiError extends Error {
  readonly status: number;
  declare readonly code?: string;
  readonly rawBody: string;
  readonly attempts: number;
  readonly deliveryOutcomeUnknown = false as const;

  constructor(message: string, status: number, options: ApiErrorOptions) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    if (options.code !== undefined) this.code = options.code;
    this.rawBody = options.rawBody;
    this.attempts = options.attempts;
  }
}

export class TransportError extends Error {
  readonly attempts: number;
  readonly deliveryOutcomeUnknown = true as const;
  override readonly cause: unknown;

  constructor(message: string, attempts: number, cause: unknown) {
    super(message, { cause });
    this.name = 'TransportError';
    this.attempts = attempts;
    this.cause = cause;
  }
}

export class ResponseDecodeError extends Error {
  /** The 2xx status of the response that could not be decoded. */
  readonly status: number;
  readonly rawBody: string;
  readonly attempts: number;
  readonly deliveryOutcomeUnknown = false as const;
  declare readonly cause?: unknown;

  constructor(message: string, rawBody: string, attempts: number, cause?: unknown, status = 200) {
    super(message, cause === undefined ? undefined : { cause });
    this.status = status;
    this.name = 'ResponseDecodeError';
    this.rawBody = rawBody;
    this.attempts = attempts;
  }
}
