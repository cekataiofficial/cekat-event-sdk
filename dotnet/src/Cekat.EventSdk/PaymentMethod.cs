namespace Cekat.EventSdk;

/// <summary>Payment methods Cekat reports on. Any other string is accepted.</summary>
public static class PaymentMethod
{
    /// <summary><c>qris</c>.</summary>
    public const string Qris = "qris";

    /// <summary><c>bank_transfer</c>.</summary>
    public const string BankTransfer = "bank_transfer";

    /// <summary><c>ewallet</c>.</summary>
    public const string EWallet = "ewallet";

    /// <summary><c>card</c>.</summary>
    public const string Card = "card";

    /// <summary><c>va</c>.</summary>
    public const string VirtualAccount = "va";

    /// <summary><c>cod</c>.</summary>
    public const string CashOnDelivery = "cod";

    /// <summary><c>paylater</c>.</summary>
    public const string PayLater = "paylater";

    /// <summary><c>other</c>.</summary>
    public const string Other = "other";
}
