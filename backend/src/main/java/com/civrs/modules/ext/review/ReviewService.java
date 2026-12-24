package com.civrs.modules.ext.review;

import com.civrs.modules.ext.review.ReviewDtos;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.civrs.common.api.PageResult;
import com.civrs.common.cache.ReadCache;
import com.civrs.common.exception.BizException;
import com.civrs.common.util.Ids;
import com.civrs.common.util.PageRules;
import com.civrs.common.util.TimeUtil;
import com.civrs.modules.core.api.ReservationQueryFacade;
import com.civrs.modules.core.api.ReservationSnapshot;
import com.civrs.modules.core.api.VenueAccessFacade;
import com.civrs.modules.core.api.VenueScope;
import com.civrs.modules.ext.api.RatingSummary;
import com.civrs.modules.ext.api.ReviewQueryFacade;
import com.civrs.modules.ext.review.ReviewDtos.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;


@Service
public class ReviewService implements ReviewQueryFacade {
    private final ReadCache cache;
    private final ReviewMapper reviewMapper;
    private final ReservationQueryFacade reservationQuery;
    private final VenueAccessFacade venueAccess;
    private final TransactionTemplate txTemplate;

    public ReviewService(ReadCache cache, ReviewMapper reviewMapper, ReservationQueryFacade reservationQuery,
                         VenueAccessFacade venueAccess, TransactionTemplate txTemplate) {
        this.cache = cache;
        this.reviewMapper = reviewMapper; this.reservationQuery = reservationQuery; this.venueAccess = venueAccess; this.txTemplate = txTemplate;
    }

    public MyReviewVO create(long userId, ReviewDtos.ReviewCreate req) {
        long rid = Ids.parse(req.reservationId(), "reservationId");
        ReservationSnapshot s = reservationQuery.findSnapshot(rid).orElseThrow(() -> BizException.notFound("RESOURCE_NOT_FOUND", "预约不存在"));
        if (!s.userId().equals(userId)) throw BizException.forbidden("FORBIDDEN", "只能评价本人的预约");
        if (!"COMPLETED".equals(s.status())) throw BizException.conflict("REVIEW_NOT_ALLOWED", "只有已完成的预约可以评价");
        long count = reviewMapper.selectCount(new LambdaQueryWrapper<Review>().eq(Review::getReservationId, rid));
        if (count > 0) throw BizException.conflict("REVIEW_ALREADY_EXISTS", "该预约已提交过评价");
        try {
            Review r = txTemplate.execute(st -> {
                Review item = new Review();
                LocalDateTime now = TimeUtil.now();
                item.setVenueId(s.venueId()); item.setReservationId(rid); item.setUserId(userId); item.setRating(req.rating());
                item.setContent(req.content() == null || req.content().isBlank() ? "" : req.content().trim());
                item.setAnonymousFlag(Boolean.TRUE.equals(req.anonymous())); item.setStatus("PUBLISHED"); item.setVersion(0); item.setCreatedAt(now); item.setUpdatedAt(now);
                reviewMapper.insert(item); return item;
            });
            cache.invalidate(ReadCache.Group.VENUES);
            return toMy(r, displayName(s.applicantName(), Boolean.TRUE.equals(r.getAnonymousFlag())));
        } catch (DuplicateKeyException e) {
            throw BizException.conflict("REVIEW_ALREADY_EXISTS", "该预约已提交过评价");
        }
    }

    public PageResult<PublicReviewVO> publicList(long venueId, long page, long pageSize) {
        PageRules.check(page, pageSize);
        LambdaQueryWrapper<Review> qw = new LambdaQueryWrapper<>();
        qw.eq(Review::getVenueId, venueId).eq(Review::getStatus, "PUBLISHED").orderByDesc(Review::getCreatedAt);
        var p = reviewMapper.selectPage(new Page<>(page, pageSize), qw);
        Map<Long, ReservationSnapshot> snaps = snapshots(p.getRecords().stream().map(Review::getReservationId).toList());
        List<PublicReviewVO> items = p.getRecords().stream().map(r -> {
            ReservationSnapshot s = snaps.get(r.getReservationId());
            String name = Boolean.TRUE.equals(r.getAnonymousFlag()) ? "匿名用户" : displayName(s == null ? "用户" : s.applicantName(), false);
            return new PublicReviewVO(String.valueOf(r.getId()), r.getRating(), r.getContent(), name, TimeUtil.iso(r.getCreatedAt()));
        }).toList();
        return PageResult.of(items, page, pageSize, p.getTotal());
    }

    public PageResult<MyReviewVO> myList(long userId, long page, long pageSize) {
        PageRules.check(page, pageSize);
        var p = reviewMapper.selectPage(new Page<>(page, pageSize), new LambdaQueryWrapper<Review>().eq(Review::getUserId, userId).orderByDesc(Review::getCreatedAt));
        Map<Long, ReservationSnapshot> snaps = snapshots(p.getRecords().stream().map(Review::getReservationId).toList());
        List<MyReviewVO> items = p.getRecords().stream().map(r -> {
            ReservationSnapshot s = snaps.get(r.getReservationId());
            return toMy(r, displayName(s == null ? "用户" : s.applicantName(), Boolean.TRUE.equals(r.getAnonymousFlag())));
        }).toList();
        return PageResult.of(items, page, pageSize, p.getTotal());
    }

    public PageResult<ReviewAdminVO> adminList(long operatorId, Long venueId, String status, long page, long pageSize) {
        PageRules.check(page, pageSize);
        VenueScope scope = venueAccess.scopeOf(operatorId);
        if (venueId != null && !scope.all() && !scope.venueIds().contains(venueId)) throw BizException.forbidden("VENUE_SCOPE_FORBIDDEN", "无权查看该场地评价");
        if (!scope.all() && scope.venueIds().isEmpty()) return PageResult.of(List.of(), page, pageSize, 0);
        LambdaQueryWrapper<Review> qw = new LambdaQueryWrapper<>();
        qw.in(!scope.all(), Review::getVenueId, scope.venueIds()).eq(venueId != null, Review::getVenueId, venueId)
          .eq(status != null && !status.isBlank(), Review::getStatus, status).orderByDesc(Review::getCreatedAt);
        var p = reviewMapper.selectPage(new Page<>(page, pageSize), qw);
        Map<Long, ReservationSnapshot> snaps = snapshots(p.getRecords().stream().map(Review::getReservationId).toList());
        List<ReviewAdminVO> items = p.getRecords().stream().map(r -> {
            ReservationSnapshot s = snaps.get(r.getReservationId());
            String realName = s == null ? "用户" : s.applicantName();
            return new ReviewAdminVO(String.valueOf(r.getId()), String.valueOf(r.getVenueId()), String.valueOf(r.getReservationId()), r.getRating(),
                    r.getContent(), displayName(realName, Boolean.TRUE.equals(r.getAnonymousFlag())), s == null ? "" : s.applicantAccount(),
                    r.getStatus(), r.getHideReason(), r.getVersion(), TimeUtil.iso(r.getCreatedAt()));
        }).toList();
        return PageResult.of(items, page, pageSize, p.getTotal());
    }

    @Transactional
    public ReviewAdminVO moderate(long operatorId, long reviewId, ReviewDtos.ReviewStatusPatch req) {
        Review r = reviewMapper.selectById(reviewId);
        if (r == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "评价不存在");
        venueAccess.assertCanManage(operatorId, r.getVenueId());
        UpdateWrapper<Review> uw = new UpdateWrapper<>();
        uw.eq("id", reviewId).eq("version", req.version()).set("status", req.status()).set("hide_reason", trimToNull(req.reason()))
          .set("version", r.getVersion() + 1).set("updated_at", TimeUtil.now());
        if (reviewMapper.update(null, uw) != 1) throw BizException.conflict("VERSION_CONFLICT", "评价已被其他管理员修改，请刷新后重试");
        cache.invalidate(ReadCache.Group.VENUES);
        Review fresh = reviewMapper.selectById(reviewId);
        ReservationSnapshot s = reservationQuery.findSnapshot(fresh.getReservationId()).orElse(null);
        String realName = s == null ? "用户" : s.applicantName();
        return new ReviewAdminVO(String.valueOf(fresh.getId()), String.valueOf(fresh.getVenueId()), String.valueOf(fresh.getReservationId()), fresh.getRating(),
                fresh.getContent(), displayName(realName, Boolean.TRUE.equals(fresh.getAnonymousFlag())), s == null ? "" : s.applicantAccount(),
                fresh.getStatus(), fresh.getHideReason(), fresh.getVersion(), TimeUtil.iso(fresh.getCreatedAt()));
    }

    @Override
    public Map<Long, RatingSummary> summarizeByVenueIds(Collection<Long> venueIds) {
        Map<Long, RatingSummary> result = new LinkedHashMap<>();
        if (venueIds == null || venueIds.isEmpty()) return result;
        List<Long> ids = venueIds.stream().distinct().limit(100).toList();
        for (Long id : ids) result.put(id, new RatingSummary(0.0, 0));
        QueryWrapper<Review> qw = new QueryWrapper<>();
        qw.select("venue_id AS venueId", "COUNT(*) AS reviewCount", "COALESCE(AVG(rating), 0) AS avgRating")
          .in("venue_id", ids).eq("status", "PUBLISHED").groupBy("venue_id");
        for (Map<String, Object> row : reviewMapper.selectMaps(qw)) {
            long vid = num(row, "venueId").longValue();
            long count = num(row, "reviewCount").longValue();
            double avg = Math.round(num(row, "avgRating").doubleValue() * 10.0) / 10.0;
            result.put(vid, new RatingSummary(avg, count));
        }
        return result;
    }

    @Override
    public Set<Long> findReviewedReservationIds(Collection<Long> reservationIds) {
        if (reservationIds == null || reservationIds.isEmpty()) return Set.of();
        return reviewMapper.selectList(new LambdaQueryWrapper<Review>().select(Review::getReservationId)
                .in(Review::getReservationId, reservationIds.stream().distinct().limit(100).toList()))
                .stream().map(Review::getReservationId).collect(Collectors.toSet());
    }

    private Map<Long, ReservationSnapshot> snapshots(Collection<Long> ids) {
        return reservationQuery.findSnapshotsByIds(ids).stream().collect(Collectors.toMap(ReservationSnapshot::id, Function.identity(), (a, b) -> a));
    }
    private MyReviewVO toMy(Review r, String authorName) {
        return new MyReviewVO(String.valueOf(r.getId()), String.valueOf(r.getVenueId()), String.valueOf(r.getReservationId()), r.getRating(),
                r.getContent(), authorName, r.getStatus(), r.getVersion(), TimeUtil.iso(r.getCreatedAt()));
    }
    private String displayName(String name, boolean anonymous) {
        if (anonymous) return "匿名用户";
        if (name == null || name.isBlank()) return "校园用户";
        return name.length() <= 1 ? name : name.substring(0, 1) + "*";
    }
    private String trimToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }
    private Number num(Map<String, Object> m, String key) {
        for (Map.Entry<String, Object> e : m.entrySet()) if (e.getKey().equalsIgnoreCase(key)) return ((Number) e.getValue());
        return 0;
    }
}
