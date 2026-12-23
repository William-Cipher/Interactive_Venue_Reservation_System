package com.civrs.modules.core.slot;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.time.LocalDate;
import java.time.LocalTime;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;


@org.apache.ibatis.annotations.Mapper
public interface TimeSlotMapper extends BaseMapper<TimeSlot> {
    @Update("UPDATE time_slot SET reserved_count = reserved_count + #{n}, version = version + 1, updated_at = NOW(3) WHERE id = #{id} AND venue_id = #{venueId} AND booking_date = #{bookingDate} AND status = 'OPEN' AND reserved_count + #{n} <= capacity")
    int reserve(@Param("id") long id, @Param("venueId") long venueId, @Param("bookingDate") LocalDate bookingDate, @Param("n") int n);

    @Update("UPDATE time_slot SET reserved_count = reserved_count - #{n}, version = version + 1, updated_at = NOW(3) WHERE id = #{id} AND reserved_count >= #{n}")
    int release(@Param("id") long id, @Param("n") int n);

    @Select("SELECT * FROM time_slot WHERE id = #{id} FOR UPDATE")
    TimeSlot selectForUpdate(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM time_slot WHERE venue_id = #{venueId} AND booking_date = #{date} AND id != #{excludeId} AND NOT (start_time = #{startTime} AND end_time = #{endTime}) AND start_time < #{endTime} AND end_time > #{startTime}")
    long countOverlaps(@Param("venueId") long venueId, @Param("date") LocalDate date, @Param("excludeId") long excludeId,
                       @Param("startTime") LocalTime startTime, @Param("endTime") LocalTime endTime);
}

