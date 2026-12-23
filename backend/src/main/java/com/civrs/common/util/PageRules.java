package com.civrs.common.util;

import com.civrs.common.exception.BizException;


public final class PageRules {
    private PageRules() {}
    public static void check(long page, long pageSize) {
        if (page < 1) throw BizException.badRequest("VALIDATION_FAILED", "page 必须大于等于 1");
        if (pageSize < 1 || pageSize > 100) throw BizException.badRequest("VALIDATION_FAILED", "pageSize 须在 1-100 之间");
    }
}

