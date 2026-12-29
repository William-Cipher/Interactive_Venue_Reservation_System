package com.civrs.modules.core.waitlist;

import com.civrs.modules.core.slot.BookingRules;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/** 候补的纯规则：先到先得、整单满足；不依赖数据库状态，方便单元测试。 */
public final class WaitlistRules {
    private WaitlistRules() {}

    public static final String WAITING = "WAITING";
    public static final String PROMOTED = "PROMOTED";
    public static final String CANCELLED = "CANCELLED";
    public static final String EXPIRED = "EXPIRED";

    public static boolean isFullAndJoinable(String venueStatus, String slotStatus, LocalDate bookingDate,
                                            LocalTime startTime, int remaining, LocalDateTime now, int maxAdvanceDays) {
        return "FULL".equals(BookingRules.slotDisplayStatus(venueStatus, slotStatus, bookingDate, startTime, remaining, now, maxAdvanceDays));
    }

    public static boolean fits(int remaining, Integer peopleCount) {
        return peopleCount != null && peopleCount > 0 && remaining >= peopleCount;
    }

    /**
     * 队列中第一个“需要人数不超过当前剩余量”的位置。排在前面但人数装不下的人保留 WAITING，不取消资格。
     */
    public static int firstFittingIndex(List<Integer> peopleCounts, int remaining) {
        for (int i = 0; i < peopleCounts.size(); i++) {
            if (fits(remaining, peopleCounts.get(i))) return i;
        }
        return -1;
    }

    public static String effectiveStatus(String storedStatus, LocalDate bookingDate, LocalTime startTime, LocalDateTime now) {
        if (WAITING.equals(storedStatus) && !LocalDateTime.of(bookingDate, startTime).isAfter(now)) return EXPIRED;
        return storedStatus;
    }
}
