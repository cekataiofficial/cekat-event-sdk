import { ValidationError } from './errors.js';
import type { Acknowledgement, CallOptions, EventInput, JsonValue } from './types.js';

/** Purchase types Cekat reports on. Any other string is accepted and grouped as other. */
export const PurchaseType = {
  oneTime: 'one_time',
  subscriptionNew: 'subscription_new',
  subscriptionRenewal: 'subscription_renewal',
  subscriptionChange: 'subscription_change',
  topUp: 'top_up',
} as const;

/** Sales channels Cekat reports on. Any other string is accepted. */
export const SalesChannel = {
  whatsapp: 'whatsapp',
  website: 'website',
  app: 'app',
  marketplace: 'marketplace',
  offline: 'offline',
  other: 'other',
} as const;

/** Payment methods Cekat reports on. Any other string is accepted. */
export const PaymentMethod = {
  qris: 'qris',
  bankTransfer: 'bank_transfer',
  ewallet: 'ewallet',
  card: 'card',
  va: 'va',
  cod: 'cod',
  paylater: 'paylater',
  other: 'other',
} as const;

/** Billing intervals of a subscription. */
export const BillingInterval = {
  day: 'day',
  week: 'week',
  month: 'month',
  year: 'year',
} as const;

/** One product line of an order. Credits of a top-up are `quantity`. */
export interface Item {
  productId: string;
  name: string;
  quantity: number;
  /** Unit price in major units. */
  price: number;
  sku?: string;
  variant?: string;
  category?: string;
  discountAmount?: number;
}

/**
 * The typed input of an order event. Amounts are numbers in major units (`150000` for
 * Rp150.000, `12.5` for $12.50). Unset, blank and zero optional fields are left out.
 */
export interface Order {
  orderId: string;
  orderNumber?: string;
  /** Required on created, paid and refunded; `0` records a free order. */
  amount?: number;
  currency?: string;
  subtotal?: number;
  discountAmount?: number;
  shippingAmount?: number;
  taxAmount?: number;
  couponCode?: string;
  productName?: string;
  items?: Item[];
  purchaseType?: string;
  salesChannel?: string;
  paymentMethod?: string;
  paymentProvider?: string;
  paymentDueAt?: Date;
  /** Subscription fields, for a subscription_* purchase type. */
  subscriptionId?: string;
  planId?: string;
  plan?: string;
  billingInterval?: string;
  billingIntervalCount?: number;
  periodStart?: Date;
  periodEnd?: Date;
  /** Refund and cancellation fields. */
  refundId?: string;
  reason?: string;
  canceledBy?: string;
}

/** The typed input of a subscription event. Revenue is always an order_paid event. */
export interface Subscription {
  subscriptionId: string;
  planId?: string;
  plan?: string;
  previousPlanId?: string;
  previousPlan?: string;
  /** Sent only together with `currency`. */
  amount?: number;
  currency?: string;
  salesChannel?: string;
  billingInterval?: string;
  billingIntervalCount?: number;
  isTrial?: boolean;
  trialEndsAt?: Date;
  endsAt?: Date;
  changeType?: string;
  reason?: string;
  canceledBy?: string;
}

type Kind = 'string' | 'number' | 'integer' | 'date';
type Field<T> = readonly [keyof T & string, string, Kind];
type Send = (eventKey: string, fields: Record<string, JsonValue>, event: EventInput, options: CallOptions | undefined) => Promise<Acknowledgement>;

const ORDER_FIELDS: readonly Field<Order>[] = [
  ['orderId', 'order_id', 'string'], ['orderNumber', 'order_number', 'string'], ['currency', 'currency', 'string'],
  ['subtotal', 'subtotal', 'number'], ['discountAmount', 'discount_amount', 'number'], ['shippingAmount', 'shipping_amount', 'number'],
  ['taxAmount', 'tax_amount', 'number'], ['couponCode', 'coupon_code', 'string'], ['productName', 'product_name', 'string'],
  ['purchaseType', 'purchase_type', 'string'], ['salesChannel', 'sales_channel', 'string'], ['paymentMethod', 'payment_method', 'string'],
  ['paymentProvider', 'payment_provider', 'string'], ['paymentDueAt', 'payment_due_at', 'date'], ['subscriptionId', 'subscription_id', 'string'],
  ['planId', 'plan_id', 'string'], ['plan', 'plan', 'string'], ['billingInterval', 'billing_interval', 'string'],
  ['billingIntervalCount', 'billing_interval_count', 'integer'], ['periodStart', 'period_start', 'date'], ['periodEnd', 'period_end', 'date'],
  ['refundId', 'refund_id', 'string'], ['reason', 'reason', 'string'], ['canceledBy', 'canceled_by', 'string'],
];

const SUBSCRIPTION_FIELDS: readonly Field<Subscription>[] = [
  ['subscriptionId', 'subscription_id', 'string'], ['planId', 'plan_id', 'string'], ['plan', 'plan', 'string'],
  ['previousPlanId', 'previous_plan_id', 'string'], ['previousPlan', 'previous_plan', 'string'], ['currency', 'currency', 'string'],
  ['salesChannel', 'sales_channel', 'string'], ['billingInterval', 'billing_interval', 'string'],
  ['billingIntervalCount', 'billing_interval_count', 'integer'], ['trialEndsAt', 'trial_ends_at', 'date'], ['endsAt', 'ends_at', 'date'],
  ['changeType', 'change_type', 'string'], ['reason', 'reason', 'string'], ['canceledBy', 'canceled_by', 'string'],
];

const ITEM_FIELDS: readonly Field<Item>[] = [
  ['sku', 'sku', 'string'], ['variant', 'variant', 'string'], ['category', 'category', 'string'], ['discountAmount', 'discount_amount', 'number'],
];

/** Order events: created, paid, canceled and refunded. */
export class Orders {
  readonly #send: Send;

  constructor(send: Send) {
    this.#send = send;
  }

  /** An order was placed and is waiting for payment. */
  async created(order: Order, event: EventInput, options?: CallOptions): Promise<Acknowledgement> {
    return this.#send('order_created', checked('order_created', orderFields(order, 'always'), ['order_id', 'amount', 'currency']), event, options);
  }

  /** An order was paid. This is the revenue event. */
  async paid(order: Order, event: EventInput, options?: CallOptions): Promise<Acknowledgement> {
    return this.#send('order_paid', checked('order_paid', orderFields(order, 'always'), ['order_id', 'amount', 'currency']), event, options);
  }

  /** An unpaid order expired or was cancelled. */
  async canceled(order: Order, event: EventInput, options?: CallOptions): Promise<Acknowledgement> {
    return this.#send('order_canceled', checked('order_canceled', orderFields(order, 'withCurrency'), ['order_id']), event, options);
  }

  /** All or part of a paid order was refunded. Send one event per refund. */
  async refunded(order: Order, event: EventInput, options?: CallOptions): Promise<Acknowledgement> {
    return this.#send('order_refunded', checked('order_refunded', orderFields(order, 'always'), ['order_id', 'refund_id', 'amount', 'currency']), event, options);
  }
}

/** Subscription lifecycle events: started, changed and canceled. */
export class Subscriptions {
  readonly #send: Send;

  constructor(send: Send) {
    this.#send = send;
  }

  /** A subscription started, including a free trial (`isTrial: true`). */
  async started(subscription: Subscription, event: EventInput, options?: CallOptions): Promise<Acknowledgement> {
    const fields = subscriptionFields(subscription);
    const isTrial = (subscription as Partial<Subscription>).isTrial ?? false;
    if (typeof isTrial !== 'boolean') throw new ValidationError('subscription.isTrial must be a boolean');
    fields.is_trial = isTrial;
    return this.#send('subscription_started', checked('subscription_started', fields, ['subscription_id', 'plan|plan_id']), event, options);
  }

  /** A subscription changed plan (upgrade, downgrade, interval change). */
  async changed(subscription: Subscription, event: EventInput, options?: CallOptions): Promise<Acknowledgement> {
    return this.#send('subscription_changed', checked('subscription_changed', subscriptionFields(subscription), ['subscription_id', 'plan|plan_id']), event, options);
  }

  /** A subscription was cancelled; set `endsAt` for a cancellation at period end. */
  async canceled(subscription: Subscription, event: EventInput, options?: CallOptions): Promise<Acknowledgement> {
    return this.#send('subscription_canceled', checked('subscription_canceled', subscriptionFields(subscription), ['subscription_id']), event, options);
  }
}

/**
 * Merges typed fields into the event's properties. A caller property that repeats a typed
 * field is rejected rather than silently overwritten.
 */
export function withTypedFields(fields: Record<string, JsonValue>, event: EventInput): EventInput {
  if (typeof event !== 'object' || event === null) return event;
  const properties = event.properties;
  if (properties !== undefined && properties !== null && typeof properties === 'object') {
    for (const key of Object.keys(fields)) {
      if (Object.hasOwn(properties, key)) {
        throw new ValidationError(`properties must not contain "${key}"; set it on the typed input`);
      }
    }
  }
  return { ...event, properties: { ...properties, ...fields } };
}

function orderFields(order: Order, amount: 'always' | 'withCurrency'): Record<string, JsonValue> {
  const input = record(order, 'order');
  const fields = collect(input, ORDER_FIELDS, 'order');
  if (input.amount !== undefined && (amount === 'always' || fields.currency !== undefined)) {
    fields.amount = finite(input.amount, 'order.amount');
  }
  if (input.items !== undefined) {
    if (!Array.isArray(input.items)) throw new ValidationError('order.items must be an array');
    if (input.items.length > 0) fields.items = input.items.map((item, index) => itemFields(item, index));
  }
  return fields;
}

function subscriptionFields(subscription: Subscription): Record<string, JsonValue> {
  const input = record(subscription, 'subscription');
  const fields = collect(input, SUBSCRIPTION_FIELDS, 'subscription');
  if (input.amount !== undefined && fields.currency !== undefined) {
    fields.amount = finite(input.amount, 'subscription.amount');
  }
  return fields;
}

function itemFields(item: Item, index: number): Record<string, JsonValue> {
  const path = `order.items[${index}]`;
  const input = record(item, path);
  const line: Record<string, JsonValue> = {
    product_id: typeof input.productId === 'string' ? input.productId : invalid(`${path}.productId`, 'a string'),
    name: typeof input.name === 'string' ? input.name : invalid(`${path}.name`, 'a string'),
    quantity: finite(input.quantity, `${path}.quantity`),
    price: finite(input.price, `${path}.price`),
  };
  return { ...line, ...collect(input, ITEM_FIELDS, path) };
}

function collect<T extends object>(input: T, table: readonly Field<T>[], path: string): Record<string, JsonValue> {
  const fields: Record<string, JsonValue> = {};
  for (const [name, wire, kind] of table) {
    const value: unknown = input[name as keyof T];
    if (value === undefined || value === null) continue;
    const at = `${path}.${name}`;
    switch (kind) {
      case 'string':
        if (typeof value !== 'string') invalid(at, 'a string');
        if (value.trim() !== '') fields[wire] = value;
        break;
      case 'number':
        if (finite(value, at) !== 0) fields[wire] = value as number;
        break;
      case 'integer':
        if (!Number.isSafeInteger(value)) invalid(at, 'an integer');
        if (value !== 0) fields[wire] = value as number;
        break;
      case 'date':
        if (!(value instanceof Date) || Number.isNaN(value.getTime())) invalid(at, 'a valid Date');
        fields[wire] = value.toISOString();
        break;
    }
  }
  return fields;
}

function checked(eventKey: string, fields: Record<string, JsonValue>, required: readonly string[]): Record<string, JsonValue> {
  for (const name of required) {
    if (!name.split('|').some((alternative) => fields[alternative] !== undefined)) {
      throw new ValidationError(`${eventKey} requires ${name.replace('|', ' or ')}`);
    }
  }
  return fields;
}

function record<T>(value: T, path: string): T {
  if (typeof value !== 'object' || value === null || Array.isArray(value)) throw new ValidationError(`${path} must be an object`);
  return value;
}

function finite(value: unknown, path: string): number {
  if (typeof value !== 'number' || !Number.isFinite(value) || (Number.isInteger(value) && !Number.isSafeInteger(value))) {
    invalid(path, 'a finite number');
  }
  return value;
}

function invalid(path: string, expected: string): never {
  throw new ValidationError(`${path} must be ${expected}`);
}
