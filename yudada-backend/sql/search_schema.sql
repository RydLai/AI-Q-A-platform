CREATE TABLE IF NOT EXISTS search_index_task (
    appId bigint NOT NULL PRIMARY KEY,
    version bigint NOT NULL DEFAULT 1,
    updateTime datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    retryAt datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    failures int NOT NULL DEFAULT 0,
    INDEX idx_search_retry (retryAt, appId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
