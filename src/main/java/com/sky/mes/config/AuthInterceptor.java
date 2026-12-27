package com.sky.mes.config;

import com.alibaba.fastjson.JSON;
import com.sky.mes.common.CurrentUser;
import com.sky.mes.common.Permissions;
import com.sky.mes.common.RequirePermission;
import com.sky.mes.common.Result;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 认证+授权拦截器：Bearer token 分流本地 JWT（无 iss）/ Keycloak OIDC（带 iss，开关开时），
 * 再按 @RequirePermission 与 Permissions 矩阵强制校验（无 token 401、无权限 403，信封同 ERP）。
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {
    private final JwtUtil jwtUtil;
    private final OidcTokenVerifier oidcTokenVerifier;
    private final OidcUserMapper oidcUserMapper;
    public AuthInterceptor(JwtUtil jwtUtil, OidcTokenVerifier oidcTokenVerifier, OidcUserMapper oidcUserMapper) {
        this.jwtUtil = jwtUtil; this.oidcTokenVerifier = oidcTokenVerifier; this.oidcUserMapper = oidcUserMapper;
    }
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod)) return true;
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) return reject(response, 401, "未登录，请先登录");
        String token = header.substring(7).trim();
        CurrentUser user;
        try {
            if (oidcTokenVerifier.isEnabled() && oidcTokenVerifier.peekIssuer(token) != null) {
                user = oidcUserMapper.toCurrentUser(oidcTokenVerifier.verify(token));
            } else {
                user = jwtUtil.parseToken(token);
            }
        } catch (RuntimeException e) {
            return reject(response, 401, e.getMessage());
        }
        RequirePermission required = ((HandlerMethod) handler).getMethodAnnotation(RequirePermission.class);
        if (required != null && !Permissions.has(user.getRoles(), required.value())) {
            return reject(response, 403, "当前角色无此操作权限：" + required.value());
        }
        CurrentUser.set(user);
        return true;
    }
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        CurrentUser.clear();
    }
    private boolean reject(HttpServletResponse response, int status, String msg) throws Exception {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(JSON.toJSONString(Result.error(msg)));
        return false;
    }
}
