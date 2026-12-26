package io.github.gzj2006.waimai.catalog;

public record Store(
        long id, String name, boolean isOpen,
        long minOrderFen, long deliveryFeeFen, long version
) {}
