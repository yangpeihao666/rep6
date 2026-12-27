package com.sky.mes.common;

import java.util.*;

/**
 * 角色 -> 权限码矩阵（代码内维护，可审计可单测，同 ERP 口径）。
 * 角色：ADMIN 管理员 / PRODUCTION_MANAGER 生产经理 / OPERATOR 操作工 /
 * QUALITY 质检 / READONLY 只读（高管）。权限后端强制，前端菜单显隐用同一套码。
 */
public final class Permissions {
    public static final String DASHBOARD_READ = "dashboard:read";
    public static final String MASTER_READ = "master:read";
    public static final String MASTER_WRITE = "master:write";
    public static final String PLAN_READ = "plan:read";
    public static final String PLAN_WRITE = "plan:write";
    public static final String PLAN_APPROVE = "plan:approve";
    public static final String WORKORDER_READ = "workorder:read";
    public static final String WORKORDER_WRITE = "workorder:write";
    public static final String QUALITY_READ = "quality:read";
    public static final String QUALITY_WRITE = "quality:write";
    public static final String TRACE_READ = "trace:read";
    public static final String REPORT_READ = "report:read";
    public static final String INTEGRATION_READ = "integration:read";
    public static final String INTEGRATION_WRITE = "integration:write";

    private static final Map<String, Set<String>> ROLE_PERMISSIONS = new HashMap<>();
    static {
        Set<String> all = new HashSet<>(Arrays.asList(DASHBOARD_READ, MASTER_READ, MASTER_WRITE,
                PLAN_READ, PLAN_WRITE, PLAN_APPROVE, WORKORDER_READ, WORKORDER_WRITE,
                QUALITY_READ, QUALITY_WRITE, TRACE_READ, REPORT_READ, INTEGRATION_READ, INTEGRATION_WRITE));
        ROLE_PERMISSIONS.put("ADMIN", all);
        // 生产经理：计划全流程+主数据+工单调度+报表+集成，不做质检判定（职责分离）
        ROLE_PERMISSIONS.put("PRODUCTION_MANAGER", new HashSet<>(Arrays.asList(DASHBOARD_READ,
                MASTER_READ, MASTER_WRITE, PLAN_READ, PLAN_WRITE, PLAN_APPROVE,
                WORKORDER_READ, WORKORDER_WRITE, QUALITY_READ, TRACE_READ, REPORT_READ,
                INTEGRATION_READ, INTEGRATION_WRITE)));
        // 操作工：看计划/工艺，执行工单（投料/工序/报工），不改主数据不判质检
        ROLE_PERMISSIONS.put("OPERATOR", new HashSet<>(Arrays.asList(DASHBOARD_READ,
                MASTER_READ, PLAN_READ, WORKORDER_READ, WORKORDER_WRITE, QUALITY_READ, TRACE_READ)));
        // 质检：判定/留样/追溯，不动计划与工单执行
        ROLE_PERMISSIONS.put("QUALITY", new HashSet<>(Arrays.asList(DASHBOARD_READ,
                MASTER_READ, PLAN_READ, WORKORDER_READ, QUALITY_READ, QUALITY_WRITE,
                TRACE_READ, REPORT_READ)));
        // 只读：全部读权限，零写
        ROLE_PERMISSIONS.put("READONLY", new HashSet<>(Arrays.asList(DASHBOARD_READ,
                MASTER_READ, PLAN_READ, WORKORDER_READ, QUALITY_READ, TRACE_READ,
                REPORT_READ, INTEGRATION_READ)));
    }
    private Permissions() {}
    public static boolean has(List<String> roles, String permission) {
        if (roles == null) return false;
        for (String r : roles) {
            Set<String> s = ROLE_PERMISSIONS.get(r);
            if (s != null && s.contains(permission)) return true;
        }
        return false;
    }
    public static boolean has(String role, String permission) {
        return has(Collections.singletonList(role), permission);
    }
}
