package io.github.gzj2006.waimai.catalog;

import java.util.List;

public record Page<T>(List<T> items, long total, long page, int size) {}
