package io.github.gzj2006.waimai.catalog;

public record Dish(
        long id, long storeId, String name, String category, long priceFen,
        int stock, Status status, String description, long version
) {
    public enum Status {
        ON_SALE, OFF_SALE
    }
}
