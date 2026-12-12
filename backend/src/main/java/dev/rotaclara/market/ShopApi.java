package dev.rotaclara.market;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class ShopApi {
    private final JdbcClient database;
    private final CheckoutService checkout;

    public ShopApi(JdbcClient database, CheckoutService checkout) {
        this.database = database;
        this.checkout = checkout;
    }

    public record Product(String sku, String name, String category, String description,
                          String image, int priceCents, int stock) {}
    public record OrderLine(@NotBlank @Pattern(regexp = "[a-z0-9-]{1,40}") String sku,
                            @Min(1) @Max(10) int quantity) {}
    public record CheckoutRequest(@NotEmpty @Size(max = 20) List<@NotNull @Valid OrderLine> items) {}

    @GetMapping("/products")
    public List<Product> products(@RequestParam(defaultValue = "") String q,
                                  @RequestParam(defaultValue = "") String category,
                                  @RequestParam(defaultValue = "featured") String sort) {
        String ordering = switch (sort) {
            case "price-asc" -> "price_cents ASC, sku";
            case "price-desc" -> "price_cents DESC, sku";
            case "featured" -> "display_order, sku";
            default -> throw CheckoutService.error(400, "Ordenação inválida.");
        };
        if (q.length() > 100 || category.length() > 40) {
            throw CheckoutService.error(400, "Os filtros excedem o tamanho permitido.");
        }
        return database.sql("""
            SELECT sku, name, category, description, image, price_cents, stock FROM product
            WHERE (:category = '' OR category = :category)
              AND position(:search IN lower(name || ' ' || category || ' ' || description)) > 0
            ORDER BY
            """ + ordering)
            .param("category", category.strip())
            .param("search", q.strip().toLowerCase(Locale.ROOT))
            .query((rs, ignored) -> new Product(rs.getString("sku"), rs.getString("name"),
                rs.getString("category"), rs.getString("description"), rs.getString("image"),
                rs.getInt("price_cents"), rs.getInt("stock")))
            .list();
    }

    @GetMapping("/categories")
    public List<String> categories() {
        return database.sql("SELECT DISTINCT category FROM product ORDER BY category").query(String.class).list();
    }

    @PostMapping("/orders")
    public ResponseEntity<CheckoutService.Receipt> create(
            @RequestHeader("Idempotency-Key") UUID key,
            @Valid @RequestBody CheckoutRequest request) {
        var outcome = checkout.place(key, request.items());
        if (outcome.replayed()) {
            return ResponseEntity.ok(outcome.receipt());
        }
        return ResponseEntity.created(URI.create("/api/orders/" + outcome.receipt().id())).body(outcome.receipt());
    }

    @GetMapping("/orders/{id}")
    public CheckoutService.Receipt receipt(@PathVariable UUID id) {
        return checkout.receipt(id);
    }
}
