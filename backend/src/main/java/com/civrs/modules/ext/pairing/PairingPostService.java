package com.civrs.modules.ext.pairing;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.civrs.common.exception.BizException;
import com.civrs.common.util.Ids;
import com.civrs.common.util.TimeUtil;
import com.civrs.modules.core.api.ReservationQueryFacade;
import com.civrs.modules.core.api.ReservationSnapshot;
import com.civrs.modules.ext.api.PairingInput;
import com.civrs.modules.ext.api.PairingPostFacade;
import com.civrs.modules.ext.api.PairingQueryFacade;
import com.civrs.modules.ext.pairing.PairingDtos.PairingCardVO;
import com.civrs.modules.ext.pairing.PairingDtos.PairingCreateRequest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PairingPostService implements PairingPostFacade, PairingQueryFacade {
    private final PairingPostMapper postMapper;
    private final PairingMemberMapper memberMapper;
    private final ReservationQueryFacade reservationQuery;

    public PairingPostService(PairingPostMapper postMapper, PairingMemberMapper memberMapper, ReservationQueryFacade reservationQuery) {
        this.postMapper = postMapper; this.memberMapper = memberMapper; this.reservationQuery = reservationQuery;
    }

    @Override
    public Map<Long, Long> countOpenBySlotIds(Collection<Long> slotIds) {
        if (slotIds == null || slotIds.isEmpty()) return Map.of();
        List<Long> ids = slotIds.stream().filter(Objects::nonNull).distinct().limit(500).toList();
        if (ids.isEmpty()) return Map.of();
        List<PairingPost> rows = postMapper.selectList(new LambdaQueryWrapper<PairingPost>()
                .in(PairingPost::getSlotId, ids).eq(PairingPost::getStatus, "OPEN"));
        Map<Long, Long> counts = rows.stream().collect(Collectors.groupingBy(PairingPost::getSlotId, Collectors.counting()));
        Map<Long, Long> out = new HashMap<>();
        for (Long id : ids) out.put(id, counts.getOrDefault(id, 0L));
        return out;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public long createForReservation(long organizerId, long reservationId, long venueId, long slotId,
                                     LocalDate bookingDate, int venueCapacity, PairingInput input) {
        if (input == null) throw BizException.badRequest("VALIDATION_FAILED", "拼场参数不能为空");
        PairingRules.validateParams(input.currentPeople(), input.neededPeople(), input.skillLevel(), input.description(), venueCapacity);
        long existed = postMapper.selectCount(new LambdaQueryWrapper<PairingPost>().eq(PairingPost::getReservationId, reservationId));
        if (existed > 0) throw BizException.conflict("PAIRING_ALREADY_EXISTS", "该预约已发布过拼场招募");
        PairingPost p = new PairingPost();
        LocalDateTime now = TimeUtil.now();
        p.setReservationId(reservationId); p.setVenueId(venueId); p.setSlotId(slotId); p.setBookingDate(bookingDate);
        p.setOrganizerId(organizerId); p.setCurrentPeople(input.currentPeople()); p.setNeededPeople(input.neededPeople());
        p.setJoinedPeople(0); p.setSkillLevel(PairingRules.normalizeSkill(input.skillLevel()));
        String desc = input.description() == null || input.description().isBlank() ? null : input.description().trim();
        p.setDescription(desc); p.setStatus("OPEN"); p.setVersion(0); p.setCreatedAt(now); p.setUpdatedAt(now);
        try {
            postMapper.insert(p);
        } catch (DuplicateKeyException e) {
            throw BizException.conflict("PAIRING_ALREADY_EXISTS", "该预约已发布过拼场招募");
        }
        return p.getId();
    }

    public PairingCardVO createStandalone(long userId, PairingCreateRequest req) {
        long rid = Ids.parse(req.reservationId(), "reservationId");
        ReservationSnapshot s = reservationQuery.findSnapshot(rid).orElseThrow(() -> BizException.notFound("RESOURCE_NOT_FOUND", "预约不存在"));
        if (!s.userId().equals(userId)) throw BizException.notFound("RESOURCE_NOT_FOUND", "预约不存在");
        if (!PairingRules.isActiveReservation(s.status(), s.bookingDate(), s.startTime(), TimeUtil.now())) {
            throw BizException.conflict("RESERVATION_STATE_INVALID", "只有未开始且待审核或已通过的预约可以发起拼场");
        }
        PairingInput input = req.toInput();
        long id = createForReservation(userId, rid, s.venueId(), s.slotId(), s.bookingDate(), s.capacity(), input);
        return toVO(mustPost(id), userId);
    }

    public List<PairingCardVO> listForVenue(long viewerId, long venueId, LocalDate bookingDate, Long slotId) {
        LocalDate d = bookingDate == null ? LocalDate.now(TimeUtil.ZONE) : bookingDate;
        LambdaQueryWrapper<PairingPost> qw = new LambdaQueryWrapper<PairingPost>()
                .eq(PairingPost::getVenueId, venueId).eq(PairingPost::getBookingDate, d)
                .eq(slotId != null, PairingPost::getSlotId, slotId)
                .in(PairingPost::getStatus, List.of("OPEN", "FULL", "CLOSED"));
        List<PairingPost> posts = postMapper.selectList(qw);
        if (posts.isEmpty()) return List.of();
        Map<Long, ReservationSnapshot> snaps = snapshots(posts);
        LocalDateTime now = TimeUtil.now();
        List<PairingPost> active = posts.stream().filter(p -> {
            ReservationSnapshot s = snaps.get(p.getReservationId());
            return s != null && PairingRules.isActiveReservation(s.status(), s.bookingDate(), s.startTime(), now);
        }).toList();
        return toVOs(active, viewerId).stream()
                .sorted(Comparator.comparing(PairingCardVO::startTime, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(v -> Long.parseLong(v.id())))
                .toList();
    }

    public List<PairingCardVO> myList(long userId) {
        List<PairingMember> memberships = memberMapper.selectList(new LambdaQueryWrapper<PairingMember>()
                .eq(PairingMember::getUserId, userId).eq(PairingMember::getStatus, "JOINED"));
        Map<Long, PairingPost> map = new LinkedHashMap<>();
        List<PairingPost> own = postMapper.selectList(new LambdaQueryWrapper<PairingPost>()
                .eq(PairingPost::getOrganizerId, userId).orderByDesc(PairingPost::getCreatedAt).last("LIMIT 100"));
        for (PairingPost p : own) map.put(p.getId(), p);
        Set<Long> otherIds = memberships.stream().map(PairingMember::getPostId).filter(pid -> !map.containsKey(pid)).collect(Collectors.toSet());
        if (!otherIds.isEmpty()) {
            for (PairingPost p : postMapper.selectBatchIds(otherIds)) map.put(p.getId(), p);
        }
        List<PairingPost> merged = map.values().stream()
                .sorted(Comparator.comparing(PairingPost::getId, Comparator.reverseOrder()))
                .limit(100).toList();
        return toVOs(merged, userId);
    }

    @Transactional
    public PairingCardVO join(long userId, long postId, Integer peopleCount) {
        if (peopleCount == null || peopleCount < 1) throw BizException.badRequest("VALIDATION_FAILED", "加入人数必须大于等于 1");
        PairingPost p = postMapper.selectForUpdate(postId);
        if (p == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "拼场不存在");
        ReservationSnapshot s = reservationQuery.findSnapshot(p.getReservationId()).orElse(null);
        if (s == null || !PairingRules.isActiveReservation(s.status(), s.bookingDate(), s.startTime(), TimeUtil.now())) {
            throw BizException.conflict("PAIRING_NOT_OPEN", "发起人预约已失效或已开始，拼场不可加入");
        }
        if ("CLOSED".equals(p.getStatus()) || "CANCELLED".equals(p.getStatus())) {
            throw BizException.conflict("PAIRING_NOT_OPEN", "该拼场已结束招募或已取消");
        }
        if (p.getOrganizerId().equals(userId)) throw BizException.conflict("PAIRING_SELF_JOIN", "发起人无需加入自己的拼场");
        long already = memberMapper.selectCount(new LambdaQueryWrapper<PairingMember>()
                .eq(PairingMember::getPostId, postId).eq(PairingMember::getUserId, userId).eq(PairingMember::getStatus, "JOINED"));
        if (already > 0) throw BizException.conflict("PAIRING_ALREADY_JOINED", "你已经加入了该拼场，请勿重复报名");
        int remaining = Math.max(0, p.getNeededPeople() - p.getJoinedPeople());
        if ("FULL".equals(p.getStatus()) || remaining < peopleCount) {
            throw BizException.conflict("PAIRING_FULL", "剩余招募名额不足（当前仅剩 " + remaining + " 人）");
        }
        LocalDateTime now = TimeUtil.now();
        int newJoined = p.getJoinedPeople() + peopleCount;
        String newStatus = newJoined >= p.getNeededPeople() ? "FULL" : "OPEN";
        UpdateWrapper<PairingPost> uw = new UpdateWrapper<>();
        uw.eq("id", postId).eq("version", p.getVersion())
          .set("joined_people", newJoined).set("status", newStatus)
          .set("version", p.getVersion() + 1).set("updated_at", now);
        if (postMapper.update(null, uw) != 1) throw BizException.conflict("VERSION_CONFLICT", "拼场信息已被他人更新，请刷新后重试");
        PairingMember m = new PairingMember();
        m.setPostId(postId); m.setUserId(userId); m.setPeopleCount(peopleCount); m.setStatus("JOINED");
        m.setCreatedAt(now); m.setUpdatedAt(now);
        try {
            memberMapper.insert(m);
        } catch (DuplicateKeyException e) {
            throw BizException.conflict("PAIRING_ALREADY_JOINED", "你已经加入了该拼场，请勿重复报名");
        }
        return toVO(postMapper.selectById(postId), userId);
    }

    @Transactional
    public PairingCardVO quit(long userId, long postId) {
        PairingPost p = postMapper.selectForUpdate(postId);
        if (p == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "拼场不存在");
        PairingMember m = memberMapper.selectOne(new LambdaQueryWrapper<PairingMember>()
                .eq(PairingMember::getPostId, postId).eq(PairingMember::getUserId, userId).eq(PairingMember::getStatus, "JOINED"));
        if (m == null) throw BizException.conflict("PAIRING_NOT_JOINED", "你尚未加入该拼场");
        LocalDateTime now = TimeUtil.now();
        int newJoined = Math.max(0, p.getJoinedPeople() - m.getPeopleCount());
        String newStatus = ("OPEN".equals(p.getStatus()) || "FULL".equals(p.getStatus()))
                ? (newJoined >= p.getNeededPeople() ? "FULL" : "OPEN") : p.getStatus();
        UpdateWrapper<PairingPost> uw = new UpdateWrapper<>();
        uw.eq("id", postId).set("joined_people", newJoined).set("status", newStatus)
          .set("version", p.getVersion() + 1).set("updated_at", now);
        postMapper.update(null, uw);
        UpdateWrapper<PairingMember> mw = new UpdateWrapper<>();
        mw.eq("id", m.getId()).eq("status", "JOINED").set("status", "QUIT").set("updated_at", now);
        memberMapper.update(null, mw);
        return toVO(postMapper.selectById(postId), userId);
    }

    @Transactional
    public PairingCardVO close(long operatorId, long postId) {
        PairingPost p = mustPost(postId);
        if (!p.getOrganizerId().equals(operatorId)) throw BizException.forbidden("FORBIDDEN", "只有拼场发起人可以结束招募");
        postMapper.closeOpenById(postId);
        return toVO(postMapper.selectById(postId), operatorId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void cancelByReservationId(long reservationId) {
        postMapper.cancelByReservationId(reservationId);
    }

    private PairingPost mustPost(long id) {
        PairingPost p = postMapper.selectById(id);
        if (p == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "拼场不存在");
        return p;
    }

    private Map<Long, ReservationSnapshot> snapshots(List<PairingPost> posts) {
        List<Long> rids = posts.stream().map(PairingPost::getReservationId).distinct().toList();
        return reservationQuery.findSnapshotsByIds(rids).stream().collect(Collectors.toMap(ReservationSnapshot::id, Function.identity()));
    }

    private List<PairingCardVO> toVOs(List<PairingPost> posts, long viewerId) {
        if (posts.isEmpty()) return List.of();
        Map<Long, ReservationSnapshot> snaps = snapshots(posts);
        Set<Long> postIds = posts.stream().map(PairingPost::getId).collect(Collectors.toSet());
        Set<Long> myJoinedIds = memberMapper.selectList(new LambdaQueryWrapper<PairingMember>()
                .in(PairingMember::getPostId, postIds).eq(PairingMember::getUserId, viewerId).eq(PairingMember::getStatus, "JOINED"))
                .stream().map(PairingMember::getPostId).collect(Collectors.toSet());
        return posts.stream().map(p -> buildVO(p, viewerId, snaps.get(p.getReservationId()), myJoinedIds.contains(p.getId()))).toList();
    }

    private PairingCardVO toVO(PairingPost p, long viewerId) {
        Map<Long, ReservationSnapshot> snaps = snapshots(List.of(p));
        long joined = memberMapper.selectCount(new LambdaQueryWrapper<PairingMember>()
                .eq(PairingMember::getPostId, p.getId()).eq(PairingMember::getUserId, viewerId).eq(PairingMember::getStatus, "JOINED"));
        return buildVO(p, viewerId, snaps.get(p.getReservationId()), joined > 0);
    }

    private PairingCardVO buildVO(PairingPost p, long viewerId, ReservationSnapshot s, boolean viewerJoined) {
        LocalDateTime now = TimeUtil.now();
        boolean reservationActive = s != null && PairingRules.isActiveReservation(s.status(), s.bookingDate(), s.startTime(), now);
        int remaining = Math.max(0, p.getNeededPeople() - p.getJoinedPeople());
        String status = !reservationActive && !"CLOSED".equals(p.getStatus()) && !"CANCELLED".equals(p.getStatus())
                ? "CANCELLED" : PairingRules.effectiveStatus(p.getStatus(), remaining);
        String myStatus = p.getOrganizerId().equals(viewerId) ? "ORGANIZER" : (viewerJoined ? "JOINED" : "NONE");
        return new PairingCardVO(
                String.valueOf(p.getId()), String.valueOf(p.getReservationId()), String.valueOf(p.getVenueId()),
                s == null ? "" : s.venueName(), String.valueOf(p.getSlotId()),
                TimeUtil.date(p.getBookingDate()),
                s == null ? null : TimeUtil.time(s.startTime()), s == null ? null : TimeUtil.time(s.endTime()),
                String.valueOf(p.getOrganizerId()), PairingRules.displayOrganizerName(s == null ? null : s.applicantName()),
                p.getCurrentPeople(), p.getNeededPeople(), p.getJoinedPeople(), remaining,
                p.getSkillLevel(), p.getDescription(), status, myStatus, p.getVersion(), TimeUtil.iso(p.getCreatedAt())
        );
    }
}
