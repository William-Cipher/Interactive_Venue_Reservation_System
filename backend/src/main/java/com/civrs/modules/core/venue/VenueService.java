package com.civrs.modules.core.venue;

import com.civrs.modules.core.venue.VenueDtos;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.civrs.common.api.PageResult;
import com.civrs.common.exception.BizException;
import com.civrs.common.util.Ids;
import com.civrs.common.util.PageRules;
import com.civrs.common.util.TimeUtil;
import com.civrs.modules.core.api.VenueAccessFacade;
import com.civrs.modules.core.api.VenueScope;
import com.civrs.modules.core.iam.UserAccount;
import com.civrs.modules.core.iam.UserAccountMapper;
import com.civrs.modules.core.iam.UserRoleMapper;
import com.civrs.modules.core.reservation.ReservationMapper;
import com.civrs.modules.ext.api.RatingSummary;
import com.civrs.modules.ext.api.ReviewQueryFacade;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class VenueService implements VenueAccessFacade {
    private final VenueMapper venueMapper;
    private final VenueManagerMapper managerMapper;
    private final UserRoleMapper roleMapper;
    private final UserAccountMapper userMapper;
    private final ReservationMapper reservationMapper;
    private final ObjectProvider<ReviewQueryFacade> reviewFacadeProvider;
    private final ObjectMapper objectMapper;

    public VenueService(VenueMapper venueMapper, VenueManagerMapper managerMapper, UserRoleMapper roleMapper,
                        UserAccountMapper userMapper, ReservationMapper reservationMapper,
                        ObjectProvider<ReviewQueryFacade> reviewFacadeProvider, ObjectMapper objectMapper) {
        this.venueMapper = venueMapper; this.managerMapper = managerMapper; this.roleMapper = roleMapper;
        this.userMapper = userMapper; this.reservationMapper = reservationMapper;
        this.reviewFacadeProvider = reviewFacadeProvider; this.objectMapper = objectMapper;
    }

    @Override
    public VenueScope scopeOf(long operatorId) {
        List<String> roles = roleMapper.selectRoles(operatorId);
        if (roles.contains("SYSTEM_ADMIN")) return new VenueScope(true, Set.of());
        List<Long> ids = managerMapper.selectVenueIdsByUser(operatorId);
        return new VenueScope(false, new HashSet<>(ids));
    }

    @Override
    public void assertCanManage(long operatorId, long venueId) {
        VenueScope scope = scopeOf(operatorId);
        if (!scope.all() && !scope.venueIds().contains(venueId)) throw BizException.forbidden("VENUE_SCOPE_FORBIDDEN", "你不是该场地的负责人，无权操作");
    }

    public PageResult<VenueDtos.VenueSummary> listUser(long page, long pageSize, String keyword, String type) {
        PageRules.check(page, pageSize);
        LambdaQueryWrapper<Venue> qw = new LambdaQueryWrapper<>();
        qw.in(Venue::getStatus, List.of("OPEN", "MAINTENANCE"));
        qw.eq(type != null && !type.isBlank(), Venue::getType, type);
        if (keyword != null && !keyword.isBlank()) qw.and(w -> w.like(Venue::getName, keyword).or().like(Venue::getLocation, keyword));
        qw.orderByAsc(Venue::getId);
        var p = venueMapper.selectPage(new Page<>(page, pageSize), qw);
        Map<Long, RatingSummary> ratings = ratingBatch(p.getRecords().stream().map(Venue::getId).toList());
        List<VenueDtos.VenueSummary> items = p.getRecords().stream().map(v -> toSummary(v, ratingFor(ratings, v.getId()))).toList();
        return PageResult.of(items, page, pageSize, p.getTotal());
    }

    public VenueDtos.VenueDetail getUserDetail(long id) {
        Venue v = mustVenue(id);
        return toDetail(v, ratingBatch(List.of(id)).getOrDefault(id, new RatingSummary(0.0, 0)));
    }

    public PageResult<VenueDtos.VenueAdminVO> listAdmin(long operatorId, long page, long pageSize, String keyword, String type, String status) {
        PageRules.check(page, pageSize);
        VenueScope scope = scopeOf(operatorId);
        if (!scope.all() && scope.venueIds().isEmpty()) return PageResult.of(List.of(), page, pageSize, 0);
        LambdaQueryWrapper<Venue> qw = new LambdaQueryWrapper<>();
        qw.in(!scope.all(), Venue::getId, scope.venueIds());
        qw.eq(type != null && !type.isBlank(), Venue::getType, type).eq(status != null && !status.isBlank(), Venue::getStatus, status);
        if (keyword != null && !keyword.isBlank()) qw.and(w -> w.like(Venue::getName, keyword).or().like(Venue::getLocation, keyword));
        qw.orderByAsc(Venue::getId);
        var p = venueMapper.selectPage(new Page<>(page, pageSize), qw);
        Map<Long, RatingSummary> ratings = ratingBatch(p.getRecords().stream().map(Venue::getId).toList());
        List<VenueDtos.VenueAdminVO> items = p.getRecords().stream().map(v -> toAdmin(v, ratingFor(ratings, v.getId()))).toList();
        return PageResult.of(items, page, pageSize, p.getTotal());
    }

    public VenueDtos.VenueAdminVO adminDetail(long operatorId, long id) {
        Venue v = mustVenue(id);
        assertCanManage(operatorId, id);
        return toAdmin(v, ratingBatch(List.of(id)).getOrDefault(id, new RatingSummary(0.0, 0)));
    }

    @Transactional
    public VenueDtos.VenueDetail adminCreate(VenueDtos.VenueUpsert req) {
        LocalTime open = LocalTime.parse(req.openTime()), close = LocalTime.parse(req.closeTime());
        validateUpsert(req, open, close);
        LocalDateTime now = TimeUtil.now();
        Venue v = new Venue();
        apply(v, req, open, close);
        v.setStatus("OPEN"); v.setVersion(0); v.setCreatedAt(now); v.setUpdatedAt(now);
        venueMapper.insert(v);
        return toDetail(v, new RatingSummary(0.0, 0));
    }

    @Transactional
    public VenueDtos.VenueAdminVO adminUpdate(long operatorId, long id, VenueDtos.VenueUpsert req) {
        Venue cur = mustVenue(id);
        assertCanManage(operatorId, id);
        if (req.version() == null) throw BizException.badRequest("VALIDATION_FAILED", "version 必填");
        LocalTime open = LocalTime.parse(req.openTime()), close = LocalTime.parse(req.closeTime());
        validateUpsert(req, open, close);
        UpdateWrapper<Venue> uw = new UpdateWrapper<>();
        uw.eq("id", id).eq("version", req.version());
        fillUpdate(uw, req, open, close);
        if (venueMapper.update(null, uw) != 1) throw versionConflict();
        return adminDetail(operatorId, id);
    }

    @Transactional
    public VenueDtos.VenueAdminVO changeStatus(long operatorId, long id, VenueDtos.StatusVenuePatch req) {
        Venue cur = mustVenue(id);
        assertCanManage(operatorId, id);
        if ("CLOSED".equals(req.status()) && reservationMapper.countActiveForVenue(id, TimeUtil.now()) > 0) {
            throw BizException.conflict("VENUE_HAS_ACTIVE_RESERVATIONS", "场地仍有未来有效预约，请先取消或驳回相关预约");
        }
        UpdateWrapper<Venue> uw = new UpdateWrapper<>();
        uw.eq("id", id).eq("version", req.version()).set("status", req.status()).set("version", cur.getVersion() + 1).set("updated_at", TimeUtil.now());
        if (venueMapper.update(null, uw) != 1) throw versionConflict();
        return adminDetail(operatorId, id);
    }

    @Transactional
    public VenueDtos.ManagersView updateManagers(long id, VenueDtos.ManagersPut req) {
        Venue cur = mustVenue(id);
        Set<Long> newIds = new LinkedHashSet<>();
        for (String s : req.managerIds()) newIds.add(Ids.parse(s, "managerIds"));
        if (!newIds.isEmpty()) {
            List<UserAccount> users = userMapper.selectBatchIds(newIds);
            if (users.size() != newIds.size() || users.stream().anyMatch(u -> !"ACTIVE".equals(u.getStatus()))) {
                throw BizException.badRequest("VALIDATION_FAILED", "负责人 ID 不存在或对应账号未启用");
            }
        }
        List<Long> oldIds = managerMapper.selectUserIdsByVenue(id);
        managerMapper.deleteByVenue(id);
        for (Long uid : newIds) {
            managerMapper.insert(id, uid);
            roleMapper.insertRole(uid, "VENUE_ADMIN");
        }
        for (Long oldUid : oldIds) {
            if (!newIds.contains(oldUid) && managerMapper.selectVenueIdsByUser(oldUid).isEmpty()) {
                roleMapper.deleteRole(oldUid, "VENUE_ADMIN");
            }
        }
        UpdateWrapper<Venue> uw = new UpdateWrapper<>();
        uw.eq("id", id).eq("version", req.version()).set("version", cur.getVersion() + 1).set("updated_at", TimeUtil.now());
        if (venueMapper.update(null, uw) != 1) throw versionConflict();
        List<String> resultIds = newIds.stream().map(String::valueOf).sorted().toList();
        return new VenueDtos.ManagersView(String.valueOf(id), resultIds, cur.getVersion() + 1);
    }

    public Venue mustVenue(long id) {
        Venue v = venueMapper.selectById(id);
        if (v == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "场地不存在");
        return v;
    }
    private void validateUpsert(VenueDtos.VenueUpsert req, LocalTime open, LocalTime close) {
        if (!open.isBefore(close)) throw BizException.badRequest("VALIDATION_FAILED", "openTime 必须早于 closeTime");
        if (req.rules().maxPeoplePerBooking() > req.capacity()) throw BizException.badRequest("VALIDATION_FAILED", "单次最大预约人数不能超过场地容量");
    }
    private void apply(Venue v, VenueDtos.VenueUpsert req, LocalTime open, LocalTime close) {
        v.setName(req.name().trim()); v.setType(req.type()); v.setLocation(req.location().trim()); v.setCapacity(req.capacity());
        v.setDescription(req.description() == null ? "" : req.description()); v.setCoverUrl(req.coverUrl());
        v.setImageUrls(toJson(req.imageUrls() == null ? List.of() : req.imageUrls()));
        v.setOpenTime(open); v.setCloseTime(close);
        v.setMaxAdvanceDays(req.rules().maxAdvanceDays()); v.setCancelBeforeMinutes(req.rules().cancelBeforeMinutes()); v.setMaxPeoplePerBooking(req.rules().maxPeoplePerBooking());
    }
    private void fillUpdate(UpdateWrapper<Venue> uw, VenueDtos.VenueUpsert req, LocalTime open, LocalTime close) {
        Venue tmp = new Venue(); apply(tmp, req, open, close);
        uw.set("name", tmp.getName()).set("type", tmp.getType()).set("location", tmp.getLocation()).set("capacity", tmp.getCapacity())
          .set("description", tmp.getDescription()).set("cover_url", tmp.getCoverUrl()).set("image_urls", tmp.getImageUrls())
          .set("open_time", tmp.getOpenTime()).set("close_time", tmp.getCloseTime()).set("max_advance_days", tmp.getMaxAdvanceDays())
          .set("cancel_before_minutes", tmp.getCancelBeforeMinutes()).set("max_people_per_booking", tmp.getMaxPeoplePerBooking())
          .set("version", req.version() + 1).set("updated_at", TimeUtil.now());
    }
    private BizException versionConflict() { return BizException.conflict("VERSION_CONFLICT", "场地信息已被他人修改，请刷新后重试"); }
    private Map<Long, RatingSummary> ratingBatch(Collection<Long> ids) {
        ReviewQueryFacade f = reviewFacadeProvider.getIfAvailable();
        return f == null ? Map.of() : f.summarizeByVenueIds(ids);
    }
    private RatingSummary ratingFor(Map<Long, RatingSummary> map, Long id) { return map.getOrDefault(id, new RatingSummary(0.0, 0)); }
    private List<String> parseImages(String json) {
        try { return objectMapper.readValue(json, new TypeReference<List<String>>() {}); } catch (Exception e) { return List.of(); }
    }
    private String toJson(List<String> list) {
        try { return objectMapper.writeValueAsString(list); } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private VenueDtos.VenueRules rules(Venue v) { return new VenueDtos.VenueRules(v.getMaxAdvanceDays(), v.getCancelBeforeMinutes(), v.getMaxPeoplePerBooking()); }
    private VenueDtos.VenueSummary toSummary(Venue v, RatingSummary r) {
        return new VenueDtos.VenueSummary(String.valueOf(v.getId()), v.getName(), v.getType(), v.getLocation(), v.getCapacity(), v.getCoverUrl(), v.getStatus(), r);
    }
    private VenueDtos.VenueDetail toDetail(Venue v, RatingSummary r) {
        return new VenueDtos.VenueDetail(String.valueOf(v.getId()), v.getName(), v.getType(), v.getLocation(), v.getCapacity(), v.getCoverUrl(), v.getStatus(),
                r, v.getDescription(), parseImages(v.getImageUrls()), TimeUtil.time(v.getOpenTime()), TimeUtil.time(v.getCloseTime()), v.getVersion(), rules(v));
    }
    private VenueDtos.VenueAdminVO toAdmin(Venue v, RatingSummary r) {
        List<String> mids = managerMapper.selectUserIdsByVenue(v.getId()).stream().map(String::valueOf).sorted().toList();
        return new VenueDtos.VenueAdminVO(String.valueOf(v.getId()), v.getName(), v.getType(), v.getLocation(), v.getCapacity(), v.getCoverUrl(), v.getStatus(),
                r, v.getDescription(), parseImages(v.getImageUrls()), TimeUtil.time(v.getOpenTime()), TimeUtil.time(v.getCloseTime()), v.getVersion(), rules(v), mids);
    }
}

