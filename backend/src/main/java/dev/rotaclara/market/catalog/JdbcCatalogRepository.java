package dev.rotaclara.market.catalog;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Locale;

@Repository
public class JdbcCatalogRepository implements CatalogRepository {
    private final JdbcClient database;

    public JdbcCatalogRepository(JdbcClient database) {
        this.database = database;
    }

    @Override
    public List<Product> search(String query, String category, Sort sort) {
        String ordering = switch (sort) {
            case PRICE_ASC -> "price_cents ASC, sku";
            case PRICE_DESC -> "price_cents DESC, sku";
            case FEATURED -> "display_order, sku";
        };
        return database.sql("""
            SELECT sku, name, category, description, image, price_cents, stock FROM product
            WHERE (:category = '' OR category = :category)
              AND lower(name || ' ' || category || ' ' || description) LIKE :search ESCAPE '!'
            ORDER BY
            """ + ordering)
            .param("category", category.strip())
            .param("search", "%" + query.strip().toLowerCase(Locale.ROOT)
                .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%")
            .query((rs, ignored) -> new Product(rs.getString("sku"), rs.getString("name"),
                rs.getString("category"), rs.getString("description"), rs.getString("image"),
                rs.getInt("price_cents"), rs.getInt("stock")))
            .list();
    }

    @Override
    public List<String> categories() {
        return database.sql("SELECT DISTINCT category FROM product ORDER BY category")
            .query(String.class).list();
    }
}
