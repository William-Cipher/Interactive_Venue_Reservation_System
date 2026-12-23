package com.civrs.common.util;

import com.civrs.common.exception.BizException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;


public final class TimeUtil {
    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private TimeUtil() {}
    public static LocalDateTime now() { return LocalDateTime.now(ZONE); }
    public static String date(LocalDate d) { return d == null ? null : d.format(DATE); }
    public static String time(LocalTime t) { return t == null ? null : t.format(TIME); }
    public static String iso(LocalDateTime dt) { return dt == null ? null : dt.atZone(ZONE).format(DT); }
    public static LocalDateTime nowIsoLocal() { return now(); }
    public static String nowIso() { return iso(now()); }
    public static LocalDateTime parseOffsetDateTime(String value) {
        try {
            return OffsetDateTime.parse(value).atZoneSameInstant(ZONE).toLocalDateTime();
        } catch (Exception e) {
            throw BizException.badRequest("BAD_REQUEST", "时间必须带时区偏移，如 2026-12-24T08:00:00+08:00");
        }
    }
}

