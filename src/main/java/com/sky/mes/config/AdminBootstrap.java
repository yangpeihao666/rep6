package com.sky.mes.config;

import com.sky.mes.common.PasswordHasher;
import com.sky.mes.common.R;
import com.sky.mes.mapper.MesMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** 管理员初始化：环境变量 MES_ADMIN_USERNAME/PASSWORD，仅库中无 ADMIN 时创建一次（同 ERP）。 */
@Slf4j
@Component
public class AdminBootstrap implements ApplicationRunner {
    private final MesMapper mapper;
    private final MesProperties properties;
    public AdminBootstrap(MesMapper mapper, MesProperties properties) {
        this.mapper = mapper; this.properties = properties;
    }
    @Override
    public void run(ApplicationArguments args) {
        String username = properties.getAdminBootstrap().getUsername();
        String password = properties.getAdminBootstrap().getPassword();
        if (username == null || username.isEmpty() || password == null || password.isEmpty()) {
            log.warn("未设置 MES_ADMIN_USERNAME/MES_ADMIN_PASSWORD，跳过管理员初始化");
            return;
        }
        if (mapper.countAdmin() > 0) { log.info("库中已有 ADMIN，跳过管理员初始化"); return; }
        mapper.insertUser(R.of("id", mapper.nextId(), "username", username,
                "passwordHash", PasswordHasher.hash(password), "displayName", "系统管理员",
                "roles", "ADMIN", "status", 1));
        log.info("已按环境变量初始化管理员账号：{}", username);
    }
}
