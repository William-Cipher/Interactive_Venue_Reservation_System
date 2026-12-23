package com.civrs.modules.ext.notification;

import com.civrs.modules.ext.notification.NotificationDtos;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.civrs.common.api.PageResult;
import com.civrs.common.exception.BizException;
import com.civrs.common.util.PageRules;
import com.civrs.common.util.TimeUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;


@Service
public class NotificationService {
    private final NotificationMapper mapper;
    public NotificationService(NotificationMapper mapper) { this.mapper = mapper; }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void createFromEvent(String eventId, String type, Long recipientId, String title, String content, String reservationId) {
        Notification n = new Notification();
        n.setEventId(eventId); n.setNotificationType(type); n.setRecipientId(recipientId); n.setTitle(title); n.setContent(content);
        n.setBizType("RESERVATION"); n.setBizId(reservationId); n.setIsRead(false); n.setCreatedAt(TimeUtil.now());
        mapper.insert(n);
    }

    public PageResult<NotificationDtos.NotificationVO> myList(long userId, Boolean isRead, String type, long page, long pageSize) {
        PageRules.check(page, pageSize);
        LambdaQueryWrapper<Notification> qw = new LambdaQueryWrapper<>();
        qw.eq(Notification::getRecipientId, userId).eq(isRead != null, Notification::getIsRead, isRead)
          .eq(type != null && !type.isBlank(), Notification::getNotificationType, type).orderByDesc(Notification::getCreatedAt);
        var p = mapper.selectPage(new Page<>(page, pageSize), qw);
        return PageResult.of(p.getRecords().stream().map(this::toVo).toList(), page, pageSize, p.getTotal());
    }

    public NotificationDtos.UnreadCount unread(long userId) {
        long count = mapper.selectCount(new LambdaQueryWrapper<Notification>().eq(Notification::getRecipientId, userId).eq(Notification::getIsRead, false));
        return new NotificationDtos.UnreadCount(count);
    }

    @Transactional
    public NotificationDtos.NotificationVO markRead(long userId, long id) {
        Notification n = mapper.selectById(id);
        if (n == null || !n.getRecipientId().equals(userId)) throw BizException.notFound("RESOURCE_NOT_FOUND", "通知不存在");
        if (!Boolean.TRUE.equals(n.getIsRead())) {
            UpdateWrapper<Notification> uw = new UpdateWrapper<>();
            uw.eq("id", id).eq("recipient_id", userId).set("is_read", true).set("read_at", TimeUtil.now());
            mapper.update(null, uw);
        }
        return toVo(mapper.selectById(id));
    }

    @Transactional
    public NotificationDtos.ReadAllResult readAll(long userId) {
        UpdateWrapper<Notification> uw = new UpdateWrapper<>();
        uw.eq("recipient_id", userId).eq("is_read", false).set("is_read", true).set("read_at", TimeUtil.now());
        return new NotificationDtos.ReadAllResult(mapper.update(null, uw));
    }

    private NotificationDtos.NotificationVO toVo(Notification n) {
        return new NotificationDtos.NotificationVO(String.valueOf(n.getId()), n.getNotificationType(), n.getTitle(), n.getContent(),
                n.getBizType(), n.getBizId(), Boolean.TRUE.equals(n.getIsRead()), TimeUtil.iso(n.getReadAt()), TimeUtil.iso(n.getCreatedAt()));
    }
}

