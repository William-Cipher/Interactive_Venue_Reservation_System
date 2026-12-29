package com.civrs.modules.core.reservation;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.civrs.common.api.PageResult;
import com.civrs.common.event.EventMeta;
import com.civrs.common.cache.ReadCache;
import com.civrs.common.exception.BizException;
import com.civrs.common.exception.FieldErrorItem;
import com.civrs.common.util.HashUtil;
import com.civrs.common.util.Ids;
import com.civrs.common.util.PageRules;
import com.civrs.common.util.TimeUtil;
import com.civrs.modules.core.api.ReservationCommandFacade;
import com.civrs.modules.core.api.ReservationQueryFacade;
import com.civrs.modules.core.api.ReservationSnapshot;
import com.civrs.modules.core.api.VenueAccessFacade;
import com.civrs.modules.core.api.VenueScope;
import com.civrs.modules.core.event.*;
import com.civrs.modules.core.iam.UserAccount;
import com.civrs.modules.core.iam.UserAccountMapper;
import com.civrs.modules.core.slot.BookingRules;
import com.civrs.modules.core.slot.TimeSlot;
import com.civrs.modules.core.slot.TimeSlotMapper;
import com.civrs.modules.core.venue.Venue;
import com.civrs.modules.core.venue.VenueMapper;
import com.civrs.modules.ext.api.PairingPostFacade;
import com.civrs.modules.ext.api.ReviewQueryFacade;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;


@Service
public class ReservationService implements ReservationQueryFacade, ReservationCommandFacade {
    private final ReadCache cache;
    private final ReservationMapper reservationMapper;
    private final TimeSlotMapper slotMapper;
    private final VenueMapper venueMapper;
    private final UserAccountMapper userMapper;
    private final ApprovalLogMapper logMapper;
    private final VenueAccessFacade venueAccess;
    private final TransactionTemplate txTemplate;
    private final ApplicationEventPublisher publisher;
    private final ObjectProvider<ReviewQueryFacade> reviewFacadeProvider;
    private final ObjectProvider<PairingPostFacade> pairingFacadeProvider;

    public ReservationService(ReadCache cache, ReservationMapper reservationMapper, TimeSlotMapper slotMapper, VenueMapper venueMapper,
                              UserAccountMapper userMapper, ApprovalLogMapper logMapper, VenueAccessFacade venueAccess,
                              TransactionTemplate txTemplate, ApplicationEventPublisher publisher,
                              ObjectProvider<ReviewQueryFacade> reviewFacadeProvider,
                              ObjectProvider<PairingPostFacade> pairingFacadeProvider) {
        this.cache = cache;
        this.reservationMapper = reservationMapper; this.slotMapper = slotMapper; this.venueMapper = venueMapper;
        this.userMapper = userMapper; this.logMapper = logMapper; this.venueAccess = venueAccess;
        this.txTemplate = txTemplate; this.publisher = publisher; this.reviewFacadeProvider = reviewFacadeProvider;
        this.pairingFacadeProvider = pairingFacadeProvider;
    }

    @Override
    public Optional<ReservationSnapshot> findSnapshot(long reservationId) {
        Reservation r = reservationMapper.selectById(reservationId);
        return r == null ? Optional.empty() : Optional.of(toSnapshot(r, userMapper.selectById(r.getUserId()), venueCapacity(r.getVenueId())));
    }

    @Override
    public List<ReservationSnapshot> findSnapshotsByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        List<Reservation> rs = reservationMapper.selectBatchIds(ids.stream().distinct().limit(500).toList());
        Set<Long> uids = rs.stream().map(Reservation::getUserId).collect(Collectors.toSet());
        Set<Long> vids = rs.stream().map(Reservation::getVenueId).collect(Collectors.toSet());
        Map<Long, UserAccount> users = uids.isEmpty() ? Map.of() : userMapper.selectBatchIds(uids).stream().collect(Collectors.toMap(UserAccount::getId, Function.identity()));
        Map<Long, Venue> venues = vids.isEmpty() ? Map.of() : venueMapper.selectBatchIds(vids).stream().collect(Collectors.toMap(Venue::getId, Function.identity()));
        return rs.stream().map(r -> toSnapshot(r, users.get(r.getUserId()), venues.get(r.getVenueId()) == null ? 0 : venues.get(r.getVenueId()).getCapacity())).toList();
    }

    public ReservationDtos.ReservationDetail create(long userId, String idemKey, ReservationDtos.ReservationCreate req) {
        validateKey(idemKey);
        String cleanPurpose = req.purpose().trim();
        String canonical = req.venueId().trim() + "|" + req.slotId().trim() + "|" + req.bookingDate() + "|" + cleanPurpose + "|" + req.peopleCount();
        String hash = HashUtil.sha256(canonical);
        Reservation existed = findByKey(userId, idemKey);
        if (existed != null) return replayOrReject(existed, hash);
        try {
            return txTemplate.execute(st -> doCreate(userId, idemKey, req, cleanPurpose, hash));
        } catch (DuplicateKeyException e) {
            Reservation ex = findByKey(userId, idemKey);
            if (ex != null) return replayOrReject(ex, hash);
            throw BizException.conflict("DUPLICATE_ACTIVE_RESERVATION", "你在该时段已有待审核或已通过的预约");
        }
    }

    /**
     * 候补递补专用：复用与普通预约相同的占名额、状态机和幂等规则，但允许内部生成非 UUID 的确定性幂等键。
     * 调用方（WaitlistService）已经按 venue -> slot 的顺序持有时段行锁；这里再次加锁可重入并保证单独调用也安全。
     */
    @Transactional(noRollbackFor = BizException.class)
    public ReservationSnapshot promoteFromWaitlist(long userId, long slotId, int peopleCount, String purpose, String idempotencyKey) {
        Reservation existed = findByKey(userId, idempotencyKey);
        if (existed != null) return toSnapshot(existed, userMapper.selectById(userId), venueCapacity(existed.getVenueId()));
        if (!"ACTIVE".equals(userMapper.statusForBooking(userId))) {
            throw BizException.forbidden("ACCOUNT_DISABLED", "账号已被禁用");
        }
        TimeSlot slot = slotMapper.selectForUpdate(slotId);
        if (slot == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "时段不存在");
        Venue v = venueMapper.findForBooking(slot.getVenueId());
        if (v == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "场地不存在");
        LocalDateTime now = TimeUtil.now();
        long dup = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>().eq(Reservation::getUserId, userId)
                .eq(Reservation::getSlotId, slotId).eq(Reservation::getBookingDate, slot.getBookingDate())
                .in(Reservation::getStatus, List.of("PENDING", "APPROVED", "CHECKED_IN")));
        if (dup > 0) throw BizException.conflict("WAITLIST_ALREADY_BOOKED", "你已有该时段的有效预约，候补自动失效");
        int maxRule = Math.min(v.getMaxPeoplePerBooking(), v.getCapacity());
        if (peopleCount > maxRule) throw BizException.conflict("WAITLIST_INVALID_PEOPLE", "候补人数超过场地单次预约上限");
        BookingRules.assertBookable(v.getStatus(), slot.getStatus(), slot.getBookingDate(), slot.getStartTime(),
                slot.remaining(), peopleCount, v.getMaxAdvanceDays(), now);
        if (slotMapper.reserve(slotId, slot.getVenueId(), slot.getBookingDate(), peopleCount) != 1) {
            throw BizException.conflict("SLOT_UNAVAILABLE", "时段当前不可预约");
        }
        String cleanPurpose = purpose.trim();
        Reservation r = new Reservation();
        r.setUserId(userId); r.setVenueId(slot.getVenueId()); r.setSlotId(slotId); r.setBookingDate(slot.getBookingDate());
        r.setStartTime(slot.getStartTime()); r.setEndTime(slot.getEndTime()); r.setVenueName(v.getName()); r.setVenueLocation(v.getLocation());
        r.setExclusiveBooking(slot.getExclusiveBooking()); r.setPeopleCount(peopleCount); r.setPurpose(cleanPurpose); r.setStatus("PENDING");
        r.setIdempotencyKey(idempotencyKey);
        r.setRequestHash(HashUtil.sha256("waitlist|" + idempotencyKey + "|" + userId + "|" + slotId + "|" + peopleCount + "|" + cleanPurpose));
        r.setVersion(0); r.setCreatedAt(now); r.setUpdatedAt(now);
        reservationMapper.insert(r);
        writeLog(r.getId(), null, "PENDING", userId, "候补自动递补生成预约", now);
        return toSnapshot(r, userMapper.selectById(userId), v.getCapacity());
    }

    private ReservationDtos.ReservationDetail doCreate(long userId, String idemKey, ReservationDtos.ReservationCreate req, String cleanPurpose, String hash) {
        long venueId = Ids.parse(req.venueId(), "venueId");
        long slotId = Ids.parse(req.slotId(), "slotId");
        // Acquire current reads before the first snapshot. A retried request that
        // waited on the slot lock must see the winning order, even if it filled the slot.
        if (!"ACTIVE".equals(userMapper.statusForBooking(userId))) {
            throw BizException.forbidden("ACCOUNT_DISABLED", "账号已被禁用");
        }
        Venue v = venueMapper.findForBooking(venueId);
        if (v == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "场地不存在");
        TimeSlot slot = slotMapper.selectForUpdate(slotId);
        if (slot == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "时段不存在");
        if (!slot.getVenueId().equals(venueId) || !slot.getBookingDate().equals(req.bookingDate())) throw BizException.conflict("SLOT_TIME_INVALID", "时段与场地或预约日期不匹配");
        Reservation replay = findByKey(userId, idemKey);
        if (replay != null) return replayOrReject(replay, hash);
        long dup = reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>().eq(Reservation::getUserId, userId)
                .eq(Reservation::getSlotId, slotId).eq(Reservation::getBookingDate, req.bookingDate()).in(Reservation::getStatus, List.of("PENDING", "APPROVED", "CHECKED_IN")));
        if (dup > 0) throw BizException.conflict("DUPLICATE_ACTIVE_RESERVATION", "你在该时段已有有效预约");
        int remaining = slot.remaining();
        LocalDateTime now = TimeUtil.now();
        BookingRules.assertBookable(v.getStatus(), slot.getStatus(), slot.getBookingDate(), slot.getStartTime(), remaining, req.peopleCount(), v.getMaxAdvanceDays(), now);
        int maxRule = Math.min(v.getMaxPeoplePerBooking(), v.getCapacity());
        if (req.peopleCount() > maxRule) throw BizException.conflict("SLOT_FULL", "单次预约人数超过上限 " + maxRule);
        if (slotMapper.reserve(slotId, venueId, req.bookingDate(), req.peopleCount()) != 1) {
            throw BizException.conflict("SLOT_UNAVAILABLE", "时段当前不可预约");
        }
        Reservation r = new Reservation();
        r.setUserId(userId); r.setVenueId(venueId); r.setSlotId(slotId); r.setBookingDate(req.bookingDate());
        r.setStartTime(slot.getStartTime()); r.setEndTime(slot.getEndTime()); r.setVenueName(v.getName()); r.setVenueLocation(v.getLocation());
        r.setExclusiveBooking(slot.getExclusiveBooking());
        r.setPeopleCount(req.peopleCount()); r.setPurpose(cleanPurpose); r.setStatus("PENDING");
        r.setIdempotencyKey(idemKey); r.setRequestHash(hash); r.setVersion(0); r.setCreatedAt(now); r.setUpdatedAt(now);
        reservationMapper.insert(r);
        writeLog(r.getId(), null, "PENDING", userId, "用户提交预约", now);
        if (req.pairing() != null) {
            PairingPostFacade pairingFacade = pairingFacadeProvider.getIfAvailable();
            if (pairingFacade == null) throw BizException.badRequest("PAIRING_UNAVAILABLE", "拼场功能暂不可用，请稍后再试");
            pairingFacade.createForReservation(userId, r.getId(), venueId, slotId, req.bookingDate(), v.getCapacity(), req.pairing());
        }
        return toDetailFor(r, userId, true);
    }

    public PageResult<ReservationDtos.ReservationSummary> myList(long userId, String status, long page, long pageSize) {
        PageRules.check(page, pageSize);
        LambdaQueryWrapper<Reservation> qw = new LambdaQueryWrapper<>();
        qw.eq(Reservation::getUserId, userId).eq(status != null && !status.isBlank(), Reservation::getStatus, status).orderByDesc(Reservation::getCreatedAt, Reservation::getId);
        var p = reservationMapper.selectPage(new Page<>(page, pageSize), qw);
        return PageResult.of(p.getRecords().stream().map(ReservationDtos.ReservationSummary::from).toList(), page, pageSize, p.getTotal());
    }

    public ReservationDtos.ReservationDetail userDetail(long userId, long id) {
        Reservation r = must(id);
        boolean owner = r.getUserId().equals(userId);
        if (!owner) {
            VenueScope scope = venueAccess.scopeOf(userId);
            if (!scope.all() && !scope.venueIds().contains(r.getVenueId())) throw BizException.notFound("RESOURCE_NOT_FOUND", "预约不存在");
        }
        return toDetailFor(r, userId, owner);
    }

    public PageResult<ReservationDtos.ReservationAdminSummary> adminList(long operatorId, String status, Long venueId, Long userId, LocalDate bookingDate, String keyword, long page, long pageSize) {
        PageRules.check(page, pageSize);
        VenueScope scope = venueAccess.scopeOf(operatorId);
        if (venueId != null && !scope.all() && !scope.venueIds().contains(venueId)) throw BizException.forbidden("VENUE_SCOPE_FORBIDDEN", "无权查看该场地预约");
        if (!scope.all() && scope.venueIds().isEmpty()) return PageResult.of(List.of(), page, pageSize, 0);
        LambdaQueryWrapper<Reservation> qw = new LambdaQueryWrapper<>();
        qw.in(!scope.all(), Reservation::getVenueId, scope.venueIds());
        qw.eq(status != null && !status.isBlank(), Reservation::getStatus, status);
        qw.eq(venueId != null, Reservation::getVenueId, venueId);
        qw.eq(userId != null, Reservation::getUserId, userId);
        qw.eq(bookingDate != null, Reservation::getBookingDate, bookingDate);
        if (keyword != null && !keyword.isBlank()) qw.and(w -> w.like(Reservation::getVenueName, keyword).or().like(Reservation::getPurpose, keyword));
        qw.orderByDesc(Reservation::getCreatedAt, Reservation::getId);
        var p = reservationMapper.selectPage(new Page<>(page, pageSize), qw);
        List<Long> uids = p.getRecords().stream().map(Reservation::getUserId).distinct().toList();
        Map<Long, UserAccount> users = uids.isEmpty() ? Map.of() : userMapper.selectBatchIds(uids).stream().collect(Collectors.toMap(UserAccount::getId, Function.identity()));
        List<ReservationDtos.ReservationAdminSummary> items = p.getRecords().stream().map(r -> ReservationDtos.ReservationAdminSummary.of(r, applicant(users.get(r.getUserId()), r.getUserId()))).toList();
        return PageResult.of(items, page, pageSize, p.getTotal());
    }

    public ReservationDtos.ReservationAdminDetail adminDetail(long operatorId, long id) {
        Reservation r = must(id);
        venueAccess.assertCanManage(operatorId, r.getVenueId());
        return toAdminDetail(r);
    }

    @Transactional
    public ReservationDtos.ReservationAdminDetail approve(long operatorId, long id, ReservationDtos.ApproveRequest req) {
        Reservation r = mustAdminEditable(operatorId, id, req.version());
        if (r.getUserId().equals(operatorId)) throw BizException.forbidden("FORBIDDEN", "不能审核自己的预约");
        if (!"PENDING".equals(r.getStatus())) throw stateInvalid();
        LocalDateTime now = TimeUtil.now();
        if (!LocalDateTime.of(r.getBookingDate(), r.getStartTime()).isAfter(now)) throw BizException.conflict("RESERVATION_STATE_INVALID", "时段已开始，不能审核通过");
        UpdateWrapper<Reservation> uw = new UpdateWrapper<>();
        uw.eq("id", id).eq("version", req.version()).eq("status", "PENDING")
          .set("status", "APPROVED").set("operator_id", operatorId).set("reviewed_at", now).set("version", r.getVersion() + 1).set("updated_at", now);
        if (reservationMapper.update(null, uw) != 1) throw versionConflict();
        writeLog(id, "PENDING", "APPROVED", operatorId, req.comment(), now);
        publisher.publishEvent(new ReservationApprovedEvent(EventMeta.now(), id, r.getUserId(), r.getVenueId(), operatorId));
        return toAdminDetail(must(id));
    }

    @Transactional
    public ReservationDtos.ReservationAdminDetail reject(long operatorId, long id, ReservationDtos.CancelReasonRequest req) {
        Reservation r = mustAdminEditable(operatorId, id, req.version());
        if (!"PENDING".equals(r.getStatus())) throw stateInvalid();
        if (r.getUserId().equals(operatorId)) throw BizException.forbidden("FORBIDDEN", "不能审核自己的预约");
        transitionWithRelease(r, "REJECTED", "reject_reason", req.reason(), operatorId, TimeUtil.now());
        writeLog(id, "PENDING", "REJECTED", operatorId, req.reason(), TimeUtil.now());
        publisher.publishEvent(new ReservationRejectedEvent(EventMeta.now(), id, r.getUserId(), r.getVenueId(), req.reason()));
        return toAdminDetail(must(id));
    }

    @Transactional
    public ReservationDtos.ReservationAdminDetail forceCancel(long operatorId, long id, ReservationDtos.CancelReasonRequest req) {
        Reservation r = mustAdminEditable(operatorId, id, req.version());
        if (r.getUserId().equals(operatorId)) throw BizException.forbidden("FORBIDDEN", "请通过个人预约取消");
        if (!"PENDING".equals(r.getStatus()) && !"APPROVED".equals(r.getStatus())) throw stateInvalid();
        LocalDateTime now = TimeUtil.now();
        if (!LocalDateTime.of(r.getBookingDate(), r.getEndTime()).isAfter(now)) throw BizException.conflict("RESERVATION_STATE_INVALID", "时段已结束，不能取消");
        transitionWithRelease(r, "CANCELLED", "cancel_reason", req.reason(), operatorId, now);
        writeLog(id, r.getStatus(), "CANCELLED", operatorId, req.reason(), now);
        publisher.publishEvent(new ReservationCancelledEvent(EventMeta.now(), id, r.getUserId(), r.getVenueId(), operatorId, req.reason()));
        return toAdminDetail(must(id));
    }

    @Transactional
    public ReservationDtos.ReservationDetail cancelByUser(long userId, long id, ReservationDtos.CancelRequest req) {
        Reservation r = must(id);
        if (!r.getUserId().equals(userId)) throw BizException.notFound("RESOURCE_NOT_FOUND", "预约不存在");
        if (req.version() != null && !req.version().equals(r.getVersion())) throw versionConflict();
        if (req.version() == null) throw BizException.badRequest("VALIDATION_FAILED", "version 必填");
        int cancelBefore = loadCancelBefore(r.getVenueId());
        BookingRules.assertUserCancellable(r.getStatus(), r.getBookingDate(), r.getStartTime(), cancelBefore, TimeUtil.now());
        transitionWithRelease(r, "CANCELLED", "cancel_reason", trimToNull(req.reason()), userId, TimeUtil.now());
        writeLog(id, r.getStatus(), "CANCELLED", userId, trimToNull(req.reason()), TimeUtil.now());
        publisher.publishEvent(new ReservationCancelledEvent(EventMeta.now(), id, r.getUserId(), r.getVenueId(), userId, trimToNull(req.reason())));
        return toDetailFor(must(id), userId, true);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public ReservationSnapshot markCheckedIn(long reservationId, long operatorId, long expectedVersion) {
        Reservation r = must(reservationId);
        if (!"APPROVED".equals(r.getStatus())) throw BizException.conflict("RESERVATION_STATE_INVALID", "只有已通过预约可以签到");
        if (r.getVersion() == null || r.getVersion() != (int) expectedVersion) throw versionConflict();
        LocalDateTime now = TimeUtil.now();
        if (!BookingRules.inCheckinWindow(r.getStatus(), r.getBookingDate(), r.getStartTime(), r.getEndTime(), now)) {
            throw BizException.conflict("CHECKIN_WINDOW_INVALID", "当前不在签到时间窗内（开始前 15 分钟至开始后 30 分钟，最晚至时段结束）");
        }
        UpdateWrapper<Reservation> uw = new UpdateWrapper<>();
        uw.eq("id", reservationId).eq("version", expectedVersion).eq("status", "APPROVED")
          .set("status", "CHECKED_IN").set("checked_in_at", now).set("version", r.getVersion() + 1).set("updated_at", now);
        if (reservationMapper.update(null, uw) != 1) throw versionConflict();
        writeLog(reservationId, "APPROVED", "CHECKED_IN", operatorId, r.getUserId().equals(operatorId) ? "用户自助签到" : "管理员确认签到", now);
        publisher.publishEvent(new ReservationCheckedInEvent(EventMeta.now(), reservationId, r.getUserId(), r.getVenueId(), operatorId));
        return findSnapshot(reservationId).orElseThrow();
    }

    @Transactional
    public void expireOne(long id) {
        Reservation r = reservationMapper.selectById(id);
        if (r == null) return;
        LocalDateTime now = TimeUtil.now();
        LocalDateTime startAt = LocalDateTime.of(r.getBookingDate(), r.getStartTime());
        LocalDateTime endAt = LocalDateTime.of(r.getBookingDate(), r.getEndTime());
        if ("PENDING".equals(r.getStatus()) && !startAt.isAfter(now)) {
            transitionWithRelease(r, "EXPIRED", null, null, null, now);
            writeLog(id, "PENDING", "EXPIRED", null, "超过审核截止时间自动过期", now);
            publisher.publishEvent(new ReservationExpiredEvent(EventMeta.now(), id, r.getUserId(), r.getVenueId(), "PENDING"));
        } else if ("APPROVED".equals(r.getStatus()) && BookingRules.checkinCloses(r.getBookingDate(), r.getStartTime(), r.getEndTime()).isBefore(now)) {
            transitionWithRelease(r, "EXPIRED", null, null, null, now);
            writeLog(id, "APPROVED", "EXPIRED", null, "超过签到截止时间自动过期", now);
            publisher.publishEvent(new ReservationExpiredEvent(EventMeta.now(), id, r.getUserId(), r.getVenueId(), "APPROVED"));
        } else if ("CHECKED_IN".equals(r.getStatus()) && !endAt.isAfter(now)) {
            UpdateWrapper<Reservation> uw = new UpdateWrapper<>();
            uw.eq("id", id).eq("status", "CHECKED_IN").eq("version", r.getVersion())
              .set("status", "COMPLETED").set("version", r.getVersion() + 1).set("updated_at", now);
            if (reservationMapper.update(null, uw) == 1) writeLog(id, "CHECKED_IN", "COMPLETED", null, "时段结束自动完成", now);
        }
    }

    public List<Long> expiryCandidates() { return reservationMapper.selectExpiryCandidates(TimeUtil.now()); }

    private void transitionWithRelease(Reservation r, String to, String reasonCol, String reasonVal, Long operatorId, LocalDateTime now) {
        UpdateWrapper<Reservation> uw = new UpdateWrapper<>();
        uw.eq("id", r.getId()).eq("version", r.getVersion()).in("status", List.of("PENDING", "APPROVED"))
          .set("status", to).set("operator_id", operatorId).set("cancelled_at", "CANCELLED".equals(to) ? now : null)
          .set("version", r.getVersion() + 1).set("updated_at", now);
        if ("REJECTED".equals(to)) uw.set("reviewed_at", now);
        if (reasonCol != null) uw.set(reasonCol, reasonVal);
        if (reservationMapper.update(null, uw) != 1) throw versionConflict();
        if (slotMapper.release(r.getSlotId(), r.getPeopleCount()) != 1) throw new IllegalStateException("时段名额释放异常，事务回滚");
    }

    private Reservation must(long id) { Reservation r = reservationMapper.selectById(id); if (r == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "预约不存在"); return r; }
    private Reservation mustAdminEditable(long operatorId, long id, Integer version) {
        Reservation r = must(id);
        venueAccess.assertCanManage(operatorId, r.getVenueId());
        if (!r.getVersion().equals(version)) throw versionConflict();
        return r;
    }
    private Reservation findByKey(long userId, String key) { return reservationMapper.selectOne(new LambdaQueryWrapper<Reservation>().eq(Reservation::getUserId, userId).eq(Reservation::getIdempotencyKey, key)); }
    private ReservationDtos.ReservationDetail replayOrReject(Reservation r, String hash) {
        if (!hash.equals(r.getRequestHash())) throw BizException.conflict("IDEMPOTENCY_KEY_REUSED", "同一 Idempotency-Key 不能用于不同预约参数");
        return toDetailFor(r, r.getUserId(), true);
    }
    private void validateKey(String key) {
        try { if (!UUID.fromString(key).toString().equalsIgnoreCase(key)) throw new IllegalArgumentException(); } catch (Exception e) { throw new BizException(400, "VALIDATION_FAILED", "Idempotency-Key 必须是 UUID", List.of(new FieldErrorItem("Idempotency-Key", "UUID 格式"))); }
    }
    private ReservationDtos.ReservationDetail toDetailFor(Reservation r, long viewerId, boolean includeOwnerActions) {
        List<String> actions = new ArrayList<>();
        if (includeOwnerActions && r.getUserId().equals(viewerId)) {
            if ("PENDING".equals(r.getStatus()) || "APPROVED".equals(r.getStatus())) {
                int cutoff = "PENDING".equals(r.getStatus()) ? 0 : loadCancelBefore(r.getVenueId());
                if (BookingRules.canUserCancel(r.getStatus(), r.getBookingDate(), r.getStartTime(), cutoff, TimeUtil.now())) {
                    actions.add("CANCEL");
                }
            }
            if ("APPROVED".equals(r.getStatus()) || "CHECKED_IN".equals(r.getStatus())) actions.add("VIEW_CHECKIN");
            if ("COMPLETED".equals(r.getStatus())) {
                ReviewQueryFacade rf = reviewFacadeProvider.getIfAvailable();
                if (rf == null || !rf.findReviewedReservationIds(List.of(r.getId())).contains(r.getId())) actions.add("CREATE_REVIEW");
            }
        }
        return ReservationDtos.ReservationDetail.of(r, actions);
    }
    private int loadCancelBefore(long venueId) { Venue v = venueMapper.selectById(venueId); return v == null ? 120 : v.getCancelBeforeMinutes(); }
    private ReservationDtos.ReservationAdminDetail toAdminDetail(Reservation r) {
        List<ApprovalLog> logs = logMapper.selectList(new LambdaQueryWrapper<ApprovalLog>().eq(ApprovalLog::getReservationId, r.getId()).orderByAsc(ApprovalLog::getCreatedAt).orderByAsc(ApprovalLog::getId));
        Set<Long> opIds = logs.stream().map(ApprovalLog::getOperatorId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (r.getOperatorId() != null) opIds.add(r.getOperatorId());
        Map<Long, String> names = opIds.isEmpty() ? Map.of() : userMapper.selectBatchIds(opIds).stream().collect(Collectors.toMap(UserAccount::getId, UserAccount::getName));
        List<ReservationDtos.ApprovalLogView> views = logs.stream().map(l -> new ReservationDtos.ApprovalLogView(l.getFromStatus(), l.getToStatus(),
                l.getOperatorId() == null ? null : String.valueOf(l.getOperatorId()), l.getOperatorId() == null ? "系统自动任务" : names.getOrDefault(l.getOperatorId(), "管理员"),
                l.getComment(), TimeUtil.iso(l.getCreatedAt()))).toList();
        return ReservationDtos.ReservationAdminDetail.of(r, List.of(), applicant(userMapper.selectById(r.getUserId()), r.getUserId()), views);
    }
    private ReservationDtos.Applicant applicant(UserAccount u, Long uid) {
        return new ReservationDtos.Applicant(String.valueOf(uid), u == null ? "未知用户" : u.getName(), u == null ? "" : u.getCampusId(), u == null ? "" : u.getAccount());
    }
    private Integer venueCapacity(long venueId) { Venue v = venueMapper.selectById(venueId); return v == null ? 0 : v.getCapacity(); }
    private ReservationSnapshot toSnapshot(Reservation r, UserAccount u, Integer capacity) {
        return new ReservationSnapshot(r.getId(), r.getUserId(), r.getVenueId(), r.getVenueName(), r.getVenueLocation(), r.getSlotId(),
                r.getBookingDate(), r.getStartTime(), r.getEndTime(), r.getPeopleCount(), r.getStatus(), r.getVersion(), r.getPurpose(),
                r.getCreatedAt(), r.getReviewedAt(), r.getCheckedInAt(),
                u == null ? "未知用户" : u.getName(), u == null ? "" : u.getCampusId(), u == null ? "" : u.getAccount(), capacity);
    }
    private void writeLog(Long rid, String from, String to, Long op, String comment, LocalDateTime now) {
        ApprovalLog l = new ApprovalLog(); l.setReservationId(rid); l.setFromStatus(from); l.setToStatus(to); l.setOperatorId(op); l.setComment(comment); l.setCreatedAt(now);
        logMapper.insert(l);
        if (from == null || List.of("EXPIRED", "CANCELLED", "REJECTED").contains(to)) {
            cache.invalidate(ReadCache.Group.POPULAR);
        }
    }
    private String trimToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }
    private BizException stateInvalid() { return BizException.conflict("RESERVATION_STATE_INVALID", "当前预约状态不允许该操作"); }
    private BizException versionConflict() { return BizException.conflict("VERSION_CONFLICT", "预约状态已被他人修改，请刷新后重试"); }
}
