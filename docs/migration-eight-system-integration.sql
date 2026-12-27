-- 八系统联动补强迁移（存量库执行一次；全新库直接跑 schema.sql 已含这些列）
-- mes_demand.requisition_number：订货取消按单号定位需求冲减
-- mes_outbox.next_attempt_at/last_error：发布退避封顶与死信排查
-- mes_exception.next_retry_at：异常队列自动重试调度（退避封顶）
ALTER TABLE mes_demand ADD (requisition_number VARCHAR2(128));
ALTER TABLE mes_outbox ADD (next_attempt_at TIMESTAMP, last_error VARCHAR2(1000));
ALTER TABLE mes_exception ADD (next_retry_at TIMESTAMP);
COMMIT;
