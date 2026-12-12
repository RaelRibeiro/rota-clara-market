package dev.rotaclara.market.order;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.rotaclara.market.order.OrderModels.Line;

@Repository
public class JdbcOrderRepository implements OrderRepository {
    private final JdbcClient database;

    public JdbcOrderRepository(JdbcClient database) {
        this.database = database;
    }

    @Override
    public boolean create(UUID id, UUID key, String fingerprint) {
        return database.sql("""
            INSERT INTO shop_order(id, idempotency_key, request_fingerprint)
            VALUES (:id, :key, :fingerprint) ON CONFLICT (idempotency_key) DO NOTHING
            """).param("id", id).param("key", key).param("fingerprint", fingerprint).update() == 1;
    }

    @Override
    public ExistingOrder findByKey(UUID key) {
        return database.sql("SELECT id, request_fingerprint FROM shop_order WHERE idempotency_key = :key")
            .param("key", key)
            .query((rs, row) -> new ExistingOrder(rs.getObject("id", UUID.class), rs.getString("request_fingerprint")))
            .single();
    }

    @Override
    public Optional<Inventory> lockInventory(String sku) {
        return database.sql("SELECT name, price_cents, stock FROM product WHERE sku = :sku FOR UPDATE")
            .param("sku", sku)
            .query((rs, row) -> new Inventory(rs.getString("name"), rs.getInt("price_cents"), rs.getInt("stock")))
            .optional();
    }

    @Override
    public void reserve(UUID orderId, String sku, Inventory product, int quantity) {
        database.sql("UPDATE product SET stock = stock - :qty WHERE sku = :sku")
            .param("qty", quantity).param("sku", sku).update();
        database.sql("""
            INSERT INTO order_line(order_id, sku, name_snapshot, price_cents, quantity)
            VALUES (:id, :sku, :name, :price, :qty)
            """)
            .param("id", orderId).param("sku", sku).param("name", product.name())
            .param("price", product.priceCents()).param("qty", quantity).update();
    }

    @Override
    public Optional<OffsetDateTime> findCreatedAt(UUID id) {
        return database.sql("SELECT created_at FROM shop_order WHERE id = :id")
            .param("id", id).query((rs, row) -> rs.getObject("created_at", OffsetDateTime.class))
            .optional();
    }

    @Override
    public List<Line> findLines(UUID id) {
        return database.sql("""
            SELECT sku, name_snapshot, price_cents, quantity FROM order_line
            WHERE order_id = :id ORDER BY sku
            """)
            .param("id", id)
            .query((rs, row) -> new Line(rs.getString("sku"), rs.getString("name_snapshot"),
                rs.getInt("price_cents"), rs.getInt("quantity"))).list();
    }
}
