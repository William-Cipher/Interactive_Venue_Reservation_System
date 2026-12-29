package com.civrs.modules.ext.notification;

import com.civrs.common.util.TimeUtil;
import com.civrs.modules.core.api.ReservationQueryFacade;
import com.civrs.modules.core.event.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;


@Component
public class NotificationEventListener {
    private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);
    private final NotificationService notificationService;
    private final ReservationQueryFacade reservationQuery;

    public NotificationEventListener(NotificationService notificationService, ReservationQueryFacade reservationQuery) {
        this.notificationService = notificationService; this.reservationQuery = reservationQuery;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onApproved(ReservationApprovedEvent e) {
        safe(() -> notificationService.createFromEvent(e.meta().eventId().toString(), "RESERVATION_APPROVED", e.userId(),
                "预约审核已通过", describe(e.reservationId(), "你的场地预约已审核通过，请按时间到场签到。"), String.valueOf(e.reservationId())));
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRejected(ReservationRejectedEvent e) {
        safe(() -> notificationService.createFromEvent(e.meta().eventId().toString(), "RESERVATION_REJECTED", e.userId(),
                "预约未通过审核", describe(e.reservationId(), "很抱歉，你的场地预约未通过审核。原因：" + nullSafe(e.reason())) , String.valueOf(e.reservationId())));
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCancelled(ReservationCancelledEvent e) {
        if (e.operatorId() != null && e.operatorId().equals(e.userId())) return;
        safe(() -> notificationService.createFromEvent(e.meta().eventId().toString(), "RESERVATION_CANCELLED", e.userId(),
                "预约已被管理员取消", describe(e.reservationId(), "你的预约被取消，原因：" + nullSafe(e.reason())), String.valueOf(e.reservationId())));
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onExpired(ReservationExpiredEvent e) {
        String reason = "PENDING".equals(e.previousStatus()) ? "超过审核截止时间仍未审核" : "超过签到截止时间仍未签到";
        safe(() -> notificationService.createFromEvent(e.meta().eventId().toString(), "RESERVATION_EXPIRED", e.userId(),
                "预约已过期", describe(e.reservationId(), "你的预约因" + reason + "已自动过期。"), String.valueOf(e.reservationId())));
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCheckedIn(ReservationCheckedInEvent e) {
        safe(() -> notificationService.createFromEvent(e.meta().eventId().toString(), "CHECKIN_SUCCESS", e.userId(),
                "签到成功", describe(e.reservationId(), "你已完成场地签到，请遵守场地使用规范。"), String.valueOf(e.reservationId())));
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onWaitlistPromoted(WaitlistPromotedEvent e) {
        safe(() -> notificationService.createFromEvent(e.meta().eventId().toString(), "WAITLIST_PROMOTED", e.userId(),
                "候补递补成功", describe(e.reservationId(), "你候补的时段已有名额，系统已自动为你生成一笔待审核预约，请到「我的预约」查看。"), String.valueOf(e.reservationId())));
    }

    private String describe(Long reservationId, String tail) {
        return reservationQuery.findSnapshot(reservationId).map(s -> "【" + s.venueName() + "】日期 " + TimeUtil.date(s.bookingDate())
                + " " + TimeUtil.time(s.startTime()) + "-" + TimeUtil.time(s.endTime()) + "。" + tail).orElse(tail);
    }
    private String nullSafe(String s) { return s == null || s.isBlank() ? "未填写" : s; }
    private void safe(Runnable r) {
        try { r.run(); }
        catch (DuplicateKeyException dup) { log.debug("Duplicate notification event ignored"); }
        catch (Exception e) { log.error("Failed to persist event notification; reservation detail remains authoritative", e); }
    }
}
