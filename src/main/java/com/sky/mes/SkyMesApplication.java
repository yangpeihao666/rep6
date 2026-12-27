package com.sky.mes;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 中央厨房 MES 启动类（端口 8084）。
 * 定位：生产执行系统——管计划拆批、工单、投料、工序/CCP、质检、批次谱系；
 * 不管配方主数据（订货）、库存账本（ERP 中央仓 WH-CENTRAL）、钱（财务）。
 * 单模块分包同 ERP：controller/service/mapper/domain/config/integration。
 */
@SpringBootApplication
@MapperScan("com.sky.mes.mapper")
@EnableScheduling // Outbox 发布器需要定时任务
public class SkyMesApplication {
    public static void main(String[] args) {
        SpringApplication.run(SkyMesApplication.class, args);
    }
}
