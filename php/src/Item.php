<?php

declare(strict_types=1);

namespace Cekat\EventSdk;

/**
 * One product line of an order. Credits of a top-up are the quantity; price is per unit.
 */
final readonly class Item
{
    public function __construct(
        public string $productId,
        public string $name,
        public int|float $quantity,
        public int|float $price,
        public ?string $sku = null,
        public ?string $variant = null,
        public ?string $category = null,
        public int|float|null $discountAmount = null,
    ) {}
}
