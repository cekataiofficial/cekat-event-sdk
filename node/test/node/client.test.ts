import { describe, expect, it, vi } from 'vitest';

import { Client } from '../../src/node/client.js';
import { ValidationError } from '../../src/node/errors.js';
import { runWithVisitorId } from '../../src/node/visitor-context.js';
import type { FetchLike } from '../../src/node/types.js';

const acknowledgement = (eventKey: string) => JSON.stringify({
  success: true,
  data: {
    success: true,
    message: 'accepted',
    event_key: eventKey,
    validated_properties: ['email'],
  },
});

function successfulFetch(): FetchLike {
  return vi.fn(async (_input: string | URL | Request, init?: RequestInit) => {
    const payload = JSON.parse(init?.body as string) as { event_key: string };
    return new Response(acknowledgement(payload.event_key), { status: 200 });
  });
}

function payloads(fetch: FetchLike): Record<string, unknown>[] {
  return (fetch as ReturnType<typeof vi.fn>).mock.calls.map(([, init]) => {
    const payload = JSON.parse((init as RequestInit).body as string) as Record<string, unknown>;
    expect(payload).not.toHaveProperty('event_id');
    expect(payload).not.toHaveProperty('is_common');
    expect(payload.occurred_at).toMatch(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$/);
    delete payload.occurred_at;
    return payload;
  });
}

function validationError(callback: () => unknown): ValidationError {
  try {
    callback();
  } catch (error) {
    expect(error).toBeInstanceOf(ValidationError);
    return error as ValidationError;
  }
  throw new Error('Expected ValidationError');
}

describe('Client configuration', () => {
  it('constructs with only a nonblank token and uses the fixed default endpoint', async () => {
    const fetch = successfulFetch();
    const client = new Client('token-not-in-payload', { fetch });

    await expect(client.userLogin({ email: 'ada@example.test' })).resolves.toEqual({
      success: true,
      message: 'accepted',
      eventKey: 'user_login',
      validatedProperties: ['email'],
      duplicate: false,
      warnings: [],
      rawBody: acknowledgement('user_login'),
    });
    expect(fetch).toHaveBeenCalledWith('https://t.cekat.ai/api/v2/events/ingest', expect.objectContaining({
      headers: expect.objectContaining({ authorization: 'Bearer token-not-in-payload' }),
    }));

    expect(validationError(() => new Client(' \t '))).toHaveProperty('message', expect.not.stringContaining(' \t '));
  });

  it('accepts only absolute HTTP(S) origins and validates delivery options before use', () => {
    const fetch = successfulFetch();
    for (const baseURL of [
      't.cekat.ai',
      'ftp://t.cekat.ai',
      'https://user:password@t.cekat.ai',
      'https://t.cekat.ai/events',
      'https://t.cekat.ai/?query=value',
      'https://t.cekat.ai/#fragment',
      'https://:443',
    ]) {
      expect(validationError(() => new Client('token', { baseURL, fetch })).message).toContain('baseURL');
    }
    expect(validationError(() => new Client('token', { timeoutMs: 0, fetch })).message).toContain('timeoutMs');
    expect(validationError(() => new Client('token', { timeoutMs: Number.NaN, fetch })).message).toContain('timeoutMs');
    expect(validationError(() => new Client('token', { timeoutMs: -1, fetch })).message).toContain('timeoutMs');
    expect(validationError(() => new Client('token', { timeoutMs: Number.POSITIVE_INFINITY, fetch })).message).toContain('timeoutMs');
    expect(validationError(() => new Client('token', { retryCount: -1, fetch })).message).toContain('retryCount');
    expect(validationError(() => new Client('token', { retryCount: 1.5, fetch })).message).toContain('retryCount');
    expect(validationError(() => new Client('token', { fetch: 'not callable' as never })).message).toContain('fetch');
  });

  it('normalizes a trailing slash from a custom origin before adding the fixed endpoint', async () => {
    const fetch = successfulFetch();
    const client = new Client('token', { baseURL: 'https://ingest.example/', fetch });

    await client.orders.paid({ orderId: 'ord-1', amount: 125.75, currency: 'IDR' }, { email: 'ada@example.test' });
    expect(fetch).toHaveBeenCalledWith('https://ingest.example/api/v2/events/ingest', expect.anything());
  });

  it('uses a 3-second timeout and two retries by default', async () => {
    vi.useFakeTimers();
    const random = vi.spyOn(Math, 'random').mockReturnValue(0);
    try {
      const attemptStartedAt: number[] = [];
      const attemptAbortedAt: number[] = [];
      const fetch = vi.fn((_input: string | URL | Request, init?: RequestInit) => new Promise<Response>((_resolve, reject) => {
        attemptStartedAt.push(Date.now());
        init?.signal?.addEventListener('abort', () => {
          attemptAbortedAt.push(Date.now());
          reject(init.signal?.reason);
        }, { once: true });
      }));
      const client = new Client('token', { fetch });
      const outcome = client.userLogin({ email: 'ada@example.test' });
      const assertion = expect(outcome).rejects.toMatchObject({ name: 'TransportError', attempts: 3 });

      expect(fetch).toHaveBeenCalledOnce();
      const firstAttemptStartedAt = attemptStartedAt[0];
      expect(firstAttemptStartedAt).toBeDefined();
      if (firstAttemptStartedAt === undefined) throw new Error('Expected first attempt start time');
      await vi.advanceTimersByTimeAsync(2_999);
      expect(fetch).toHaveBeenCalledOnce();
      expect(attemptAbortedAt).toHaveLength(0);
      await vi.advanceTimersByTimeAsync(1);
      expect(attemptAbortedAt).toEqual([firstAttemptStartedAt + 3_000]);
      await vi.advanceTimersByTimeAsync(1);
      expect(fetch).toHaveBeenCalledTimes(2);
      const secondAttemptStartedAt = attemptStartedAt[1];
      expect(secondAttemptStartedAt).toBeDefined();
      if (secondAttemptStartedAt === undefined) throw new Error('Expected second attempt start time');

      await vi.advanceTimersByTimeAsync(2_999);
      expect(fetch).toHaveBeenCalledTimes(2);
      expect(attemptAbortedAt).toHaveLength(1);
      await vi.advanceTimersByTimeAsync(1);
      expect(attemptAbortedAt).toEqual([
        firstAttemptStartedAt + 3_000,
        secondAttemptStartedAt + 3_000,
      ]);
      await vi.advanceTimersByTimeAsync(1);
      expect(fetch).toHaveBeenCalledTimes(3);
      const thirdAttemptStartedAt = attemptStartedAt[2];
      expect(thirdAttemptStartedAt).toBeDefined();
      if (thirdAttemptStartedAt === undefined) throw new Error('Expected third attempt start time');

      await vi.advanceTimersByTimeAsync(3_000);
      await assertion;
      expect(attemptAbortedAt).toEqual([
        firstAttemptStartedAt + 3_000,
        secondAttemptStartedAt + 3_000,
        thirdAttemptStartedAt + 3_000,
      ]);
    } finally {
      random.mockRestore();
      vi.useRealTimers();
    }
  });
});

describe('Client event facade', () => {
  it('maps every method to its exact key, without business_id, event_id or is_common', async () => {
    const fetch = successfulFetch();
    const client = new Client('token', { fetch });
    const event = { email: 'ada@example.test', properties: { outlet: 'A-1' } };
    const order = { orderId: 'ord-1', amount: 125.75, currency: 'IDR' };
    const subscription = { subscriptionId: 'sub-1', planId: 'pro' };

    const acknowledgements = await Promise.all([
      client.userRegistration(event),
      client.userLogin(event),
      client.formSubmitted(event),
      client.orders.created(order, event),
      client.orders.paid(order, event),
      client.orders.canceled({ orderId: 'ord-1' }, event),
      client.orders.refunded({ ...order, refundId: 'rf-1' }, event),
      client.subscriptions.started(subscription, event),
      client.subscriptions.changed(subscription, event),
      client.subscriptions.canceled({ subscriptionId: 'sub-1' }, event),
      client.customEvent('webinar_joined', event),
    ]);

    expect(acknowledgements.map((acknowledgement) => acknowledgement.eventKey)).toEqual([
      'user_registration', 'user_login', 'form_submitted', 'order_created', 'order_paid', 'order_canceled', 'order_refunded',
      'subscription_started', 'subscription_changed', 'subscription_canceled', 'webinar_joined',
    ]);
    const typed = { order_id: 'ord-1', amount: 125.75, currency: 'IDR' };
    expect(payloads(fetch)).toEqual([
      { event_key: 'user_registration', email: 'ada@example.test', properties: { outlet: 'A-1' } },
      { event_key: 'user_login', email: 'ada@example.test', properties: { outlet: 'A-1' } },
      { event_key: 'form_submitted', email: 'ada@example.test', properties: { outlet: 'A-1' } },
      { event_key: 'order_created', email: 'ada@example.test', properties: { outlet: 'A-1', ...typed } },
      { event_key: 'order_paid', email: 'ada@example.test', properties: { outlet: 'A-1', ...typed } },
      { event_key: 'order_canceled', email: 'ada@example.test', properties: { outlet: 'A-1', order_id: 'ord-1' } },
      { event_key: 'order_refunded', email: 'ada@example.test', properties: { outlet: 'A-1', ...typed, refund_id: 'rf-1' } },
      { event_key: 'subscription_started', email: 'ada@example.test', properties: { outlet: 'A-1', subscription_id: 'sub-1', plan_id: 'pro', is_trial: false } },
      { event_key: 'subscription_changed', email: 'ada@example.test', properties: { outlet: 'A-1', subscription_id: 'sub-1', plan_id: 'pro' } },
      { event_key: 'subscription_canceled', email: 'ada@example.test', properties: { outlet: 'A-1', subscription_id: 'sub-1' } },
      { event_key: 'webinar_joined', email: 'ada@example.test', properties: { outlet: 'A-1' } },
    ]);
    for (const [input, init] of (fetch as ReturnType<typeof vi.fn>).mock.calls) {
      expect(input).toBe('https://t.cekat.ai/api/v2/events/ingest');
      expect(JSON.parse((init as RequestInit).body as string)).not.toHaveProperty('business_id');
    }
  });

  it('takes one payload snapshot at delivery time with explicit visitor precedence over ALS', async () => {
    const fetch = successfulFetch();
    const client = new Client('token', { fetch });
    const event = { email: 'ada@example.test', visitorId: ' explicit-visitor ', properties: { state: 'before' } };

    await runWithVisitorId('ambient-visitor', () => client.customEvent('trial_started', event));
    event.properties.state = 'after';
    await client.customEvent('outside_scope', { email: 'ada@example.test' });
    await runWithVisitorId('ambient-visitor', () => client.customEvent('ambient_event', {
      email: 'ada@example.test',
      visitorId: ' \t ',
    }));

    expect(payloads(fetch)).toEqual([
      {
        event_key: 'trial_started',
        email: 'ada@example.test',
        visitor_id: 'explicit-visitor',
        properties: { state: 'before' },
      },
      { event_key: 'outside_scope', email: 'ada@example.test' },
      { event_key: 'ambient_event', email: 'ada@example.test', visitor_id: 'ambient-visitor' },
    ]);
  });

  it('rejects the returned promise for invalid events instead of throwing synchronously', async () => {
    const fetch = successfulFetch();
    const client = new Client('token', { fetch });
    let outcome: Promise<unknown> | undefined;
    expect(() => { outcome = client.userLogin({}); }).not.toThrow();
    await expect(outcome).rejects.toBeInstanceOf(ValidationError);
    await expect(client.customEvent(undefined as never, { email: 'ada@example.test' })).rejects.toBeInstanceOf(ValidationError);
    await expect(client.userLogin(undefined as never)).rejects.toBeInstanceOf(ValidationError);
    await expect(client.userLogin({ email: 42 as never })).rejects.toBeInstanceOf(ValidationError);
    expect(fetch).not.toHaveBeenCalled();
  });

  it('sends typed order fields, items and UTC dates as properties without mutating caller properties', async () => {
    const fetch = successfulFetch();
    const client = new Client('token', { fetch });
    const properties = { outlet: 'Jakarta' };
    await client.orders.paid({
      orderId: 'INV-1', amount: 0, currency: 'IDR', couponCode: 'FREE100', discountAmount: 0, orderNumber: ' ',
      paymentDueAt: new Date('2026-12-20T10:00:00+07:00'),
      items: [{ productId: 'SKU-1', name: 'Kelas', quantity: 2, price: 50_000, variant: 'Pro', discountAmount: 0 }],
    }, { email: 'ada@example.test', properties });
    await client.subscriptions.started({ subscriptionId: 'SUB-1', plan: 'Pro', amount: 99, isTrial: true }, { email: 'ada@example.test' });
    await client.orders.canceled({ orderId: 'INV-2', amount: 10, currency: 'IDR' }, { email: 'ada@example.test' });
    expect(payloads(fetch).map((payload) => payload.properties)).toEqual([
      {
        outlet: 'Jakarta', order_id: 'INV-1', amount: 0, currency: 'IDR', coupon_code: 'FREE100', payment_due_at: '2026-12-20T03:00:00.000Z',
        items: [{ product_id: 'SKU-1', name: 'Kelas', quantity: 2, price: 50_000, variant: 'Pro' }],
      },
      { subscription_id: 'SUB-1', plan: 'Pro', is_trial: true },
      { order_id: 'INV-2', currency: 'IDR', amount: 10 },
    ]);
    expect(properties).toEqual({ outlet: 'Jakarta' });
  });

  it('rejects missing required fields, invalid typed values and conflicting properties before delivery', async () => {
    const fetch = successfulFetch();
    const client = new Client('token', { fetch });
    const email = 'ada@example.test';
    for (const [call, text] of [
      [() => client.orders.paid({ amount: 1, currency: 'IDR' } as never, { email }), 'order_paid requires order_id'],
      [() => client.orders.paid({ orderId: 'o', currency: 'IDR' }, { email }), 'order_paid requires amount'],
      [() => client.orders.created({ orderId: 'o', amount: 1, currency: ' \t' }, { email }), 'order_created requires currency'],
      [() => client.orders.refunded({ orderId: 'o', amount: 1, currency: 'IDR' }, { email }), 'order_refunded requires refund_id'],
      [() => client.subscriptions.started({ subscriptionId: 's' }, { email }), 'subscription_started requires plan or plan_id'],
      [() => client.subscriptions.canceled({} as never, { email }), 'subscription_canceled requires subscription_id'],
      [() => client.orders.paid({ orderId: 'o', amount: Number.NaN, currency: 'IDR' }, { email }), 'order.amount'],
      [() => client.orders.paid({ orderId: 'o', amount: '125' as never, currency: 'IDR' }, { email }), 'order.amount'],
      [() => client.orders.paid({ orderId: 42 as never, amount: 1, currency: 'IDR' }, { email }), 'order.orderId'],
      [() => client.orders.paid({ orderId: 'o', amount: 1, currency: 'IDR', paymentDueAt: '2026-01-01' as never }, { email }), 'order.paymentDueAt'],
      [() => client.orders.paid({ orderId: 'o', amount: 1, currency: 'IDR', items: [{ productId: 'p', name: 'n', quantity: Infinity, price: 1 }] }, { email }), 'order.items[0].quantity'],
      [() => client.subscriptions.started({ subscriptionId: 's', planId: 'p', isTrial: 'yes' as never }, { email }), 'isTrial'],
      [() => client.orders.paid({ orderId: 'o', amount: 1, currency: 'IDR' }, { email, properties: { amount: 2 } }), '"amount"'],
      [() => client.orders.paid({ orderId: 'o', amount: 1, currency: 'IDR' }, { email, properties: { order_id: 'x' } }), '"order_id"'],
      [() => client.orders.paid(undefined as never, { email }), 'order must be an object'],
      [() => client.orders.paid({ orderId: 'o', amount: 1, currency: 'IDR' }, undefined as never), 'event'],
    ] as const) {
      let outcome: Promise<unknown> | undefined;
      expect(() => { outcome = call(); }).not.toThrow();
      await expect(outcome).rejects.toThrow(text);
      await expect(outcome).rejects.toBeInstanceOf(ValidationError);
    }
    expect(fetch).not.toHaveBeenCalled();
  });

  it('sends the same payload and timestamp across retries', async () => {
    const fetch = vi.fn()
      .mockResolvedValueOnce(new Response('unavailable', { status: 503 }))
      .mockImplementationOnce(successfulFetch());
    const client = new Client('token', { fetch, retryCount: 1 });
    await client.orders.paid({ orderId: 'order-1', amount: 125.75, currency: 'IDR' }, { email: 'ada@example.test', occurredAt: new Date('2026-09-13T08:15:30.250+07:00') });
    const bodies = fetch.mock.calls.map(([, init]) => JSON.parse((init as RequestInit).body as string));
    expect(bodies[0]).toMatchObject({ occurred_at: '2026-09-13T01:15:30.250Z' });
    expect(bodies[0]).not.toHaveProperty('event_id');
    expect(bodies[1]).toEqual(bodies[0]);
    await expect(client.orders.paid({ orderId: 'order-1', amount: 1, currency: 'IDR' }, { email: 'ada@example.test', occurredAt: new Date(Number.NaN) })).rejects.toThrow('occurredAt');
  });
});
