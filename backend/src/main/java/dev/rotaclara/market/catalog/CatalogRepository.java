package dev.rotaclara.market.catalog;

import java.util.List;

public interface CatalogRepository {
    enum Sort { FEATURED, PRICE_ASC, PRICE_DESC }

    List<Product> search(String query, String category, Sort sort);
    List<String> categories();
}
