package com.sky.mes.config;

import java.util.*;

/**
 * 集团 realm role -> MES 本地角色映射（纯逻辑可单测）。
 * production-manager->PRODUCTION_MANAGER / operator->OPERATOR / quality->QUALITY /
 * group-admin->ADMIN / executive-readonly->READONLY；其余集团角色在 MES 无职责，不映射。
 * 多角色全映射（MES 本地亦多角色），有效角色再与本地取交集（OidcUserMapper）。
 */
public final class OidcRoleMapping {
    private static final Map<String, String> MAPPING = new LinkedHashMap<>();
    static {
        MAPPING.put("group-admin", "ADMIN");
        MAPPING.put("production-manager", "PRODUCTION_MANAGER");
        MAPPING.put("operator", "OPERATOR");
        MAPPING.put("quality", "QUALITY");
        MAPPING.put("executive-readonly", "READONLY");
    }
    private OidcRoleMapping() {}
    /** 令牌角色映射出的本地角色集合（去重保序）。 */
    public static List<String> mapRoles(Set<String> realmRoles) {
        List<String> out = new ArrayList<>();
        if (realmRoles == null) return out;
        for (Map.Entry<String, String> e : MAPPING.entrySet()) {
            if (realmRoles.contains(e.getKey()) && !out.contains(e.getValue())) out.add(e.getValue());
        }
        return out;
    }
    /** 有效角色 = 本地 ∩ 令牌：两边都授予才生效，防任一边单独扩权。 */
    public static List<String> intersect(List<String> localRoles, List<String> tokenRoles) {
        List<String> out = new ArrayList<>();
        if (localRoles == null || tokenRoles == null) return out;
        for (String r : localRoles) if (tokenRoles.contains(r) && !out.contains(r)) out.add(r);
        return out;
    }
}
