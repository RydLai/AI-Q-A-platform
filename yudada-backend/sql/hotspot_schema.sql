CREATE TABLE IF NOT EXISTS hot_topic (
 id varchar(32) PRIMARY KEY, title varchar(120) NOT NULL DEFAULT '', summary varchar(500) NOT NULL DEFAULT '',
 category varchar(32) NOT NULL DEFAULT '科技', eventDate varchar(10) NOT NULL DEFAULT '',
 status varchar(16) NOT NULL DEFAULT 'DRAFT', revision int NOT NULL DEFAULT 1, publishedVersion int NOT NULL DEFAULT 0,
 draftJson mediumtext NOT NULL, searchRevision int NOT NULL DEFAULT 0, searchDirty int NOT NULL DEFAULT 0,
 createTime datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), updateTime datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 KEY idx_hot_public(status,eventDate), KEY idx_hot_dirty(searchDirty)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS hot_version (
 topicId varchar(32) NOT NULL, version int NOT NULL, contentJson mediumtext NOT NULL,
 createTime datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), PRIMARY KEY(topicId,version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS hot_attempt (
 id varchar(32) PRIMARY KEY, userId bigint NOT NULL, topicId varchar(32) NOT NULL, version int NOT NULL,
 stage int NOT NULL DEFAULT 1, status varchar(16) NOT NULL DEFAULT 'ACTIVE',
 draftJson text NOT NULL, resultsJson mediumtext NOT NULL,
 createTime datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), updateTime datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 UNIQUE KEY uk_hot_attempt(userId,topicId,version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS hot_completion (
 userId bigint NOT NULL, topicId varchar(32) NOT NULL, stars int NOT NULL, correctCount int NOT NULL, version int NOT NULL,
 createTime datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), PRIMARY KEY(userId,topicId)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS hot_call (
 id varchar(32) PRIMARY KEY, adminId bigint NOT NULL, topicId varchar(32), kind varchar(16) NOT NULL,
 status varchar(16) NOT NULL, requestHash varchar(64) NOT NULL, requestJson mediumtext NOT NULL, resultJson mediumtext,
 model varchar(100), reservedTokens int NOT NULL DEFAULT 0, inputTokens int, outputTokens int,
 estimatedFee decimal(12,6), errorMessage varchar(200),
 createTime datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3), updateTime datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
 KEY idx_hot_queue(status,createTime)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS hot_budget (
 `day` varchar(10) PRIMARY KEY, calls int NOT NULL DEFAULT 0, reservedTokens bigint NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
