namespace Cekat.EventSdk;

/// <summary>One product line of an order. Credits of a top-up are the quantity; the price is per unit.</summary>
public sealed record Item
{
    /// <summary>Your product ID.</summary>
    public required string ProductId { get; init; }

    /// <summary>The product name.</summary>
    public required string Name { get; init; }

    /// <summary>The quantity, or the credits of a top-up.</summary>
    public required decimal Quantity { get; init; }

    /// <summary>The unit price in major units.</summary>
    public required decimal Price { get; init; }

    /// <summary>The stock-keeping unit.</summary>
    public string? Sku { get; init; }

    /// <summary>The product variant.</summary>
    public string? Variant { get; init; }

    /// <summary>The product category.</summary>
    public string? Category { get; init; }

    /// <summary>The discount on this line.</summary>
    public decimal? DiscountAmount { get; init; }
}
