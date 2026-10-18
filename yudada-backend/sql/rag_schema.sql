CREATE TABLE IF NOT EXISTS knowledge_document (
    id varchar(32) NOT NULL PRIMARY KEY,
    userId bigint NOT NULL,
    fileName varchar(255) NOT NULL,
    fileDigest varchar(64) NOT NULL,
    characterCount int NOT NULL DEFAULT 0,
    chunkCount int NOT NULL DEFAULT 0,
    status varchar(16) NOT NULL DEFAULT 'PROCESSING',
    errorMessage varchar(512) DEFAULT NULL,
    createTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updateTime datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_knowledge_owner (userId, createTime),
    INDEX idx_knowledge_digest (userId, fileDigest)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
