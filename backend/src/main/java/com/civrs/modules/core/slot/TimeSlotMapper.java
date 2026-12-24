package com.civrs.modules.core.slot;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.civrs.modules.core.venue.Venue;
import java.time.LocalDate;
import java.time.LocalTime;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;


@org.apache.ibatis.annotations.Mapper
public interface TimeSlotMapper extends BaseMapper<TimeSlot> {
    @Update("UPDATE time_slot SET reserved_count = reserved_count + #{n}, version = version + 1, updated_at = NOW(3) WHERE id = #{id} AND venue_id = #{venueId} AND booking_date = #{bookingDate} AND status = 'OPEN' AND (exclusive_booking = 0 OR reserved_count = 0) AND reserved_count + #{n} <= capacity")
    int reserve(@Param("id") long id, @Param("venueId") long venueId, @Param("bookingDate") LocalDate bookingDate, @Param("n") int n);

    @Update("UPDATE time_slot SET reserved_count = reserved_count - #{n}, version = version + 1, updated_at = NOW(3) WHERE id = #{id} AND reserved_count >= #{n}")
    int release(@Param("id") long id, @Param("n") int n);

    // Lock the venue before reading the slot under REPEATABLE READ. This also
    // serializes window edits against batch creation and venue rule changes.
    @Select("SELECT v.* FROM venue v WHERE v.id = (SELECT venue_id FROM time_slot WHERE id = #{id}) FOR UPDATE")
    Venue lockParent(@Param("id") long id);

    @Select("SELECT * FROM time_slot WHERE id = #{id} FOR UPDATE")
    TimeSlot selectForUpdate(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM time_slot WHERE venue_id = #{venueId} AND booking_date = #{date} AND id != #{excludeId} AND start_time < #{endTime} AND end_time > #{startTime}")
    long countOverlaps(@Param("venueId") long venueId, @Param("date") LocalDate date, @Param("excludeId") long excludeId,
                       @Param("startTime") LocalTime startTime, @Param("endTime") LocalTime endTime);
}
