package com.sky.mes.config;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import lombok.Data;

import java.util.LinkedHashSet;
import java.util.Set;

/** Keycloak access token claims（验签通过后构造）：realm_access + resource_access.<clientId> 角色合并。 */
@Data
public class OidcClaims {
    private String subject;
    private String preferredUsername;
    private String name;
    private Set<String> roles = new LinkedHashSet<>();

    public static OidcClaims fromPayload(JSONObject payload, String clientId) {
        OidcClaims c = new OidcClaims();
        c.setSubject(payload.getString("sub"));
        c.setPreferredUsername(trim(payload.getString("preferred_username")));
        c.setName(trim(payload.getString("name")));
        JSONObject realm = payload.getJSONObject("realm_access");
        if (realm != null) add(c.getRoles(), realm.getJSONArray("roles"));
        JSONObject res = payload.getJSONObject("resource_access");
        if (res != null && clientId != null) {
            JSONObject client = res.getJSONObject(clientId);
            if (client != null) add(c.getRoles(), client.getJSONArray("roles"));
        }
        return c;
    }
    private static void add(Set<String> target, JSONArray arr) {
        if (arr == null) return;
        for (int i = 0; i < arr.size(); i++) {
            String r = trim(arr.getString(i));
            if (r != null) target.add(r);
        }
    }
    private static String trim(String v) {
        return v == null || v.trim().isEmpty() ? null : v.trim();
    }
}
