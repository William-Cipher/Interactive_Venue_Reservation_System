package com.civrs.modules.core.waitlist;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.civrs.common.event.EventMeta;
import com.civrs.common.exception.BizException;
import com.civrs.common.util.Ids;
import com.civrs.common.util.TimeUtil;
import com.civrs.modules.core.event.WaitlistPromotedEvent;
import com.civrs.modules.core.iam.UserAccountMapper;
import com.civrs.modules.core.reservation.Reservation;
import com.civrs.modules.core.reservation.ReservationMapper;
import com.civrs.modules.core.reservation.ReservationService;
import com.civrs.modules.core.slot.BookingRules;
import com.civrs.modules.core.slot.TimeSlot;
import com.civrs.modules.core.slot.TimeSlotMapper;
import com.civrs.modules.core.venue.Venue;
import com.civrs.modules.core.venue.VenueMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 候补队列：按时段独立排队，先到先得；名额释放时按顺位找“第一个能整单装下”的候补，
 * 自动生成一笔待审核预约并发送通知。候补不预留、不扣名额，只有递补成功才占名额。
 */
@Service
public class WaitlistService {
    private static final Logger log = LoggerFactory.getLogger(WaitlistService.class);

    public record MyWaiting(String id, int position) {}

    private final WaitlistEntryMapper waitlistMapper;
    private final TimeSlotMapper slotMapper;
    private final VenueMapper venueMapper;
    private final ReservationMapper reservationMapper;
    private final UserAccountMapper userMapper;
    private final ReservationService reservationService;
    private final ApplicationEventPublisher publisher;

    public WaitlistService(WaitlistEntryMapper waitlistMapper, TimeSlotMapper slotMapper, VenueMapper venueMapper,
                           ReservationMapper reservationMapper, UserAccountMapper userMapper,
                           ReservationService reservationService, ApplicationEventPublisher publisher) {
        this.waitlistMapper = waitlistMapper; this.slotMapper = slotMapper; this.venueMapper = venueMapper;
        this.reservationMapper = reservationMapper; this.userMapper = userMapper;
        this.reservationService = reservationService; this.publisher = publisher;
    }

    @Transactional
    public WaitlistDtos.WaitlistEntryVO join(long userId, WaitlistDtos.WaitlistJoinRequest req) {
        long slotId = Ids.parse(req.slotId(), "slotId");
        LocalDate date;
        try { date = LocalDate.parse(req.bookingDate()); }
        catch (Exception e) { throw BizException.badRequest("VALIDATION_FAILED", "bookingDate 格式必须是 YYYY-MM-DD"); }
        if (!"ACTIVE".equals(userMapper.statusForBooking(userId))) throw BizException.forbidden("ACCOUNT_DISABLED", "账号已被禁用");

        TimeSlot pre = slotMapper.selectById(slotId);
        if (pre == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "时段不存在");
        Venue venue = venueMapper.findForBooking(pre.getVenueId());
        if (venue == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "场地不存在");
        TimeSlot slot = slotMapper.selectForUpdate(slotId);
        if (slot == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "时段不存在");
        if (!slot.getVenueId().equals(venue.getId()) || !slot.getBookingDate().equals(date)) {
            throw BizException.conflict("SLOT_TIME_INVALID", "时段与场地或日期不匹配");
        }

        LocalDateTime now = TimeUtil.now();
        String display = BookingRules.slotDisplayStatus(venue.getStatus(), slot.getStatus(), slot.getBookingDate(),
                slot.getStartTime(), slot.remaining(), now, venue.getMaxAdvanceDays());
        if ("AVAILABLE".equals(display)) throw BizException.conflict("WAITLIST_NOT_FULL", "该时段还有名额，请直接预约");
        if (!"FULL".equals(display)) throw BizException.conflict("WAITLIST_UNAVAILABLE", "该时段已关闭、已开始或不在可预约时间内，无法候补");
        int maxRule = Math.min(venue.getMaxPeoplePerBooking(), venue.getCapacity());
        if (req.peopleCount() > maxRule) throw BizException.badRequest("VALIDATION_FAILED", "候补人数不能超过单次预约上限 " + maxRule);
        String purpose = req.purpose().trim();
        if (purpose.length() > 200) throw BizException.badRequest("VALIDATION_FAILED", "候补用途不能超过 200 字");

        long active = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getUserId, userId).eq(Reservation::getSlotId, slotId)
                .eq(Reservation::getBookingDate, date)
                .in(Reservation::getStatus, List.of("PENDING", "APPROVED", "CHECKED_IN")));
        if (active > 0) throw BizException.conflict("WAITLIST_ALREADY_BOOKED", "你已有该时段的有效预约，无需候补");

        WaitlistEntry existing = waitlistMapper.selectOne(new LambdaQueryWrapper<WaitlistEntry>()
                .eq(WaitlistEntry::getSlotId, slotId).eq(WaitlistEntry::getUserId, userId));
        WaitlistEntry entry;
        if (existing != null) {
            if (WaitlistRules.WAITING.equals(existing.getWaitlistStatus())) {
                throw BizException.conflict("WAITLIST_ALREADY_JOINED", "你已经在该时段的候补队列中");
            }
            // 重新排队：复用同一行，更新加入时间，排到队尾。
            entry = existing;
            entry.setVenueId(venue.getId()); entry.setBookingDate(slot.getBookingDate());
            entry.setStartTime(slot.getStartTime()); entry.setEndTime(slot.getEndTime());
            entry.setVenueName(venue.getName()); entry.setVenueLocation(venue.getLocation());
            entry.setPeopleCount(req.peopleCount()); entry.setPurpose(purpose);
            entry.setWaitlistStatus(WaitlistRules.WAITING); entry.setPromotionReservationId(null); entry.setStatusReason(null);
            entry.setCreatedAt(now); entry.setUpdatedAt(now);
            waitlistMapper.updateById(entry);
        } else {
            entry = new WaitlistEntry();
            entry.setUserId(userId); entry.setVenueId(venue.getId()); entry.setSlotId(slotId);
            entry.setBookingDate(slot.getBookingDate()); entry.setStartTime(slot.getStartTime()); entry.setEndTime(slot.getEndTime());
            entry.setVenueName(venue.getName()); entry.setVenueLocation(venue.getLocation());
            entry.setPeopleCount(req.peopleCount()); entry.setPurpose(purpose);
            entry.setWaitlistStatus(WaitlistRules.WAITING); entry.setCreatedAt(now); entry.setUpdatedAt(now);
            waitlistMapper.insert(entry);
        }
        return toVO(entry, queuePosition(slotId, entry.getId()), queueSize(slotId));
    }

    @Transactional
    public WaitlistDtos.WaitlistEntryVO cancel(long userId, long id) {
        WaitlistEntry entry = waitlistMapper.selectById(id);
        if (entry == null || !entry.getUserId().equals(userId)) throw BizException.notFound("RESOURCE_NOT_FOUND", "候补记录不存在");
        if (!WaitlistRules.WAITING.equals(entry.getWaitlistStatus())) {
            throw BizException.conflict("WAITLIST_NOT_WAITING", "该候补已不在排队中，无法取消");
        }
        LocalDateTime now = TimeUtil.now();
        if (!LocalDateTime.of(entry.getBookingDate(), entry.getStartTime()).isAfter(now)) {
            waitlistMapper.update(null, new UpdateWrapper<WaitlistEntry>().eq("id", id).eq("waitlist_status", WaitlistRules.WAITING)
                    .set("waitlist_status", WaitlistRules.EXPIRED).set("status_reason", "时段已开始，候补自动过期").set("updated_at", now));
            throw BizException.conflict("WAITLIST_EXPIRED", "该时段已开始，候补已失效");
        }
        int updated = waitlistMapper.update(null, new UpdateWrapper<WaitlistEntry>()
                .eq("id", id).eq("user_id", userId).eq("waitlist_status", WaitlistRules.WAITING)
                .set("waitlist_status", WaitlistRules.CANCELLED).set("status_reason", "用户取消候补").set("updated_at", now));
        if (updated != 1) throw BizException.conflict("WAITLIST_NOT_WAITING", "该候补已不在排队中，无法取消");
        WaitlistEntry fresh = waitlistMapper.selectById(id);
        return toVO(fresh, null, queueSize(fresh.getSlotId()));
    }

    public List<WaitlistDtos.WaitlistEntryVO> myList(long userId) {
        expireOverdue(null, userId);
        List<WaitlistEntry> entries = waitlistMapper.selectList(new LambdaQueryWrapper<WaitlistEntry>()
                .eq(WaitlistEntry::getUserId, userId).orderByDesc(WaitlistEntry::getCreatedAt).orderByDesc(WaitlistEntry::getId).last("LIMIT 100"));
        if (entries.isEmpty()) return List.of();
        Set<Long> slotIds = entries.stream().map(WaitlistEntry::getSlotId).collect(Collectors.toSet());
        Map<Long, List<WaitlistEntry>> queues = waitingQueues(slotIds);
        return entries.stream().map(e -> {
            List<WaitlistEntry> q = queues.getOrDefault(e.getSlotId(), List.of());
            Integer pos = WaitlistRules.WAITING.equals(e.getWaitlistStatus()) ? indexOf(q, e.getId()) : null;
            return toVO(e, pos, q.size());
        }).toList();
    }

    /** 供时段卡片展示：每个时段的候补人数，以及当前用户在该队列里的位置。 */
    public Map<Long, Integer> countWaitingBySlotIds(Collection<Long> slotIds) {
        if (slotIds == null || slotIds.isEmpty()) return Map.of();
        expireOverdue(slotIds, null);
        List<WaitlistEntry> rows = waitlistMapper.selectList(new LambdaQueryWrapper<WaitlistEntry>()
                .in(WaitlistEntry::getSlotId, slotIds).eq(WaitlistEntry::getWaitlistStatus, WaitlistRules.WAITING));
        Map<Long, Integer> result = new HashMap<>();
        for (WaitlistEntry e : rows) result.merge(e.getSlotId(), 1, Integer::sum);
        return result;
    }

    public Map<Long, MyWaiting> myWaiting(long userId, Collection<Long> slotIds) {
        if (slotIds == null || slotIds.isEmpty()) return Map.of();
        expireOverdue(slotIds, userId);
        List<WaitlistEntry> mine = waitlistMapper.selectList(new LambdaQueryWrapper<WaitlistEntry>()
                .eq(WaitlistEntry::getUserId, userId).eq(WaitlistEntry::getWaitlistStatus, WaitlistRules.WAITING)
                .in(WaitlistEntry::getSlotId, slotIds));
        if (mine.isEmpty()) return Map.of();
        Map<Long, List<WaitlistEntry>> queues = waitingQueues(mine.stream().map(WaitlistEntry::getSlotId).collect(Collectors.toSet()));
        Map<Long, MyWaiting> result = new HashMap<>();
        for (WaitlistEntry e : mine) {
            Integer pos = indexOf(queues.getOrDefault(e.getSlotId(), List.of()), e.getId());
            if (pos != null) result.put(e.getSlotId(), new MyWaiting(String.valueOf(e.getId()), pos));
        }
        return result;
    }

    /**
     * 名额释放后的递补入口：由预约取消 / 驳回 / 过期事件在事务提交后调用。
     * 整个扫描过程持有 venue(SHARE) -> time_slot(FOR UPDATE) -> 队列行(FOR UPDATE) 的锁，其他递补 / 加入请求会排队。
     *
     * @return 本次成功递补的人数
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int promoteForSlot(long slotId) {
        TimeSlot pre = slotMapper.selectById(slotId);
        if (pre == null) return 0;
        Venue venue = venueMapper.findForBooking(pre.getVenueId());
        if (venue == null) return 0;
        TimeSlot slot = slotMapper.selectForUpdate(slotId);
        if (slot == null) return 0;
        LocalDateTime now = TimeUtil.now();
        if (!LocalDateTime.of(slot.getBookingDate(), slot.getStartTime()).isAfter(now)) {
            expireSlot(slotId, now);
            return 0;
        }
        int promoted = 0;
        while (true) {
            slot = slotMapper.selectForUpdate(slotId);
            if (slot == null || !"OPEN".equals(slot.getStatus()) || !"OPEN".equals(venue.getStatus())) break;
            now = TimeUtil.now();
            if (!LocalDateTime.of(slot.getBookingDate(), slot.getStartTime()).isAfter(now)) {
                expireSlot(slotId, now);
                break;
            }
            int remaining = slot.remaining();
            if (remaining <= 0) break;
            List<WaitlistEntry> queue = waitlistMapper.selectWaitingForUpdate(slotId);
            if (queue.isEmpty()) break;
            List<Integer> needs = queue.stream().map(WaitlistEntry::getPeopleCount).toList();
            int idx = WaitlistRules.firstFittingIndex(needs, remaining);
            if (idx < 0) break;
            WaitlistEntry candidate = queue.get(idx);
            String key = "waitlist-" + candidate.getId();
            try {
                var snapshot = reservationService.promoteFromWaitlist(candidate.getUserId(), slotId,
                        candidate.getPeopleCount(), candidate.getPurpose(), key);
                int changed = waitlistMapper.update(null, new UpdateWrapper<WaitlistEntry>()
                        .eq("id", candidate.getId()).eq("waitlist_status", WaitlistRules.WAITING)
                        .set("waitlist_status", WaitlistRules.PROMOTED)
                        .set("promotion_reservation_id", snapshot.id()).set("status_reason", null).set("updated_at", now));
                if (changed != 1) throw new IllegalStateException("候补状态已被其他请求修改");
                publisher.publishEvent(new WaitlistPromotedEvent(EventMeta.now(), candidate.getId(), candidate.getUserId(), snapshot.id(), candidate.getVenueId()));
                promoted++;
            } catch (BizException e) {
                String code = e.getCode();
                if (List.of("ACCOUNT_DISABLED", "WAITLIST_ALREADY_BOOKED", "WAITLIST_INVALID_PEOPLE", "VALIDATION_FAILED").contains(code)) {
                    waitlistMapper.update(null, new UpdateWrapper<WaitlistEntry>()
                            .eq("id", candidate.getId()).eq("waitlist_status", WaitlistRules.WAITING)
                            .set("waitlist_status", WaitlistRules.CANCELLED)
                            .set("status_reason", truncate(e.getMessage())).set("updated_at", now));
                    log.info("Waitlist candidate {} skipped: {}", candidate.getId(), code);
                    continue;
                }
                log.info("Waitlist promotion stopped for slot {}: {}", slotId, code);
                break;
            }
        }
        return promoted;
    }

    private void expireOverdue(Collection<Long> slotIds, Long userId) {
        UpdateWrapper<WaitlistEntry> uw = new UpdateWrapper<WaitlistEntry>()
                .eq("waitlist_status", WaitlistRules.WAITING)
                .apply("TIMESTAMP(booking_date, start_time) <= NOW(3)")
                .set("waitlist_status", WaitlistRules.EXPIRED)
                .set("status_reason", "时段已开始，候补自动过期")
                .set("updated_at", TimeUtil.now());
        if (userId != null) uw.eq("user_id", userId);
        if (slotIds != null && !slotIds.isEmpty()) uw.in("slot_id", slotIds);
        if (slotIds != null && slotIds.isEmpty()) return;
        waitlistMapper.update(null, uw);
    }

    private void expireSlot(long slotId, LocalDateTime now) {
        waitlistMapper.update(null, new UpdateWrapper<WaitlistEntry>()
                .eq("slot_id", slotId).eq("waitlist_status", WaitlistRules.WAITING)
                .set("waitlist_status", WaitlistRules.EXPIRED)
                .set("status_reason", "时段已开始，候补自动过期").set("updated_at", now));
    }

    private Map<Long, List<WaitlistEntry>> waitingQueues(Collection<Long> slotIds) {
        if (slotIds.isEmpty()) return Map.of();
        List<WaitlistEntry> rows = waitlistMapper.selectList(new LambdaQueryWrapper<WaitlistEntry>()
                .in(WaitlistEntry::getSlotId, slotIds).eq(WaitlistEntry::getWaitlistStatus, WaitlistRules.WAITING)
                .orderByAsc(WaitlistEntry::getCreatedAt).orderByAsc(WaitlistEntry::getId));
        Map<Long, List<WaitlistEntry>> result = new LinkedHashMap<>();
        for (WaitlistEntry e : rows) result.computeIfAbsent(e.getSlotId(), k -> new ArrayList<>()).add(e);
        return result;
    }

    private Integer queuePosition(long slotId, Long entryId) {
        List<WaitlistEntry> q = waitingQueues(List.of(slotId)).getOrDefault(slotId, List.of());
        return indexOf(q, entryId);
    }

    private int queueSize(long slotId) {
        return waitingQueues(List.of(slotId)).getOrDefault(slotId, List.of()).size();
    }

    private static Integer indexOf(List<WaitlistEntry> queue, Long entryId) {
        for (int i = 0; i < queue.size(); i++) if (queue.get(i).getId().equals(entryId)) return i + 1;
        return null;
    }

    private static String truncate(String s) {
        if (s == null) return null;
        return s.length() <= 255 ? s : s.substring(0, 255);
    }

    private WaitlistDtos.WaitlistEntryVO toVO(WaitlistEntry e, Integer position, int waitingCount) {
        return new WaitlistDtos.WaitlistEntryVO(
                String.valueOf(e.getId()), String.valueOf(e.getVenueId()), e.getVenueName(), e.getVenueLocation(),
                String.valueOf(e.getSlotId()), TimeUtil.date(e.getBookingDate()), TimeUtil.time(e.getStartTime()), TimeUtil.time(e.getEndTime()),
                e.getPeopleCount(), e.getPurpose(), e.getWaitlistStatus(), position, waitingCount,
                e.getPromotionReservationId() == null ? null : String.valueOf(e.getPromotionReservationId()),
                e.getStatusReason(), TimeUtil.iso(e.getCreatedAt()), TimeUtil.iso(e.getUpdatedAt()));
    }
}
