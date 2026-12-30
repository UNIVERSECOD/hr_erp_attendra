CREATE TABLE application_errors (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL REFERENCES tenants(id),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    source VARCHAR(24) NOT NULL,
    operation VARCHAR(180) NOT NULL,
    message VARCHAR(500) NOT NULL,
    http_status INTEGER,
    error_code VARCHAR(100),
    location VARCHAR(240),
    device_config_id BIGINT,
    employee_id BIGINT,
    actor_id BIGINT,
    reference VARCHAR(100)
);
CREATE INDEX idx_application_errors_tenant_time ON application_errors (tenant_id, occurred_at DESC, id DESC);
CREATE UNIQUE INDEX uq_application_errors_reference ON application_errors (tenant_id, source, reference);

-- Earlier removal failures have a tenant and a last-attempt time (retry is scheduled one minute later).
INSERT INTO application_errors (tenant_id,occurred_at,source,operation,message,device_config_id,employee_id,reference)
SELECT tenant_id, (next_attempt_at - INTERVAL '1 minute') AT TIME ZONE 'Asia/Baku', 'DEVICE',
       'Əməkdaşın terminaldan silinməsi',
       CASE WHEN last_error = 'Cihaz offline-dır; avtomatik təkrar gözlənilir' THEN last_error
            ELSE 'Əvvəlki silinmə cəhdi tamamlanmadı, təkrar gözlənilir.' END,
       device_config_id, employee_id, 'removal-job-' || id
FROM employee_device_removal_jobs WHERE NOT completed AND attempts > 0 AND next_attempt_at IS NOT NULL;
