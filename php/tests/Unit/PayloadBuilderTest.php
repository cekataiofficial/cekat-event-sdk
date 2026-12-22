<?php

declare(strict_types=1);

namespace Cekat\EventSdk\Tests\Unit;

use Cekat\EventSdk\EventInput;
use Cekat\EventSdk\Exception\ValidationException;
use Cekat\EventSdk\Internal\PayloadBuilder;
use PHPUnit\Framework\Attributes\DataProvider;
use PHPUnit\Framework\TestCase;

final class PayloadBuilderTest extends TestCase
{
    private function builder(): PayloadBuilder
    {
        return new PayloadBuilder(static fn(): \DateTimeImmutable => new \DateTimeImmutable('2026-09-13T01:15:30.250999Z'));
    }

    /** @return array<string, mixed> */
    private function build(string $eventKey, EventInput $event, ?string $ambient = null): array
    {
        /** @var array<string, mixed> $payload */
        $payload = json_decode($this->builder()->build($eventKey, $event, $ambient), true, 512, JSON_THROW_ON_ERROR);

        return $payload;
    }

    public function testBuildsExactPayloadPreservingIdentityWhitespaceAndTrimmingVisitor(): void
    {
        $payload = $this->build(' custom_event ', new EventInput(
            email: ' ada@example.test ',
            phoneNumber: ' +628123 ',
            contactName: ' Ada ',
            visitorId: " explicit-visitor\t",
            properties: ['nested' => ['value', 12.5, null]],
        ), ' ambient ');

        self::assertSame([
            'event_key' => ' custom_event ',
            'occurred_at' => '2026-09-13T01:15:30.250Z',
            'email' => ' ada@example.test ',
            'phone_number' => ' +628123 ',
            'contact_name' => ' Ada ',
            'visitor_id' => 'explicit-visitor',
            'properties' => ['nested' => ['value', 12.5, null]],
        ], $payload);
    }

    public function testBlankExplicitVisitorFallsBackToAmbientAndBlankAmbientIsOmitted(): void
    {
        self::assertSame('ambient', $this->build('user_login', new EventInput(email: 'a@example.test', visitorId: ' '), ' ambient ')['visitor_id']);
        self::assertArrayNotHasKey('visitor_id', $this->build('user_login', new EventInput(email: 'a@example.test'), " \t"));
        self::assertArrayNotHasKey('properties', $this->build('user_login', new EventInput(email: 'a@example.test')));
    }

    public function testRejectsBlankEventKeyAndMissingIdentity(): void
    {
        $this->assertInvalid('event key', fn() => $this->build(" \t", new EventInput(email: 'a@example.test')));
        $this->assertInvalid('email or phone number', fn() => $this->build('user_login', new EventInput(email: ' ', phoneNumber: "\n", contactName: 'Ada')));
        self::assertSame('+62', $this->build('user_login', new EventInput(phoneNumber: '+62'))['phone_number']);
    }

    public function testOccurredAtAndNoEventId(): void
    {
        $explicit = $this->build('order_paid', new EventInput(
            email: 'a@example.test',
            occurredAt: new \DateTimeImmutable('2026-09-13T08:15:30.250999+07:00'),
        ));
        self::assertSame('2026-09-13T01:15:30.250Z', $explicit['occurred_at']);
        self::assertArrayNotHasKey('event_id', $explicit);
        self::assertArrayNotHasKey('is_common', $explicit);

        $before = new \DateTimeImmutable();
        /** @var array<string, string> $generated */
        $generated = json_decode((new PayloadBuilder())->build('order_paid', new EventInput(email: 'a@example.test'), null), true, 512, JSON_THROW_ON_ERROR);
        self::assertMatchesRegularExpression('/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$/', $generated['occurred_at']);
        $occurredAt = new \DateTimeImmutable($generated['occurred_at']);
        self::assertGreaterThanOrEqual($before->getTimestamp() - 1, $occurredAt->getTimestamp());
        self::assertLessThanOrEqual(time() + 1, $occurredAt->getTimestamp());

        $this->assertInvalid('occurredAt', fn() => $this->build('order_paid', new EventInput(email: 'a@example.test', occurredAt: (new \DateTimeImmutable('@0'))->setDate(10000, 1, 1))));
    }

    public function testTopLevelPropertiesAlwaysEncodeAsObjects(): void
    {
        self::assertSame('{}', $this->propertiesJson([]));
        self::assertSame('{}', $this->propertiesJson(new \stdClass()));
        self::assertSame('{"a":1,"list":[],"empty":{}}', $this->propertiesJson(['a' => 1, 'list' => [], 'empty' => new \stdClass()]));
        $this->assertInvalid('must be an object', fn() => $this->build('user_login', new EventInput(email: 'a@example.test', properties: ['value'])));
    }

    public function testAcceptsJsonSerializableAndNormalizesSafeNumbers(): void
    {
        $serializable = new class implements \JsonSerializable {
            public function jsonSerialize(): mixed
            {
                return ['sku' => 'A-1', 'quantity' => 2];
            }
        };
        self::assertSame(
            '{"item":{"sku":"A-1","quantity":2},"max":9007199254740991,"min":-9007199254740991,"decimal":1.5,"float":2.0}',
            $this->propertiesJson(['item' => $serializable, 'max' => 9007199254740991, 'min' => -9007199254740991, 'decimal' => 1.5, 'float' => 2.0]),
        );
    }

    /**
     * @return iterable<string, array{mixed, string}>
     */
    public static function invalidProperties(): iterable
    {
        yield 'NaN' => [['risk' => NAN], 'properties.risk'];
        yield 'positive infinity' => [['risk' => INF], 'properties.risk'];
        yield 'negative infinity' => [['risk' => -INF], 'properties.risk'];
        yield 'unsafe high integer' => [['id' => 9007199254740992], 'properties.id'];
        yield 'unsafe low integer' => [['id' => -9007199254740992], 'properties.id'];
        yield 'unsafe integral float' => [['id' => 9007199254740992.0], 'properties.id'];
        yield 'nested unsafe integer' => [['order' => ['items' => [1, PHP_INT_MAX]]], 'properties.order.items[1]'];
        yield 'integer key' => [['map' => [5 => 'five']], 'integer key'];
        yield 'arbitrary object' => [['when' => new \DateTimeImmutable()], 'properties.when'];
        yield 'closure' => [['fn' => static fn() => null], 'properties.fn'];
        yield 'invalid UTF-8' => [['text' => "\xB1\x31"], 'UTF-8'];
    }

    #[DataProvider('invalidProperties')]
    public function testRejectsNonPortableProperties(mixed $properties, string $message): void
    {
        /** @var array<array-key, mixed> $properties */
        $this->assertInvalid($message, fn() => $this->build('order_paid', new EventInput(email: 'a@example.test', properties: $properties)));
    }

    public function testRejectsResourcesAndCyclesButAcceptsRepeatedReferences(): void
    {
        $resource = fopen('php://memory', 'r');
        self::assertIsResource($resource);
        $this->assertInvalid('properties.stream', fn() => $this->build('order_paid', new EventInput(email: 'a@example.test', properties: ['stream' => $resource])));
        fclose($resource);

        $cycle = new \stdClass();
        $cycle->self = $cycle;
        $this->assertInvalid('cycle', fn() => $this->build('order_paid', new EventInput(email: 'a@example.test', properties: ['value' => $cycle])));

        $shared = new \stdClass();
        $shared->value = 'reused';
        self::assertSame('{"first":{"value":"reused"},"second":{"value":"reused"}}', $this->propertiesJson(['first' => $shared, 'second' => $shared]));
    }

    /** @param array<array-key, mixed>|\stdClass $properties */
    private function propertiesJson(array|\stdClass $properties): string
    {
        $payload = $this->builder()->build('user_login', new EventInput(email: 'a@example.test', properties: $properties), null);
        /** @var \stdClass $decoded */
        $decoded = json_decode($payload, false, 512, JSON_THROW_ON_ERROR);

        return json_encode($decoded->properties, JSON_THROW_ON_ERROR | JSON_PRESERVE_ZERO_FRACTION);
    }

    private function assertInvalid(string $message, callable $callback): void
    {
        try {
            $callback();
        } catch (ValidationException $error) {
            self::assertStringContainsString($message, $error->getMessage());
            self::assertStringNotContainsString('very-secret', $error->getMessage());

            return;
        }
        self::fail('Expected ValidationException mentioning ' . $message);
    }
}
