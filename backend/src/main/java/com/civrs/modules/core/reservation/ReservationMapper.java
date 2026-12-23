package com.civrs.modules.core.reservation;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;


@org.apache.ibatis.annotations.Mapper
public interface ReservationMapper extends BaseMapper<Reservation> {
    @Select("SELECT COUNT(*) FROM reservation WHERE slot_id = #{slotId} AND status IN ('PENDING','APPROVED') AND TIMESTAMP(booking_date, start_time) > #{now}")
    long countActiveForSlot(@Param("slotId") long slotId, @Param("now") LocalDateTime now);

    @Select("SELECT COUNT(*) FROM reservation WHERE venue_id = #{venueId} AND status IN ('PENDING','APPROVED') AND TIMESTAMP(booking_date, start_time) > #{now}")
    long countActiveForVenue(@Param("venueId") long venueId, @Param("now") LocalDateTime now);

    @Select("SELECT id FROM reservation WHERE booking_date <= #{today} AND status IN ('PENDING','APPROVED','CHECKED_IN') ORDER BY id LIMIT 200")
    List<Long> selectExpiryCandidates(@Param("today") LocalDate today);
}

