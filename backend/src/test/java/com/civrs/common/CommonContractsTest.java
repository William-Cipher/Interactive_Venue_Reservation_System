package com.civrs.common;

import com.civrs.common.api.ApiResponse;
import com.civrs.common.api.PageResult;
import com.civrs.common.exception.BizException;
import com.civrs.common.util.HashUtil;
import com.civrs.common.util.Ids;
import com.civrs.common.util.PageRules;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CommonContractsTest {
    @Test
    void envelopeUsesStringOkCodeAndStringErrorCode() {
        ApiResponse<String> ok = ApiResponse.ok("hello");
        assertEquals("OK", ok.getCode());
        assertEquals("hello", ok.getData());
        ApiResponse<Object> err = ApiResponse.error("SLOT_FULL", "名额不足", null);
        assertEquals("SLOT_FULL", err.getCode());
        assertNull(err.getData());
    }

    @Test
    void pageAndIdsAndHashArePredictable() {
        PageResult<Integer> p = PageResult.of(List.of(1, 2), 1, 10, 21);
        assertEquals(3, p.totalPages());
        assertEquals(123L, Ids.parse("123", "id"));
        assertThrows(BizException.class, () -> Ids.parse("abc", "id"));
        assertThrows(BizException.class, () -> PageRules.check(0, 10));
        assertEquals(64, HashUtil.sha256("a").length());
        assertEquals(HashUtil.sha256("same"), HashUtil.sha256("same"));
    }
}
