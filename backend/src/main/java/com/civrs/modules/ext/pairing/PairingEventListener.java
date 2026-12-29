package com.civrs.modules.ext.pairing;

import com.civrs.modules.core.event.ReservationCancelledEvent;
import com.civrs.modules.core.event.ReservationExpiredEvent;
import com.civrs.modules.core.event.ReservationRejectedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class PairingEventListener {
    private static final Logger log = LoggerFactory.getLogger(PairingEventListener.class);
    private final PairingPostService pairingService;

    public PairingEventListener(PairingPostService pairingService) { this.pairingService = pairingService; }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCancelled(ReservationCancelledEvent e) { safe(e.reservationId()); }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRejected(ReservationRejectedEvent e) { safe(e.reservationId()); }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onExpired(ReservationExpiredEvent e) { safe(e.reservationId()); }

    private void safe(Long reservationId) {
        try { pairingService.cancelByReservationId(reservationId); }
        catch (Exception ex) { log.error("Failed to cancel pairing post for reservation {}", reservationId, ex); }
    }
}
