package dev.rotaclara.market;

import org.springframework.http.HttpStatusCode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class CheckoutService {
    private final JdbcClient database;

    public CheckoutService(JdbcClient database) {
        this.database = database;
    }

    public record Receipt(UUID id, OffsetDateTime createdAt, List<Line> items, long totalCents) {}
    public record Line(String sku, String name, int priceCents, int quantity) {}
    private record Inventory(String name, int priceCents, int stock) {}
    private record Existing(UUID id, String fingerprint) {}
    public record Outcome(Receipt receipt, boolean replayed) {}

    @Transactional
    public Outcome place(UUID key, List<ShopApi.OrderLine> items) {
        SortedMap<String, Integer> quantities = new TreeMap<>();
        for (var item : items) {
            int quantity = quantities.merge(item.sku(), item.quantity(), Integer::sum);
            if (quantity > 10) {
                throw error(400, "O limite é de 10 unidades por produto.");
            }
        }

        String fingerprint = fingerprint(quantities);
        UUID id = UUID.randomUUID();
        int inserted = database.sql("""
            INSERT INTO shop_order(id, idempotency_key, request_fingerprint)
            VALUES (:id, :key, :fingerprint) ON CONFLICT (idempotency_key) DO NOTHING
            """)
            .param("id", id).param("key", key).param("fingerprint", fingerprint).update();

        if (inserted == 0) {
            var existing = database.sql("SELECT id, request_fingerprint FROM shop_order WHERE idempotency_key = :key")
                .param("key", key)
                .query((rs, row) -> new Existing(rs.getObject("id", UUID.class), rs.getString("request_fingerprint")))
                .single();
            if (!existing.fingerprint().equals(fingerprint)) {
                throw error(409, "Esta tentativa já foi usada para outro carrinho.");
            }
            return new Outcome(receipt(existing.id()), true);
        }

        // All checkouts acquire row locks in SKU order, even if customers add items in different orders.
        quantities.forEach((sku, quantity) -> reserve(id, sku, quantity));
        return new Outcome(receipt(id), false);
    }

    private void reserve(UUID orderId, String sku, int quantity) {
        var product = database.sql("SELECT name, price_cents, stock FROM product WHERE sku = :sku FOR UPDATE")
            .param("sku", sku)
            .query((rs, row) -> new Inventory(rs.getString("name"), rs.getInt("price_cents"), rs.getInt("stock")))
            .optional().orElseThrow(() -> error(404, "Produto não encontrado."));
        if (product.stock() < quantity) {
            throw error(409, "Estoque insuficiente para " + product.name() + ".");
        }
        database.sql("UPDATE product SET stock = stock - :qty WHERE sku = :sku")
            .param("qty", quantity).param("sku", sku).update();
        database.sql("""
            INSERT INTO order_line(order_id, sku, name_snapshot, price_cents, quantity)
            VALUES (:id, :sku, :name, :price, :qty)
            """)
            .param("id", orderId).param("sku", sku).param("name", product.name())
            .param("price", product.priceCents()).param("qty", quantity).update();
    }

    public Receipt receipt(UUID id) {
        var created = database.sql("SELECT created_at FROM shop_order WHERE id = :id")
            .param("id", id).query((rs, row) -> rs.getObject("created_at", OffsetDateTime.class))
            .optional().orElseThrow(() -> error(404, "Pedido não encontrado."));
        var lines = database.sql("""
            SELECT sku, name_snapshot, price_cents, quantity FROM order_line
            WHERE order_id = :id ORDER BY sku
            """)
            .param("id", id)
            .query((rs, row) -> new Line(rs.getString("sku"), rs.getString("name_snapshot"),
                rs.getInt("price_cents"), rs.getInt("quantity"))).list();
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

    static ResponseStatusException error(int code, String detail) {
        return new ResponseStatusException(HttpStatusCode.valueOf(code), detail);
    }
}
