package com.civrs.modules.core.waitlist;

import com.civrs.modules.core.api.ReservationQueryFacade;
import com.civrs.modules.core.event.ReservationCancelledEvent;
import com.civrs.modules.core.event.ReservationExpiredEvent;
import com.civrs.modules.core.event.ReservationRejectedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 预约释放名额后触发候补递补；原事务提交后才执行，递补失败不会回滚原预约操作。 */
@Component
public class WaitlistEventListener {
    private static final Logger log = LoggerFactory.getLogger(WaitlistEventListener.class);
    private final WaitlistService waitlistService;
    private final ReservationQueryFacade reservationQuery;

    public WaitlistEventListener(WaitlistService waitlistService, ReservationQueryFacade reservationQuery) {
        this.waitlistService = waitlistService; this.reservationQuery = reservationQuery;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCancelled(ReservationCancelledEvent e) { safe(e.reservationId()); }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRejected(ReservationRejectedEvent e) { safe(e.reservationId()); }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onExpired(ReservationExpiredEvent e) { safe(e.reservationId()); }

    private void safe(Long reservationId) {
        try {
            reservationQuery.findSnapshot(reservationId).map(s -> s.slotId())
                    .ifPresent(slotId -> waitlistService.promoteForSlot(slotId));
        } catch (Exception ex) {
            log.error("Failed to promote waitlist for released reservation {}", reservationId, ex);
        }
    }
}
