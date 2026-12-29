package com.civrs.modules.ext.api;

import java.util.Collection;
import java.util.Map;

public interface PairingQueryFacade {
    /** 批量统计时段当前招募中（OPEN）的拼场帖子数；只读统计，不修改 A 的时段表。 */
    Map<Long, Long> countOpenBySlotIds(Collection<Long> slotIds);
}
