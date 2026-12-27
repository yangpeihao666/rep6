package com.sky.mes.config;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.sky.mes.common.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Keycloak OIDC access token 校验（RS256 + JWKS），零新增依赖实现。
 *
 * 为什么不用 spring-boot-starter-oauth2-resource-server / Nimbus：
 * 本机 Maven 离线仓库未缓存 spring-security oauth2 与 nimbus-jose-jwt，
 * 引入会让离线编译直接失败（与 pom 里 validation starter 同一约束）；
 * RS256 验签用 JDK java.security 即可，JWKS 拉取/解析复用已有 fastjson。
 * 校验项不打折：alg 必须 RS256（防 none/HS256 混淆）、kid 命中 JWKS 公钥验签、
 * iss 与配置严格相等、exp/nbf 带 60 秒时钟偏移、配置了 audience 时 aud 必须包含。
 * JWKS 缓存 10 分钟；遇到未知 kid 立即刷新一次（Keycloak 轮换密钥时自愈）。
 *
 * 开关关闭（默认）时本类不参与：AuthInterceptor 只走原本地 JWT，行为不变。
 * 开启但 issuer 未配置则启动失败，避免配错了还以为 SSO 在生效。
 */
@Slf4j
@Component
public class OidcTokenVerifier {

    private static final long CLOCK_SKEW_SECONDS = 60L;
    private static final long JWKS_CACHE_MILLIS = 10L * 60L * 1000L;

    private final MesProperties properties;

    /** kid -&gt; RSA 公钥缓存；volatile + 同步刷新，读多写少。 */
    private volatile Map<String, RSAPublicKey> keyCache = new HashMap<>();
    private volatile long keyCacheAt = 0L;

    public OidcTokenVerifier(MesProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void checkConfig() {
        MesProperties.Oidc oidc = properties.getOidc();
        if (oidc.isEnabled() && isBlank(oidc.getIssuerUri())) {
            throw new IllegalStateException(
                    "OIDC 已开启但未配置 issuer（MES_OIDC_ISSUER_URI / OIDC_ISSUER_URI），拒绝启动："
                            + "例 http://localhost:8180/auth/realms/sky-group");
        }
        if (oidc.isEnabled()) {
            log.info("OIDC 单点登录已开启：issuer={} jwks={} clientId={}",
                    oidc.getIssuerUri(), jwksUri(), oidc.getClientId());
        }
    }

    public boolean isEnabled() {
        return properties.getOidc().isEnabled();
    }

    /**
     * 未验签地窥探 payload 的 iss，只用于分流（本地 token 无 iss / OIDC token 有 iss）。
     * 窥探结果不可信：分流后 OIDC 路径仍做完整验签，伪造 iss 过不了签名。
     * 解析失败返回 null，按本地 token 处理（本地校验会拒绝）。
     */
    public String peekIssuer(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) {
                return null;
            }
            JSONObject payload = JSON.parseObject(
                    new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8));
            return payload == null ? null : payload.getString("iss");
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 完整校验并返回 claims；任何一项不过抛 BizException（拦截器转 401）。 */
    public OidcClaims verify(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new BizException("统一登录凭证格式无效，请重新登录");
        }
        JSONObject header = decodeJson(parts[0]);
        JSONObject payload = decodeJson(parts[1]);
        if (!"RS256".equals(header.getString("alg"))) {
            throw new BizException("统一登录凭证签名算法不被接受，请重新登录");
        }
        String kid = header.getString("kid");
        RSAPublicKey key = findKey(kid);
        if (key == null) {
            throw new BizException("统一登录凭证签名密钥未知，请重新登录");
        }
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initVerify(key);
            signature.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            if (!signature.verify(Base64.getUrlDecoder().decode(parts[2]))) {
                throw new BizException("统一登录凭证签名无效，请重新登录");
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("统一登录凭证签名无效，请重新登录");
        }
        validateClaims(payload);
        return OidcClaims.fromPayload(payload, properties.getOidc().getClientId());
    }

    private void validateClaims(JSONObject payload) {
        MesProperties.Oidc oidc = properties.getOidc();
        String issuer = payload.getString("iss");
        if (issuer == null || !issuer.equals(trimTrailingSlash(oidc.getIssuerUri()))) {
            throw new BizException("统一登录凭证签发方不匹配，请重新登录");
        }
        long nowSeconds = System.currentTimeMillis() / 1000L;
        Long exp = payload.getLong("exp");
        if (exp == null || nowSeconds > exp + CLOCK_SKEW_SECONDS) {
            throw new BizException("统一登录已过期，请重新登录");
        }
        Long nbf = payload.getLong("nbf");
        if (nbf != null && nowSeconds + CLOCK_SKEW_SECONDS < nbf) {
            throw new BizException("统一登录凭证尚未生效，请稍后重试");
        }
        // aud 仅在显式配置时校验：Keycloak 默认 access token aud 常为 account，
        // 需在门户侧给 mes client 加 audience mapper 后再配 MES_OIDC_AUDIENCE=mes 收紧。
        if (!isBlank(oidc.getAudience())) {
            Object aud = payload.get("aud");
            boolean ok = false;
            if (aud instanceof String) {
                ok = oidc.getAudience().equals(aud);
            } else if (aud instanceof JSONArray) {
                ok = ((JSONArray) aud).contains(oidc.getAudience());
            }
            if (!ok) {
                throw new BizException("统一登录凭证受众不匹配，请重新登录");
            }
        }
    }

    private RSAPublicKey findKey(String kid) {
        if (kid == null) {
            return null;
        }
        RSAPublicKey key = cachedKeys(false).get(kid);
        if (key == null) {
            // 未知 kid 可能是密钥轮换：强制刷新一次再查，仍无才拒绝
            key = cachedKeys(true).get(kid);
        }
        return key;
    }

    private Map<String, RSAPublicKey> cachedKeys(boolean forceRefresh) {
        long now = System.currentTimeMillis();
        if (!forceRefresh && !keyCache.isEmpty() && now - keyCacheAt < JWKS_CACHE_MILLIS) {
            return keyCache;
        }
        synchronized (this) {
            if (!forceRefresh && !keyCache.isEmpty()
                    && System.currentTimeMillis() - keyCacheAt < JWKS_CACHE_MILLIS) {
                return keyCache;
            }
            Map<String, RSAPublicKey> fresh = fetchJwks();
            if (!fresh.isEmpty()) {
                keyCache = fresh;
                keyCacheAt = System.currentTimeMillis();
            }
            return keyCache;
        }
    }

    /** 拉 JWKS 并把 RSA 公钥（kty=RSA, n/e）转成 RSAPublicKey；失败保留旧缓存。 */
    private Map<String, RSAPublicKey> fetchJwks() {
        Map<String, RSAPublicKey> keys = new HashMap<>();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(jwksUri()).openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setRequestProperty("Accept", "application/json");
            if (conn.getResponseCode() != 200) {
                log.warn("拉取 JWKS 失败 HTTP {}：{}", conn.getResponseCode(), jwksUri());
                return keys;
            }
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    body.append(line);
                }
            }
            JSONObject jwks = JSON.parseObject(body.toString());
            JSONArray array = jwks == null ? null : jwks.getJSONArray("keys");
            if (array != null) {
                for (int i = 0; i < array.size(); i++) {
                    JSONObject jwk = array.getJSONObject(i);
                    if (jwk == null || !"RSA".equals(jwk.getString("kty"))) {
                        continue;
                    }
                    String kid = jwk.getString("kid");
                    String n = jwk.getString("n");
                    String e = jwk.getString("e");
                    if (kid == null || n == null || e == null) {
                        continue;
                    }
                    BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(n));
                    BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(e));
                    keys.put(kid, (RSAPublicKey) KeyFactory.getInstance("RSA")
                            .generatePublic(new RSAPublicKeySpec(modulus, exponent)));
                }
            }
        } catch (Exception ex) {
            log.warn("拉取 JWKS 异常（保留旧缓存）：{}", ex.getMessage());
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return keys;
    }

    /** JWKS 地址：显式配置优先，否则按 Keycloak 约定 issuer + /protocol/openid-connect/certs。 */
    String jwksUri() {
        MesProperties.Oidc oidc = properties.getOidc();
        if (!isBlank(oidc.getJwksUri())) {
            return oidc.getJwksUri().trim();
        }
        return trimTrailingSlash(oidc.getIssuerUri()) + "/protocol/openid-connect/certs";
    }

    /** 测试注入公钥缓存用（单测不连真实 Keycloak）。 */
    void putKeyForTest(String kid, RSAPublicKey key) {
        Map<String, RSAPublicKey> copy = new HashMap<>(keyCache);
        copy.put(kid, key);
        keyCache = copy;
        keyCacheAt = System.currentTimeMillis();
    }

    private JSONObject decodeJson(String base64Url) {
        try {
            JSONObject json = JSON.parseObject(
                    new String(Base64.getUrlDecoder().decode(base64Url), StandardCharsets.UTF_8));
            if (json == null) {
                throw new BizException("统一登录凭证格式无效，请重新登录");
            }
            return json;
        } catch (BizException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new BizException("统一登录凭证格式无效，请重新登录");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String trimTrailingSlash(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
