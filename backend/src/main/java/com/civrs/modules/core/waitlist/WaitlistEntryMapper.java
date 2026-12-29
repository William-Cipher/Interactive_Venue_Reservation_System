package com.civrs.modules.core.waitlist;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@org.apache.ibatis.annotations.Mapper
public interface WaitlistEntryMapper extends BaseMapper<WaitlistEntry> {
    /**
     * 锁定某个时段的候补队列。调用方必须先锁住 time_slot 行，保证加入 / 关闭 / 递补看到同一顺序。
     */
    @Select("SELECT * FROM waitlist_entry WHERE slot_id = #{slotId} AND waitlist_status = 'WAITING' "
            + "ORDER BY created_at ASC, id ASC FOR UPDATE")
    List<WaitlistEntry> selectWaitingForUpdate(@Param("slotId") long slotId);
}
