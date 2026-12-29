package com.civrs.modules.ext.pairing;

import com.civrs.common.exception.BizException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

/** 拼场纯规则：参数校验、原预约是否可拼场、展示状态推导（无 Spring 依赖，便于单测）。 */
public final class PairingRules {
    private PairingRules() {}

    public static final Set<String> SKILL_LEVELS = Set.of("ANY", "BEGINNER", "INTERMEDIATE", "ADVANCED");
    public static final Set<String> ACTIVE_RESERVATION_STATUS = Set.of("PENDING", "APPROVED");

    public static void validateParams(Integer currentPeople, Integer neededPeople, String skillLevel, String description, int venueCapacity) {
        if (currentPeople == null || neededPeople == null || currentPeople < 1 || neededPeople < 1) {
            throw BizException.badRequest("VALIDATION_FAILED", "当前人数和需要人数必须大于等于 1");
        }
        if (neededPeople > 20) {
            throw BizException.conflict("PAIRING_NUMBERS_INVALID", "单次招募人数最多 20 人");
        }
        if (venueCapacity > 0 && (long) currentPeople + neededPeople > venueCapacity) {
            throw BizException.conflict("PAIRING_NUMBERS_INVALID", "当前人数与需要人数之和不能超过场地容量 " + venueCapacity);
        }
        if (skillLevel != null && !SKILL_LEVELS.contains(skillLevel)) {
            throw BizException.badRequest("VALIDATION_FAILED", "skillLevel 仅支持 ANY / BEGINNER / INTERMEDIATE / ADVANCED");
        }
        if (description != null && description.trim().length() > 200) {
            throw BizException.badRequest("VALIDATION_FAILED", "拼场描述不能超过 200 字");
        }
    }

    public static String normalizeSkill(String skillLevel) {
        return skillLevel == null || skillLevel.isBlank() ? "ANY" : skillLevel.trim();
    }

    public static boolean isActiveReservation(String status, LocalDate bookingDate, LocalTime startTime, LocalDateTime now) {
        if (status == null || !ACTIVE_RESERVATION_STATUS.contains(status)) return false;
        if (bookingDate == null || startTime == null) return false;
        return LocalDateTime.of(bookingDate, startTime).isAfter(now);
    }

    /** 计算对外展示状态：手动关闭/取消优先，其次人满为 FULL，否则 OPEN。 */
    public static String effectiveStatus(String dbStatus, int remainingPeople) {
        if ("CLOSED".equals(dbStatus) || "CANCELLED".equals(dbStatus)) return dbStatus;
        return remainingPeople <= 0 ? "FULL" : "OPEN";
    }

    /** 脱敏展示发起人姓名（与公开评价的作者脱敏口径一致）。 */
    public static String displayOrganizerName(String name) {
        if (name == null || name.isBlank()) return "校园用户";
        return name.length() <= 1 ? name : name.substring(0, 1) + "*";
    }
}
