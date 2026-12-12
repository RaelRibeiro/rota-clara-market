package dev.rotaclara.market.order;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import dev.rotaclara.market.order.OrderFailure.Kind;
import dev.rotaclara.market.order.OrderModels.Checkout;
import dev.rotaclara.market.order.OrderModels.Item;
import dev.rotaclara.market.order.OrderModels.Receipt;

@Service
public class CheckoutService {
    private final OrderRepository orders;

    public CheckoutService(OrderRepository orders) {
        this.orders = orders;
    }

    @Transactional
    public Checkout place(UUID key, List<Item> items) {
        SortedMap<String, Integer> quantities = new TreeMap<>();
        for (var item : items) {
            if (quantities.merge(item.sku(), item.quantity(), Integer::sum) > 10) {
                throw new OrderFailure(Kind.INVALID, "Orders are limited to 10 units per product.");
            }
        }

        String fingerprint = fingerprint(quantities);
        UUID id = UUID.randomUUID();
        if (!orders.create(id, key, fingerprint)) {
            var existing = orders.findByKey(key);
            if (!existing.fingerprint().equals(fingerprint)) {
                throw new OrderFailure(Kind.CONFLICT, "This checkout key has already been used for a different cart.");
            }
            return new Checkout(receipt(existing.id()), true);
        }

        quantities.forEach((sku, quantity) -> reserve(id, sku, quantity));
        return new Checkout(receipt(id), false);
    }

    private void reserve(UUID orderId, String sku, int quantity) {
        var product = orders.lockInventory(sku)
            .orElseThrow(() -> new OrderFailure(Kind.MISSING, "Product not found."));
        if (product.stock() < quantity) {
            throw new OrderFailure(Kind.CONFLICT, "Insufficient stock for " + product.name() + ".");
        }
        orders.reserve(orderId, sku, product, quantity);
    }

    public Receipt receipt(UUID id) {
        var created = orders.findCreatedAt(id)
            .orElseThrow(() -> new OrderFailure(Kind.MISSING, "Order not found."));
        var lines = orders.findLines(id);
        long total = lines.stream().mapToLong(line -> (long) line.priceCents() * line.quantity()).sum();
        return new Receipt(id, created, List.copyOf(lines), total);
    }

    private static String fingerprint(SortedMap<String, Integer> quantities) {
        String canonical = quantities.entrySet().stream()
            .map(item -> item.getKey() + ":" + item.getValue())
            .collect(Collectors.joining(","));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", error);
        }
    }
}
