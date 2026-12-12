package dev.rotaclara.market.order;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class OrderModels {
    private OrderModels() {}

    public record Item(@NotBlank @Pattern(regexp = "[a-z0-9-]{1,40}") String sku,
                       @Min(1) @Max(10) int quantity) {}

    public record Receipt(UUID id, OffsetDateTime createdAt, List<Line> items, long totalCents) {}
    public record Line(String sku, String name, int priceCents, int quantity) {}
    public record Checkout(Receipt receipt, boolean replayed) {}
}
