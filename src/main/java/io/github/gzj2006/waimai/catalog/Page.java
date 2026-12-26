package io.github.gzj2006.waimai.catalog;

import java.util.List;

public record Page<T>(List<T> items, int total, long page, int size) {
    static <T> Page<T> of(List<T> matches, long page, int size) {
        long lastPage = (matches.size() + (long) size - 1) / size;
        if (page > lastPage) {
            return new Page<>(List.of(), matches.size(), page, size);
        }
        int start = (int) ((page - 1) * size);
        int end = (int) Math.min((long) start + size, matches.size());
        return new Page<>(List.copyOf(matches.subList(start, end)), matches.size(), page, size);
    }
}
