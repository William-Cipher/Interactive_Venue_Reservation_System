package com.civrs.modules.core.venue;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;


@org.apache.ibatis.annotations.Mapper
public interface VenueMapper extends BaseMapper<Venue> {
    @Select("SELECT * FROM venue WHERE id = #{id} FOR SHARE")
    Venue findForBooking(@Param("id") long id);

    @Select("SELECT * FROM venue WHERE id = #{id} FOR UPDATE")
    Venue lockById(@Param("id") long id);
}
