package com.civrs.common.util;

import com.civrs.common.exception.BizException;
import com.civrs.common.exception.FieldErrorItem;
import java.util.List;


public final class Ids {
    private Ids() {}
    public static long parse(String id, String field) {
        try {
            long value = Long.parseLong(id);
            if (value <= 0) throw new NumberFormatException();
            return value;
        } catch (Exception e) {
            throw new BizException(400, "VALIDATION_FAILED", field + " 必须是正整数 ID 字符串",
                    List.of(new FieldErrorItem(field, "必须为正整数 ID")));
        }
    }
}

