package dev.rotaclara.market.order;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.rotaclara.market.order.OrderModels.Line;

public interface OrderRepository {
    record ExistingOrder(UUID id, String fingerprint) {}
    record Inventory(String name, int priceCents, int stock) {}

    boolean create(UUID id, UUID key, String fingerprint);
    ExistingOrder findByKey(UUID key);
    Optional<Inventory> lockInventory(String sku);
    void reserve(UUID orderId, String sku, Inventory product, int quantity);
    Optional<OffsetDateTime> findCreatedAt(UUID id);
    List<Line> findLines(UUID id);
}
