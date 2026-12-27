package com.sky.mes.common;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 当前登录用户（JWT/OIDC 拦截器解析后放 ThreadLocal）。
 * 与 ERP 单角色不同：MES 用户可多角色（roles[]），权限取并集；
 * OIDC 路径有效角色 = 本地角色 ∩ 令牌映射角色（见 OidcUserMapper）。
 */
@Data
@AllArgsConstructor
public class CurrentUser {
    private Long userId;
    private String username;
    private String displayName;
    private List<String> roles;

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();
    public static void set(CurrentUser u) { HOLDER.set(u); }
    public static CurrentUser get() {
        CurrentUser u = HOLDER.get();
        if (u == null) throw new BizException("未登录或登录已过期");
        return u;
    }
    public static void clear() { HOLDER.remove(); }
    public boolean hasRole(String role) { return roles != null && roles.contains(role); }
    public boolean isAdmin() { return hasRole("ADMIN"); }
    /** 角色 CSV <-> List 互转（mes_user.roles 逗号分隔存储）。 */
    public static List<String> parseRoles(String csv) {
        List<String> out = new ArrayList<>();
        if (csv != null) for (String r : csv.split(",")) {
            String t = r.trim(); if (!t.isEmpty()) out.add(t);
        }
        return out;
    }
}
