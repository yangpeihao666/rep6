package com.sky.mes.config;

import com.sky.mes.common.BizException;
import com.sky.mes.common.CurrentUser;
import com.sky.mes.common.R;
import com.sky.mes.mapper.MesMapper;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * OIDC claims -> MES 当前用户。口径（不扩大权限）：
 * preferred_username 必须在 MES 建档（未建档拒绝，不开虚拟用户——工单/质检审计须落到人）；
 * 本地停用拒绝；有效角色 = 本地角色 ∩ 令牌映射角色，交集为空拒绝并提示对齐。
 */
@Component
public class OidcUserMapper {
    private final MesMapper mapper;
    public OidcUserMapper(MesMapper mapper) { this.mapper = mapper; }

    public CurrentUser toCurrentUser(OidcClaims claims) {
        String username = claims.getPreferredUsername();
        if (username == null) throw new BizException("统一登录凭证缺少 preferred_username，请联系管理员");
        Map<String, Object> local = mapper.userByUsername(username);
        if (local == null) throw new BizException("账号 " + username + " 未在 MES 建档，请联系管理员开通");
        if (R.int0(local, "status") != 1) throw new BizException("MES 本地账号已停用，请联系管理员");
        List<String> tokenRoles = OidcRoleMapping.mapRoles(claims.getRoles());
        List<String> effective = OidcRoleMapping.intersect(
                CurrentUser.parseRoles(R.str(local, "roles")), tokenRoles);
        if (effective.isEmpty()) {
            throw new BizException("统一登录角色与 MES 本地角色无交集（令牌映射=" + tokenRoles
                    + "，本地=" + R.str(local, "roles") + "），请联系管理员对齐");
        }
        String display = R.str(local, "displayName");
        return new CurrentUser(R.lng(local, "id"), username,
                display != null ? display : claims.getName(), effective);
    }
}
