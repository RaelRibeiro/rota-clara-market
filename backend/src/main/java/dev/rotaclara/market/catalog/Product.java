package dev.rotaclara.market.catalog;

public record Product(String sku, String name, String category, String description,
                      String image, int priceCents, int stock) {}
