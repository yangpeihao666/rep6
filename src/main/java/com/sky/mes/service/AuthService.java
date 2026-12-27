package com.sky.mes.service;

import com.sky.mes.common.*;
import com.sky.mes.config.JwtUtil;
import com.sky.mes.mapper.MesMapper;
import org.springframework.stereotype.Service;

import java.util.Map;

/** 本地账密登录：PBKDF2 校验（同 ERP），成功签发本地 JWT。OIDC 路径见拦截器。 */
@Service
public class AuthService {
    private final MesMapper mapper;
    private final JwtUtil jwtUtil;
    public AuthService(MesMapper mapper, JwtUtil jwtUtil) { this.mapper = mapper; this.jwtUtil = jwtUtil; }

    public Map<String, Object> login(Map<String, Object> body) {
        String username = R.requireText(body, "username", "用户名");
        String password = R.str(body, "password");
        Map<String, Object> user = mapper.userByUsername(username);
        // 用户不存在与密码错误同提示，防账号枚举
        if (user == null || !PasswordHasher.matches(password, R.str(user, "passwordHash"))) {
            throw new BizException("用户名或密码错误");
        }
        if (R.int0(user, "status") != 1) throw new BizException("账号已停用，请联系管理员");
        CurrentUser cu = new CurrentUser(R.lng(user, "id"), username,
                R.str(user, "displayName"), CurrentUser.parseRoles(R.str(user, "roles")));
        return R.of("token", jwtUtil.createToken(cu), "user", userView(cu));
    }
    public Map<String, Object> me() { return userView(CurrentUser.get()); }
    static Map<String, Object> userView(CurrentUser u) {
        return R.of("username", u.getUsername(), "displayName", u.getDisplayName(), "roles", u.getRoles());
    }
}
