package com.civrs.modules.core.slot;

import com.civrs.common.exception.BizException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;


public final class BookingRules {
    private BookingRules() {}

    public static String slotDisplayStatus(String venueStatus, String slotStatus, LocalDate bookingDate,
                                           LocalTime startTime, int remaining, LocalDateTime now, int maxAdvanceDays) {
        if (!"OPEN".equals(venueStatus) || !"OPEN".equals(slotStatus)) return "CLOSED";
        LocalDateTime startAt = LocalDateTime.of(bookingDate, startTime);
        if (!startAt.isAfter(now) || bookingDate.isAfter(now.toLocalDate().plusDays(maxAdvanceDays))) return "BOOKING_CLOSED";
        return remaining <= 0 ? "FULL" : "AVAILABLE";
    }

    public static void assertBookable(String venueStatus, String slotStatus, LocalDate bookingDate, LocalTime startTime,
                                      int remaining, int peopleCount, int maxAdvanceDays, LocalDateTime now) {
        if (!"OPEN".equals(venueStatus) || !"OPEN".equals(slotStatus)) throw BizException.conflict("SLOT_UNAVAILABLE", "场地或时段当前不可预约");
        LocalDateTime startAt = LocalDateTime.of(bookingDate, startTime);
        if (!startAt.isAfter(now) || bookingDate.isBefore(now.toLocalDate()) || bookingDate.isAfter(now.toLocalDate().plusDays(maxAdvanceDays))) {
            throw BizException.conflict("BOOKING_WINDOW_CLOSED", "预约日期不在开放预订窗口内或时段已开始");
        }
        if (peopleCount < 1) throw BizException.badRequest("VALIDATION_FAILED", "预约人数必须大于 0");
        if (remaining < peopleCount) throw BizException.conflict("SLOT_FULL", "所选时段剩余名额不足");
    }

    public static void assertUserCancellable(String status, LocalDate bookingDate, LocalTime startTime, int cancelBeforeMinutes, LocalDateTime now) {
        if (!canUserCancel(status, bookingDate, startTime, cancelBeforeMinutes, now)) {
            throw BizException.conflict("RESERVATION_STATE_INVALID", "APPROVED".equals(status)
                    ? "已超过允许取消的时间" : "当前状态不可取消");
        }
    }

    public static boolean canUserCancel(String status, LocalDate date, LocalTime start, int cutoff, LocalDateTime now) {
        return "PENDING".equals(status) ||
                ("APPROVED".equals(status) && !now.isAfter(date.atTime(start).minusMinutes(cutoff)));
    }

    public static LocalDateTime checkinOpens(LocalDate date, LocalTime start) {
        return date.atTime(start).minusMinutes(15);
    }

    public static LocalDateTime checkinCloses(LocalDate date, LocalTime start, LocalTime end) {
        LocalDateTime cutoff = date.atTime(start).plusMinutes(30);
        LocalDateTime endAt = date.atTime(end);
        return cutoff.isAfter(endAt) ? endAt : cutoff;
    }

    public static boolean inCheckinWindow(String status, LocalDate date, LocalTime start, LocalTime end, LocalDateTime now) {
        return "APPROVED".equals(status) && !now.isBefore(checkinOpens(date, start))
                && !now.isAfter(checkinCloses(date, start, end));
    }
}
