package dev.rotaclara.market.http;

import dev.rotaclara.market.catalog.CatalogRepository;
import dev.rotaclara.market.catalog.CatalogRepository.Sort;
import dev.rotaclara.market.catalog.Product;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
public class CatalogController {
    private final CatalogRepository catalog;

    public CatalogController(CatalogRepository catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/products")
    public List<Product> products(@RequestParam(defaultValue = "") String q,
                                  @RequestParam(defaultValue = "") String category,
                                  @RequestParam(defaultValue = "featured") String sort) {
        Sort ordering = switch (sort) {
            case "price-asc" -> Sort.PRICE_ASC;
            case "price-desc" -> Sort.PRICE_DESC;
            case "featured" -> Sort.FEATURED;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ordenação inválida.");
        };
        if (q.length() > 100 || category.length() > 40) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Os filtros excedem o tamanho permitido.");
        }
        return catalog.search(q, category, ordering);
    }

    @GetMapping("/categories")
    public List<String> categories() {
        return catalog.categories();
    }
}
