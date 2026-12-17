import {
  ApiError,
  AuthenticationError,
  BillingInterval,
  Client,
  ContractError,
  EventDefinitionNotFoundError,
  Orders,
  PaymentMethod,
  PurchaseType,
  SalesChannel,
  Subscriptions,
  ResponseDecodeError,
  TransportError,
  ValidationError,
  currentVisitorId,
  runWithVisitorFromHeaders,
  runWithVisitorFromRequest,
  runWithVisitorId,
} from '../../src/node/index.js';
import type {
  Acknowledgement,
  CallOptions,
  ClientOptions,
  EventInput,
  FetchLike,
  Issue,
  Item,
  JsonValue,
  Order,
  Subscription,
} from '../../src/node/index.js';
import * as NodeApi from '../../src/node/index.js';

// @ts-expect-error DeliveryConfig is an internal delivery type, not Node barrel API.
import type { DeliveryConfig } from '../../src/node/index.js';
// @ts-expect-error WirePayload is an internal transport type, not Node barrel API.
import type { WirePayload } from '../../src/node/index.js';

type Assert<T extends true> = T;
type ExpectedValueExportName =
  | 'ApiError'
  | 'AuthenticationError'
  | 'BillingInterval'
  | 'Client'
  | 'ContractError'
  | 'EventDefinitionNotFoundError'
  | 'Orders'
  | 'PaymentMethod'
  | 'PurchaseType'
  | 'SalesChannel'
  | 'Subscriptions'
  | 'ResponseDecodeError'
  | 'TransportError'
  | 'ValidationError'
  | 'currentVisitorId'
  | 'runWithVisitorFromHeaders'
  | 'runWithVisitorFromRequest'
  | 'runWithVisitorId';
type ValueExportName = keyof typeof NodeApi;
type _NoUnexpectedValueExports = Assert<Exclude<ValueExportName, ExpectedValueExportName> extends never ? true : false>;
type _AllExpectedValueExports = Assert<ExpectedValueExportName extends ValueExportName ? true : false>;

const fetch: FetchLike = async () => new Response(JSON.stringify({
  success: true,
  data: { success: true, message: 'accepted', event_key: 'user_login', validated_properties: [] },
}), { status: 200 });
const clientOptions: ClientOptions = { fetch };
const event: EventInput = { email: 'ada@example.test', properties: { count: 1 } };
const callOptions: CallOptions = {};
const json: JsonValue = { enabled: true };
const acknowledgement: Promise<Acknowledgement> = new Client('token', clientOptions).userLogin(event, callOptions);
const item: Item = { productId: 'SKU-1', name: 'Kelas', quantity: 1, price: 150000 };
const order: Order = { orderId: 'INV-1', amount: 150000, currency: 'IDR', purchaseType: PurchaseType.oneTime, salesChannel: SalesChannel.website, paymentMethod: PaymentMethod.qris, items: [item] };
const subscription: Subscription = { subscriptionId: 'SUB-1', planId: 'pro', billingInterval: BillingInterval.month, isTrial: true };
const orders: Orders = new Client('token', clientOptions).orders;
const subscriptions: Subscriptions = new Client('token', clientOptions).subscriptions;
const paid: Promise<Acknowledgement> = orders.paid(order, event, callOptions);
const started: Promise<Acknowledgement> = subscriptions.started(subscription, event);
const issue: Issue = { code: 'missing_required', property: 'order_id', message: 'order_id is required' };
const contractError: Error = new ContractError('invalid', [issue], { rawBody: '', attempts: 1 });

const validationError: Error = new ValidationError('invalid');
const apiError: Error = new ApiError('bad request', 400, { rawBody: '', attempts: 1 });
const authenticationError: Error = new AuthenticationError('unauthorized', { rawBody: '', attempts: 1 });
const eventDefinitionError: Error = new EventDefinitionNotFoundError('missing', { rawBody: '', attempts: 1 });
const decodeError: Error = new ResponseDecodeError('invalid response', '', 1);
const transportError: Error = new TransportError('transport failed', 1, new Error('cause'));
const visitorId: string | undefined = currentVisitorId();
const scopedVisitor: string | undefined = runWithVisitorId('visitor', currentVisitorId);
const headerVisitor: string | undefined = runWithVisitorFromHeaders({ 'x-cekat-visitor-id': 'visitor' }, undefined, currentVisitorId);
const requestVisitor: string | undefined = runWithVisitorFromRequest({ headers: {} }, currentVisitorId);

void [
  acknowledgement,
  contractError,
  paid,
  started,
  apiError,
  authenticationError,
  decodeError,
  eventDefinitionError,
  headerVisitor,
  json,
  requestVisitor,
  scopedVisitor,
  transportError,
  validationError,
  visitorId,
];
