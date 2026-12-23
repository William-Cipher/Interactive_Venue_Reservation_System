package com.civrs.modules.core.venue;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;


@org.apache.ibatis.annotations.Mapper
public interface VenueManagerMapper {
    @Select("SELECT venue_id FROM venue_manager WHERE user_id = #{userId}")
    List<Long> selectVenueIdsByUser(@Param("userId") long userId);

    @Select("SELECT user_id FROM venue_manager WHERE venue_id = #{venueId}")
    List<Long> selectUserIdsByVenue(@Param("venueId") long venueId);

    @Delete("DELETE FROM venue_manager WHERE venue_id = #{venueId}")
    int deleteByVenue(@Param("venueId") long venueId);

    @Insert("INSERT IGNORE INTO venue_manager(venue_id, user_id, created_at) VALUES(#{venueId}, #{userId}, NOW(3))")
    int insert(@Param("venueId") long venueId, @Param("userId") long userId);
}

