package com.pfy.common;

import java.util.List;

public record PageResult<T>(List<T> items, long total, int page, int limit) {

    /** Clamp user-supplied paging to sane bounds. */
    public static int page(Integer p) {
        return p == null || p < 1 ? 1 : Math.min(p, 100_000);
    }

    public static int limit(Integer l, int def, int max) {
        return l == null || l < 1 ? def : Math.min(l, max);
    }
}
