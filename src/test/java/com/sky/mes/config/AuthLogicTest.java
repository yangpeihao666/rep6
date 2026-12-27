package com.sky.mes.config;

import com.sky.mes.common.PasswordHasher;
import com.sky.mes.common.Permissions;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** 权限矩阵 / OIDC 角色映射与交集 / PBKDF2。 */
class AuthLogicTest {
    @Test void permissionMatrix() {
        assertTrue(Permissions.has("ADMIN", Permissions.QUALITY_WRITE));
        assertTrue(Permissions.has("PRODUCTION_MANAGER", Permissions.PLAN_APPROVE));
        assertFalse(Permissions.has("PRODUCTION_MANAGER", Permissions.QUALITY_WRITE)); // 职责分离
        assertTrue(Permissions.has("OPERATOR", Permissions.WORKORDER_WRITE));
        assertFalse(Permissions.has("OPERATOR", Permissions.MASTER_WRITE));
        assertTrue(Permissions.has("QUALITY", Permissions.QUALITY_WRITE));
        assertFalse(Permissions.has("QUALITY", Permissions.WORKORDER_WRITE));
        assertTrue(Permissions.has("READONLY", Permissions.REPORT_READ));
        assertFalse(Permissions.has("READONLY", Permissions.PLAN_WRITE));
        // 多角色取并集
        assertTrue(Permissions.has(Arrays.asList("OPERATOR", "QUALITY"), Permissions.QUALITY_WRITE));
    }
    @Test void oidcMappingAndIntersection() {
        List<String> token = OidcRoleMapping.mapRoles(new HashSet<>(Arrays.asList(
                "production-manager", "operator", "cashier")));
        assertEquals(Arrays.asList("PRODUCTION_MANAGER", "OPERATOR"), token);
        assertEquals(Collections.singletonList("OPERATOR"),
                OidcRoleMapping.intersect(Arrays.asList("OPERATOR", "QUALITY"), token));
        assertTrue(OidcRoleMapping.intersect(Collections.singletonList("QUALITY"), token).isEmpty());
        assertEquals(Collections.singletonList("READONLY"),
                OidcRoleMapping.mapRoles(Collections.singleton("executive-readonly")));
    }
    @Test void passwordHasherRoundTrip() {
        String hash = PasswordHasher.hash("Mes@123456");
        assertTrue(PasswordHasher.matches("Mes@123456", hash));
        assertFalse(PasswordHasher.matches("wrong", hash));
        assertFalse(PasswordHasher.matches("Mes@123456", "bad-format"));
    }
}
