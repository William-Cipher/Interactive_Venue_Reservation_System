package com.civrs.modules.ext.announcement;

import com.civrs.modules.ext.announcement.AnnouncementDtos;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.civrs.common.api.PageResult;
import com.civrs.common.exception.BizException;
import com.civrs.common.util.PageRules;
import com.civrs.common.util.TimeUtil;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class AnnouncementService {
    private final AnnouncementMapper mapper;
    public AnnouncementService(AnnouncementMapper mapper) { this.mapper = mapper; }

    public PageResult<AnnouncementDtos.AnnouncementVO> publicList(long page, long pageSize) {
        PageRules.check(page, pageSize);
        LocalDateTime now = TimeUtil.now();
        LambdaQueryWrapper<Announcement> qw = new LambdaQueryWrapper<>();
        qw.eq(Announcement::getStatus, "PUBLISHED").le(Announcement::getStartAt, now).ge(Announcement::getEndAt, now).orderByDesc(Announcement::getPublishedAt);
        var p = mapper.selectPage(new Page<>(page, pageSize), qw);
        return PageResult.of(p.getRecords().stream().map(a -> new AnnouncementDtos.AnnouncementVO(String.valueOf(a.getId()), a.getTitle(), a.getContent(), TimeUtil.iso(a.getPublishedAt()))).toList(), page, pageSize, p.getTotal());
    }

    public PageResult<AnnouncementDtos.AnnouncementAdminVO> adminList(String status, long page, long pageSize) {
        PageRules.check(page, pageSize);
        var p = mapper.selectPage(new Page<>(page, pageSize), new LambdaQueryWrapper<Announcement>()
                .eq(status != null && !status.isBlank(), Announcement::getStatus, status).orderByDesc(Announcement::getUpdatedAt));
        return PageResult.of(p.getRecords().stream().map(this::toAdmin).toList(), page, pageSize, p.getTotal());
    }

    @Transactional
    public AnnouncementDtos.AnnouncementAdminVO create(long operatorId, AnnouncementDtos.AnnouncementUpsert req) {
        if ("OFFLINE".equals(req.status())) throw BizException.badRequest("VALIDATION_FAILED", "新建公告不能直接为 OFFLINE");
        LocalDateTime[] range = range(req);
        LocalDateTime now = TimeUtil.now();
        Announcement a = new Announcement();
        a.setPublisherId(operatorId);
        a.setTitle(req.title().trim()); a.setContent(req.content()); a.setStatus(req.status()); a.setStartAt(range[0]); a.setEndAt(range[1]);
        a.setPublishedAt("PUBLISHED".equals(req.status()) ? now : null); a.setVersion(0); a.setCreatedAt(now); a.setUpdatedAt(now);
        mapper.insert(a); return toAdmin(a);
    }

    @Transactional
    public AnnouncementDtos.AnnouncementAdminVO update(long operatorId, long id, AnnouncementDtos.AnnouncementUpsert req) {
        Announcement cur = mapper.selectById(id);
        if (cur == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "公告不存在");
        if (req.version() == null) throw BizException.badRequest("VALIDATION_FAILED", "version 必填");
        LocalDateTime[] range = range(req);
        LocalDateTime now = TimeUtil.now();
        LocalDateTime pub = cur.getPublishedAt() != null ? cur.getPublishedAt() : ("PUBLISHED".equals(req.status()) ? now : null);
        UpdateWrapper<Announcement> uw = new UpdateWrapper<>();
        uw.eq("id", id).eq("version", req.version()).set("title", req.title().trim()).set("content", req.content())
          .set("status", req.status()).set("start_at", range[0]).set("end_at", range[1]).set("published_at", pub)
          .set("version", cur.getVersion() + 1).set("updated_at", now);
        if ("PUBLISHED".equals(req.status()) && !"PUBLISHED".equals(cur.getStatus())) uw.set("publisher_id", operatorId);
        if (mapper.update(null, uw) != 1) throw BizException.conflict("VERSION_CONFLICT", "公告已被修改，请刷新后重试");
        return toAdmin(mapper.selectById(id));
    }

    private LocalDateTime[] range(AnnouncementDtos.AnnouncementUpsert req) {
        LocalDateTime s = TimeUtil.parseOffsetDateTime(req.startAt()), e = TimeUtil.parseOffsetDateTime(req.endAt());
        if (!e.isAfter(s)) throw BizException.badRequest("VALIDATION_FAILED", "endAt 必须晚于 startAt");
        return new LocalDateTime[]{s, e};
    }
    private AnnouncementDtos.AnnouncementAdminVO toAdmin(Announcement a) {
        return new AnnouncementDtos.AnnouncementAdminVO(String.valueOf(a.getId()), a.getTitle(), a.getContent(), a.getStatus(),
                TimeUtil.iso(a.getStartAt()), TimeUtil.iso(a.getEndAt()), a.getVersion(), TimeUtil.iso(a.getCreatedAt()), TimeUtil.iso(a.getUpdatedAt()));
    }
}
