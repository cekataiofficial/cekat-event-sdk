<?php

declare(strict_types=1);

namespace Cekat\EventSdk;

/** Payment methods Cekat reports on. Any other string is accepted. */
final class PaymentMethod
{
    public const QRIS = 'qris';
    public const BANK_TRANSFER = 'bank_transfer';
    public const EWALLET = 'ewallet';
    public const CARD = 'card';
    public const VA = 'va';
    public const COD = 'cod';
    public const PAYLATER = 'paylater';
    public const OTHER = 'other';

    private function __construct() {}
}
