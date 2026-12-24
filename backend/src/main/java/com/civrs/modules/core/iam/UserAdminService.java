package com.civrs.modules.core.iam;

import com.civrs.modules.core.iam.IamDtos;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.civrs.common.api.PageResult;
import com.civrs.common.exception.BizException;
import com.civrs.common.util.PageRules;
import com.civrs.common.util.TimeUtil;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class UserAdminService {
    private final UserAccountMapper userMapper;
    private final UserRoleMapper roleMapper;
    public UserAdminService(UserAccountMapper userMapper, UserRoleMapper roleMapper) { this.userMapper = userMapper; this.roleMapper = roleMapper; }

    public PageResult<IamDtos.UserAdminVO> list(long page, long pageSize, String keyword, String role, String status) {
        PageRules.check(page, pageSize);
        List<Long> roleUserIds = null;
        if (role != null && !role.isBlank()) {
            roleUserIds = roleMapper.selectUserIdsByRole(role);
            if (roleUserIds.isEmpty()) return PageResult.of(List.of(), page, pageSize, 0);
        }
        LambdaQueryWrapper<UserAccount> qw = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) qw.and(w -> w.like(UserAccount::getAccount, keyword).or().like(UserAccount::getName, keyword).or().like(UserAccount::getCampusId, keyword));
        qw.in(roleUserIds != null, UserAccount::getId, roleUserIds);
        qw.eq(status != null && !status.isBlank(), UserAccount::getStatus, status);
        qw.orderByDesc(UserAccount::getCreatedAt, UserAccount::getId);
        var result = userMapper.selectPage(new Page<>(page, pageSize), qw);
        List<IamDtos.UserAdminVO> items = result.getRecords().stream().map(this::toVo).toList();
        return PageResult.of(items, page, pageSize, result.getTotal());
    }

    @Transactional
    public IamDtos.UserAdminVO updateStatus(long id, IamDtos.StatusPatch req) {
        roleMapper.lockSystemAdmins();
        UserAccount cur = mustExist(id);
        if (!cur.getVersion().equals(req.version())) throw versionConflict();
        boolean removingActiveAdmin = "ACTIVE".equals(cur.getStatus()) && "DISABLED".equals(req.status()) && roleMapper.selectRoles(id).contains("SYSTEM_ADMIN");
        if (removingActiveAdmin && roleMapper.countOtherActiveAdmins(id) == 0) throw BizException.conflict("LAST_SYSTEM_ADMIN", "至少需要保留一名启用状态的系统管理员");
        UpdateWrapper<UserAccount> uw = new UpdateWrapper<>();
        uw.eq("id", id).eq("version", req.version()).set("status", req.status()).set("version", cur.getVersion() + 1).set("updated_at", TimeUtil.now());
        if (userMapper.update(null, uw) != 1) throw versionConflict();
        return toVo(userMapper.selectById(id));
    }

    @Transactional
    public IamDtos.UserAdminVO updateRoles(long id, IamDtos.RolesPut req) {
        roleMapper.lockSystemAdmins();
        UserAccount cur = mustExist(id);
        if (!cur.getVersion().equals(req.version())) throw versionConflict();
        Set<String> newRoles = new TreeSet<>(req.roles());
        List<String> oldRoles = roleMapper.selectRoles(id);
        boolean losesAdmin = "ACTIVE".equals(cur.getStatus()) && oldRoles.contains("SYSTEM_ADMIN") && !newRoles.contains("SYSTEM_ADMIN");
        if (losesAdmin && roleMapper.countOtherActiveAdmins(id) == 0) throw BizException.conflict("LAST_SYSTEM_ADMIN", "不能移除最后一名系统管理员");
        roleMapper.deleteByUserId(id);
        for (String r : newRoles) roleMapper.insertRole(id, r);
        UpdateWrapper<UserAccount> uw = new UpdateWrapper<>();
        uw.eq("id", id).eq("version", req.version()).set("version", cur.getVersion() + 1).set("updated_at", TimeUtil.now());
        if (userMapper.update(null, uw) != 1) throw versionConflict();
        return toVo(userMapper.selectById(id));
    }

    public UserAccount mustExist(long id) {
        UserAccount u = userMapper.selectById(id);
        if (u == null) throw BizException.notFound("RESOURCE_NOT_FOUND", "用户不存在");
        return u;
    }
    private BizException versionConflict() { return BizException.conflict("VERSION_CONFLICT", "用户资料已被他人修改，请刷新后重试"); }
    private IamDtos.UserAdminVO toVo(UserAccount u) {
        return new IamDtos.UserAdminVO(String.valueOf(u.getId()), u.getAccount(), u.getName(), u.getCampusId(), u.getCampusIdentity(),
                roleMapper.selectRoles(u.getId()), u.getStatus(), u.getVersion(), TimeUtil.iso(u.getCreatedAt()));
    }
}
