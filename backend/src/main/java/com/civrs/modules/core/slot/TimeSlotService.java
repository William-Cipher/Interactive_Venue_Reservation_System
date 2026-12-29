package com.civrs.modules.core.slot;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.civrs.common.exception.BizException;
import com.civrs.common.util.Ids;
import com.civrs.common.util.TimeUtil;
import com.civrs.modules.core.api.VenueAccessFacade;
import com.civrs.modules.core.reservation.Reservation;
import com.civrs.modules.core.reservation.ReservationMapper;
import com.civrs.modules.core.venue.Venue;
import com.civrs.modules.core.venue.VenueDtos;
import com.civrs.modules.core.venue.VenueMapper;
import com.civrs.modules.core.waitlist.WaitlistService;
import com.civrs.modules.ext.api.PairingQueryFacade;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;


@Service
public class TimeSlotService {
    private final VenueMapper venueMapper;
    private final TimeSlotMapper slotMapper;
    private final ReservationMapper reservationMapper;
    private final VenueAccessFacade venueAccess;
    private final ObjectProvider<PairingQueryFacade> pairingFacadeProvider;
    private final ObjectProvider<WaitlistService> waitlistServiceProvider;

    public TimeSlotService(VenueMapper venueMapper, TimeSlotMapper slotMapper, ReservationMapper reservationMapper, VenueAccessFacade venueAccess,
                           ObjectProvider<PairingQueryFacade> pairingFacadeProvider, ObjectProvider<WaitlistService> waitlistServiceProvider) {
        this.venueMapper = venueMapper; this.slotMapper = slotMapper; this.reservationMapper = reservationMapper; this.venueAccess = venueAccess;
        this.pairingFacadeProvider = pairingFacadeProvider;
        this.waitlistServiceProvider = waitlistServiceProvider;
    }

    public VenueDtos.SlotDayView userDay(long venueId, LocalDate date) {
        return userDay(venueId, date, null);
    }

    public VenueDtos.SlotDayView userDay(long venueId, LocalDate date, Long viewerId) {
        Venue v = mustVenue(venueId);
        List<TimeSlot> slots = slotMapper.selectList(new LambdaQueryWrapper<TimeSlot>().eq(TimeSlot::getVenueId, venueId).eq(TimeSlot::getBookingDate, date).orderByAsc(TimeSlot::getStartTime));
        LocalDateTime now = TimeUtil.now();
        Map<Long, Long> pairingCounts = Map.of();
        PairingQueryFacade pairingFacade = pairingFacadeProvider.getIfAvailable();
        if (pairingFacade != null) pairingCounts = pairingFacade.countOpenBySlotIds(slots.stream().map(TimeSlot::getId).toList());
        Map<Long, Long> countsRef = pairingCounts;
        List<Long> slotIds = slots.stream().map(TimeSlot::getId).toList();
        Map<Long, Integer> waitingCounts = Map.of();
        Map<Long, WaitlistService.MyWaiting> myWaiting = Map.of();
        WaitlistService waitlistService = waitlistServiceProvider.getIfAvailable();
        if (waitlistService != null && !slotIds.isEmpty()) {
            waitingCounts = waitlistService.countWaitingBySlotIds(slotIds);
            if (viewerId != null) myWaiting = waitlistService.myWaiting(viewerId, slotIds);
        }
        Map<Long, Integer> waitingRef = waitingCounts;
        Map<Long, WaitlistService.MyWaiting> mineRef = myWaiting;
        List<VenueDtos.SlotAvailability> items = slots.stream().map(s -> {
            WaitlistService.MyWaiting mine = mineRef.get(s.getId());
            return toAvailability(v, s, now, countsRef.getOrDefault(s.getId(), 0L).intValue(),
                    waitingRef.getOrDefault(s.getId(), 0), mine == null ? null : mine.id(), mine == null ? null : mine.position());
        }).toList();
        return new VenueDtos.SlotDayView(TimeUtil.date(date), TimeUtil.nowIso(), items);
    }

    public List<VenueDtos.SlotAdminVO> listAdmin(long operatorId, long venueId, LocalDate startDate, LocalDate endDate) {
        mustVenue(venueId); venueAccess.assertCanManage(operatorId, venueId);
        checkRange(startDate, endDate);
        return slotMapper.selectList(new LambdaQueryWrapper<TimeSlot>().eq(TimeSlot::getVenueId, venueId)
                .between(TimeSlot::getBookingDate, startDate, endDate).orderByAsc(TimeSlot::getBookingDate).orderByAsc(TimeSlot::getStartTime))
                .stream().map(this::toAdmin).toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VenueDtos.SlotBatchResult batchCreate(long operatorId, VenueDtos.SlotBatchRequest req) {
        long venueId = Ids.parse(req.venueId(), "venueId");
        Venue v = venueMapper.lockById(venueId);
        if (v == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "场地不存在");
        venueAccess.assertCanManage(operatorId, venueId);
        checkRange(req.startDate(), req.endDate());
        if (req.endDate().isBefore(LocalDate.now(TimeUtil.ZONE))) throw BizException.badRequest("VALIDATION_FAILED", "不能为过去日期批量创建时段");
        if (req.windows().size() > 12) throw BizException.badRequest("VALIDATION_FAILED", "每天最多批量创建 12 个时段窗口");
        Set<Integer> days = new HashSet<>(req.daysOfWeek());
        if (days.isEmpty()) throw BizException.badRequest("VALIDATION_FAILED", "daysOfWeek 不能为空");
        int created = 0, skipped = 0;
        LocalDateTime now = TimeUtil.now();
        for (LocalDate d = req.startDate(); !d.isAfter(req.endDate()); d = d.plusDays(1)) {
            if (!days.contains(d.getDayOfWeek().getValue())) continue;
            for (VenueDtos.WindowItem win : req.windows()) {
                LocalTime st = parseTime(win.startTime()), et = parseTime(win.endTime());
                validateWindow(v, d, st, et, win.capacity(), now);
                long exact = slotMapper.selectCount(new LambdaQueryWrapper<TimeSlot>().eq(TimeSlot::getVenueId, venueId)
                        .eq(TimeSlot::getBookingDate, d).eq(TimeSlot::getStartTime, st).eq(TimeSlot::getEndTime, et));
                if (exact > 0) { skipped++; continue; }
                if (slotMapper.countOverlaps(venueId, d, 0L, st, et) > 0) throw BizException.conflict("SLOT_OVERLAP", "日期 " + d + " 存在重叠时段 " + st + "-" + et);
                TimeSlot s = new TimeSlot();
                s.setVenueId(venueId); s.setBookingDate(d); s.setStartTime(st); s.setEndTime(et);
                s.setExclusiveBooking(!Boolean.FALSE.equals(win.exclusive()));
                s.setCapacity(win.capacity()); s.setReservedCount(0); s.setStatus("OPEN"); s.setVersion(0); s.setCreatedAt(now); s.setUpdatedAt(now);
                slotMapper.insert(s); created++;
            }
        }
        return new VenueDtos.SlotBatchResult(created, skipped);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VenueDtos.SlotAdminVO update(long operatorId, long slotId, VenueDtos.SlotUpdate req) {
        Venue venue = lockVenue(operatorId, slotId);
        TimeSlot cur = lockSlot(slotId, req.version());
        long venueId = venue.getId();
        LocalTime st = parseTime(req.startTime()), et = parseTime(req.endTime());
        LocalDateTime now = TimeUtil.now();
        LocalDateTime startAt = LocalDateTime.of(cur.getBookingDate(), cur.getStartTime());
        if (!startAt.isAfter(now)) throw BizException.conflict("SLOT_ALREADY_STARTED", "已开始的时段不允许修改");
        if (req.capacity() < cur.getReservedCount()) throw BizException.conflict("SLOT_CAPACITY_TOO_SMALL", "新容量不能小于已占用人数 " + cur.getReservedCount());
        if (cur.getReservedCount() > 0 && (!st.equals(cur.getStartTime()) || !et.equals(cur.getEndTime()))) {
            throw BizException.conflict("SLOT_HAS_ACTIVE_RESERVATIONS", "已有预约的时段不能改动起止时间");
        }
        validateWindow(venue, cur.getBookingDate(), st, et, req.capacity(), now);
        if (slotMapper.countOverlaps(venueId, cur.getBookingDate(), slotId, st, et) > 0) throw BizException.conflict("SLOT_OVERLAP", "与同一日期其他时段重叠");
        UpdateWrapper<TimeSlot> uw = new UpdateWrapper<>();
        uw.eq("id", slotId).eq("version", req.version()).set("start_time", st).set("end_time", et).set("capacity", req.capacity())
          .set("version", cur.getVersion() + 1).set("updated_at", now);
        if (slotMapper.update(null, uw) != 1) throw versionConflict();
        return toAdmin(slotMapper.selectById(slotId));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VenueDtos.SlotAdminVO changeStatus(long operatorId, long slotId, VenueDtos.SlotStatusPatch req) {
        lockVenue(operatorId, slotId);
        TimeSlot cur = lockSlot(slotId, req.version());
        if ("CLOSED".equals(req.status()) && reservationMapper.countActiveForSlot(slotId, TimeUtil.now()) > 0) {
            throw BizException.conflict("SLOT_HAS_ACTIVE_RESERVATIONS", "该时段存在待审核或已通过的预约，请先处理相关预约");
        }
        UpdateWrapper<TimeSlot> uw = new UpdateWrapper<>();
        uw.eq("id", slotId).eq("version", req.version()).set("status", req.status()).set("version", cur.getVersion() + 1).set("updated_at", TimeUtil.now());
        if (slotMapper.update(null, uw) != 1) throw versionConflict();
        return toAdmin(slotMapper.selectById(slotId));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(long operatorId, long id, int version) {
        lockVenue(operatorId, id);
        lockSlot(id, version);
        if (reservationMapper.exists(new LambdaQueryWrapper<Reservation>().eq(Reservation::getSlotId, id))) {
            throw BizException.conflict("SLOT_HAS_HISTORY", "时段已有预约记录，请改为关闭时段");
        }
        slotMapper.deleteById(id);
    }

    private Venue lockVenue(long operatorId, long slotId) {
        Venue v = slotMapper.lockParent(slotId);
        if (v == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "时段不存在");
        venueAccess.assertCanManage(operatorId, v.getId());
        return v;
    }

    private TimeSlot lockSlot(long id, int version) {
        TimeSlot slot = slotMapper.selectForUpdate(id);
        if (slot == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "时段不存在");
        if (slot.getVersion() != version) throw versionConflict();
        return slot;
    }

    private VenueDtos.SlotAvailability toAvailability(Venue v, TimeSlot s, LocalDateTime now, int openPairingCount,
                                                      int waitingCount, String myWaitlistId, Integer myWaitlistPosition) {
        int remaining = s.remaining();
        String status = BookingRules.slotDisplayStatus(v.getStatus(), s.getStatus(), s.getBookingDate(), s.getStartTime(), remaining, now, v.getMaxAdvanceDays());
        int maxBook = Math.max(0, Math.min(Math.min(remaining, v.getMaxPeoplePerBooking()), v.getCapacity()));
        return new VenueDtos.SlotAvailability(String.valueOf(s.getId()), TimeUtil.time(s.getStartTime()), TimeUtil.time(s.getEndTime()), s.getCapacity(), remaining, maxBook, status, s.getExclusiveBooking(), openPairingCount,
                waitingCount, myWaitlistId, myWaitlistPosition);
    }
    private VenueDtos.SlotAdminVO toAdmin(TimeSlot s) {
        return new VenueDtos.SlotAdminVO(String.valueOf(s.getId()), String.valueOf(s.getVenueId()), TimeUtil.date(s.getBookingDate()),
                TimeUtil.time(s.getStartTime()), TimeUtil.time(s.getEndTime()), s.getCapacity(), s.getReservedCount(),
                s.remaining(), s.getStatus(), s.getVersion(), s.getExclusiveBooking());
    }
    private void checkRange(LocalDate s, LocalDate e) {
        if (s == null || e == null || e.isBefore(s)) throw BizException.badRequest("VALIDATION_FAILED", "日期范围不合法");
        if (ChronoUnit.DAYS.between(s, e) + 1 > 31) throw BizException.badRequest("VALIDATION_FAILED", "单次查询/生成日期跨度不能超过 31 天");
    }
    private LocalTime parseTime(String s) {
        try { return LocalTime.parse(s); } catch (Exception e) { throw BizException.badRequest("VALIDATION_FAILED", "时间格式须为 HH:mm:ss"); }
    }
    private void validateWindow(Venue v, LocalDate date, LocalTime st, LocalTime et, int capacity, LocalDateTime now) {
        if (capacity > v.getCapacity()) throw BizException.badRequest("VALIDATION_FAILED", "时段容量不能超过场地容量");
        if (capacity < 1 || !st.isBefore(et)) throw BizException.badRequest("VALIDATION_FAILED", "时段结束时间必须晚于开始时间且容量大于 0");
        if (st.isBefore(v.getOpenTime()) || et.isAfter(v.getCloseTime())) throw BizException.badRequest("VALIDATION_FAILED", "时段须落在场地开放时间范围内");
        if (!LocalDateTime.of(date, st).isAfter(now)) throw BizException.conflict("SLOT_ALREADY_STARTED", "不能创建已开始的时段");
    }
    private Venue mustVenue(long id) { Venue v = venueMapper.selectById(id); if (v == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "场地不存在"); return v; }
    private BizException versionConflict() { return BizException.conflict("VERSION_CONFLICT", "时段已被他人修改，请刷新后重试"); }
}
