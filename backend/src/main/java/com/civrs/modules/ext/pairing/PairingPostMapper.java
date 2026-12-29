package com.civrs.modules.ext.pairing;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface PairingPostMapper extends BaseMapper<PairingPost> {
    @Select("SELECT * FROM pairing_post WHERE id = #{id} FOR UPDATE")
    PairingPost selectForUpdate(@Param("id") long id);

    @Update("UPDATE pairing_post SET status = 'CANCELLED', version = version + 1, updated_at = NOW(3) " +
            "WHERE reservation_id = #{reservationId} AND status IN ('OPEN', 'FULL')")
    int cancelByReservationId(@Param("reservationId") long reservationId);

    @Update("UPDATE pairing_post SET status = 'CLOSED', version = version + 1, updated_at = NOW(3) " +
            "WHERE id = #{id} AND status IN ('OPEN', 'FULL')")
    int closeOpenById(@Param("id") long id);
}
