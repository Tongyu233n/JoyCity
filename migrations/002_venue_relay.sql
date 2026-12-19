-- 仅升级 v1 表结构。先选择目标数据库，所有原有预约、订单和候补记录均保留。
SET NAMES utf8mb4;
SET time_zone = '+00:00';
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='jc_slot' AND COLUMN_NAME='state'),
  'SELECT 1','ALTER TABLE jc_slot ADD COLUMN state ENUM(''OPEN'',''BLOCKED'') NOT NULL DEFAULT ''OPEN'' AFTER price');
PREPARE change_schema FROM @ddl;
EXECUTE change_schema;
DEALLOCATE PREPARE change_schema;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='jc_waiting' AND COLUMN_NAME='active_user'),
  'SELECT 1','ALTER TABLE jc_waiting DROP INDEX slot_id, ADD COLUMN active_user BIGINT UNSIGNED GENERATED ALWAYS AS (IF(status=''WAITING'',user_id,NULL)) STORED, ADD UNIQUE KEY uq_active_wait(slot_id,active_user)');
PREPARE change_schema FROM @ddl;
EXECUTE change_schema;
DEALLOCATE PREPARE change_schema;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='jc_orders' AND INDEX_NAME='idx_slot_status'),
  'SELECT 1','ALTER TABLE jc_orders ADD KEY idx_slot_status(slot_id,status)');
PREPARE change_schema FROM @ddl;
EXECUTE change_schema;
DEALLOCATE PREPARE change_schema;

SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='jc_waiting' AND INDEX_NAME='idx_wait_order'),
  'SELECT 1','ALTER TABLE jc_waiting ADD KEY idx_wait_order(order_id), ADD KEY idx_wait_user(user_id,status)');
PREPARE change_schema FROM @ddl;
EXECUTE change_schema;
DEALLOCATE PREPARE change_schema;

-- 订场命令与回放结果在同一事务提交。请求号按用户隔离。
CREATE TABLE IF NOT EXISTS jc_venue_command (
  user_id BIGINT UNSIGNED NOT NULL,
  request_key VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  operation VARCHAR(32) NOT NULL,
  target_id BIGINT UNSIGNED NOT NULL,
  result_id BIGINT UNSIGNED NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id,request_key)
) ENGINE=InnoDB COMMENT='场馆写请求幂等记录';

-- 不在本表的门店为正常商家。独立体验场仅对本轮三个体验用户与对应经营者开放。
CREATE TABLE IF NOT EXISTS jc_venue_demo (
  shop_id BIGINT UNSIGNED NOT NULL PRIMARY KEY,
  seed_key VARCHAR(64) NOT NULL,
  audience ENUM('SAMPLE','PRIVATE') NOT NULL,
  player_a BIGINT UNSIGNED NULL,
  player_b BIGINT UNSIGNED NULL,
  player_c BIGINT UNSIGNED NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY (seed_key),
  KEY (audience,created_at)
) ENGINE=InnoDB COMMENT='仅本地开发环境使用的示例门店标识';
