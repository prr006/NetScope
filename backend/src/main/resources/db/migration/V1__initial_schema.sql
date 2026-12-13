CREATE TABLE monitored_target (
  id UUID PRIMARY KEY, name VARCHAR(120) NOT NULL, type VARCHAR(10) NOT NULL CHECK (type IN ('HTTP','TCP')),
  url VARCHAR(2048), hostname VARCHAR(253), port INTEGER, http_method VARCHAR(8) NOT NULL DEFAULT 'GET',
  expected_status_min INTEGER NOT NULL DEFAULT 200, expected_status_max INTEGER NOT NULL DEFAULT 399,
  connection_timeout_ms INTEGER NOT NULL CHECK (connection_timeout_ms BETWEEN 100 AND 30000), request_timeout_ms INTEGER NOT NULL CHECK (request_timeout_ms BETWEEN 100 AND 60000), interval_seconds INTEGER NOT NULL CHECK (interval_seconds BETWEEN 10 AND 86400),
  enabled BOOLEAN NOT NULL DEFAULT TRUE, current_status VARCHAR(10) NOT NULL DEFAULT 'UNKNOWN' CHECK (current_status IN ('UP','DOWN','UNKNOWN')),
  last_checked_at TIMESTAMPTZ, last_response_ms BIGINT, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
  CONSTRAINT target_kind_config CHECK ((type='HTTP' AND url IS NOT NULL AND hostname IS NULL AND port IS NULL) OR (type='TCP' AND hostname IS NOT NULL AND port BETWEEN 1 AND 65535 AND url IS NULL)),
  CONSTRAINT target_http_codes CHECK (expected_status_min BETWEEN 100 AND 599 AND expected_status_max BETWEEN expected_status_min AND 599)
);
CREATE INDEX idx_target_enabled ON monitored_target(enabled, last_checked_at);
CREATE UNIQUE INDEX idx_target_http_url_unique ON monitored_target(url) WHERE url IS NOT NULL;
CREATE UNIQUE INDEX idx_target_tcp_endpoint_unique ON monitored_target(hostname, port) WHERE hostname IS NOT NULL;
CREATE TABLE monitoring_result (
  id UUID PRIMARY KEY, target_id UUID NOT NULL REFERENCES monitored_target(id) ON DELETE CASCADE,
  status VARCHAR(10) NOT NULL CHECK (status IN ('UP','DOWN')), response_time_ms BIGINT NOT NULL CHECK (response_time_ms >= 0),
  http_status INTEGER, error_message VARCHAR(500), checked_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_result_target_time ON monitoring_result(target_id, checked_at DESC);
CREATE INDEX idx_result_time ON monitoring_result(checked_at DESC);
CREATE TABLE incident (
  id UUID PRIMARY KEY, target_id UUID NOT NULL REFERENCES monitored_target(id) ON DELETE CASCADE,
  status VARCHAR(10) NOT NULL CHECK (status IN ('ACTIVE','RESOLVED')), failure_reason VARCHAR(500) NOT NULL,
  started_at TIMESTAMPTZ NOT NULL, resolved_at TIMESTAMPTZ,
  CONSTRAINT incident_resolution_state CHECK ((status='ACTIVE' AND resolved_at IS NULL) OR (status='RESOLVED' AND resolved_at IS NOT NULL))
);
CREATE INDEX idx_incident_status_started ON incident(status, started_at DESC);
CREATE INDEX idx_incident_target_status ON incident(target_id, status);
