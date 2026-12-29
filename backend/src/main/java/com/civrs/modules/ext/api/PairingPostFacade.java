package com.civrs.modules.ext.api;

import java.time.LocalDate;

public interface PairingPostFacade {
    /** 在 A 的预约创建事务内同步创建拼场招募；失败抛 BizException 触发整单回滚。返回新拼场帖子 ID。 */
    long createForReservation(long organizerId, long reservationId, long venueId, long slotId,
                              LocalDate bookingDate, int venueCapacity, PairingInput input);
}
