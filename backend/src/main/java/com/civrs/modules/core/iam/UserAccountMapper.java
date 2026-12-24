package com.civrs.modules.core.iam;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Select;


@org.apache.ibatis.annotations.Mapper
public interface UserAccountMapper extends BaseMapper<UserAccount> {
    @Select("SELECT status FROM user_account WHERE id = #{id} FOR SHARE")
    String statusForBooking(long id);
}
