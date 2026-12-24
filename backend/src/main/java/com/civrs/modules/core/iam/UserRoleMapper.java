package com.civrs.modules.core.iam;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;


@org.apache.ibatis.annotations.Mapper
public interface UserRoleMapper {
    @Select("SELECT role_code FROM user_role WHERE user_id = #{userId} ORDER BY role_code")
    List<String> selectRoles(@Param("userId") long userId);

    @Delete("DELETE FROM user_role WHERE user_id = #{userId}")
    int deleteByUserId(@Param("userId") long userId);

    @Insert("INSERT IGNORE INTO user_role(user_id, role_code) VALUES(#{userId}, #{roleCode})")
    int insertRole(@Param("userId") long userId, @Param("roleCode") String roleCode);

    @Delete("DELETE FROM user_role WHERE user_id = #{userId} AND role_code = #{roleCode}")
    int deleteRole(@Param("userId") long userId, @Param("roleCode") String roleCode);

    @Select("SELECT user_id FROM user_role WHERE role_code = #{roleCode}")
    List<Long> selectUserIdsByRole(@Param("roleCode") String roleCode);

    // Serialize removal and disabling of system administrators before any snapshot reads.
    @Select("SELECT user_id FROM user_role WHERE role_code = 'SYSTEM_ADMIN' ORDER BY user_id FOR UPDATE")
    List<Long> lockSystemAdmins();

    @Select("SELECT COUNT(DISTINCT ur.user_id) FROM user_role ur JOIN user_account u ON u.id = ur.user_id WHERE ur.role_code = 'SYSTEM_ADMIN' AND u.status = 'ACTIVE' AND ur.user_id != #{excludeUserId}")
    long countOtherActiveAdmins(@Param("excludeUserId") long excludeUserId);
}
