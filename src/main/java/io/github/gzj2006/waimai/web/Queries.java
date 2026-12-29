package io.github.gzj2006.waimai.web;

import io.github.gzj2006.waimai.catalog.Page;
import java.util.*;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class Queries {
    private Queries() {}
    public static long offset(long page, int size) {
        if (page < 1 || size < 1 || size > 100 || page - 1 > Long.MAX_VALUE / size)
            throw ApiException.badRequest("页码须大于 0，每页条数须为 1 至 100");
        return (page - 1) * size;
    }
    public static String contains(String value) {
        if (value != null && value.length() > 80) throw ApiException.badRequest("搜索词最多 80 个字符");
        return "%" + Objects.requireNonNullElse(value, "").strip()
                .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }
    public static <T> Page<T> page(JdbcClient db, String where, List<?> args,
                                  String orderBy, RowMapper<T> mapper, long page, int size) {
        long offset = offset(page, size);
        long total = db.sql("SELECT COUNT(*) " + where).params(args).query(Long.class).single();
        List<Object> all = new ArrayList<>(args);
        all.add(size);
        all.add(offset);
        return new Page<>(db.sql("SELECT * " + where + " ORDER BY " + orderBy + " LIMIT ? OFFSET ?")
                .params(all).query(mapper).list(), total, page, size);
    }
}
