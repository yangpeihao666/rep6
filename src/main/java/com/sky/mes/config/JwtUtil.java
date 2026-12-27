package com.sky.mes.config;

import com.sky.mes.common.BizException;
import com.sky.mes.common.CurrentUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

/** 本地 JWT 签发/解析（HS256），claims 带 userId/displayName/roles；密钥为空拒绝启动。 */
@Component
public class JwtUtil {
    private final MesProperties properties;
    public JwtUtil(MesProperties properties) { this.properties = properties; }

    @PostConstruct
    public void checkSecret() {
        String secret = properties.getJwt().getSecret();
        if (secret == null || secret.trim().length() < 16) {
            throw new IllegalStateException("MES_JWT_SECRET 未设置或过短（至少16字符），拒绝启动");
        }
    }
    public String createToken(CurrentUser user) {
        long now = System.currentTimeMillis();
        return Jwts.builder().setSubject(user.getUsername())
                .claim("userId", user.getUserId())
                .claim("displayName", user.getDisplayName())
                .claim("roles", String.join(",", user.getRoles()))
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + properties.getJwt().getTtlMillis()))
                .signWith(SignatureAlgorithm.HS256,
                        properties.getJwt().getSecret().getBytes(StandardCharsets.UTF_8))
                .compact();
    }
    public CurrentUser parseToken(String token) {
        try {
            Claims c = Jwts.parser()
                    .setSigningKey(properties.getJwt().getSecret().getBytes(StandardCharsets.UTF_8))
                    .parseClaimsJws(token).getBody();
            Number uid = c.get("userId", Number.class);
            List<String> roles = CurrentUser.parseRoles(c.get("roles", String.class));
            if (roles.isEmpty()) throw new BizException("登录已过期或凭证无效，请重新登录");
            return new CurrentUser(uid == null ? null : uid.longValue(), c.getSubject(),
                    c.get("displayName", String.class), roles);
        } catch (BizException e) { throw e; }
        catch (RuntimeException e) { throw new BizException("登录已过期或凭证无效，请重新登录"); }
    }
}
