-- 悦享同城 v3。选中已有 joy_city 库后执行，可重复安装，保留历史内容。
SET NAMES utf8mb4;
SET time_zone = '+00:00';

INSERT IGNORE INTO jc_role(code,name) VALUES('ADMIN','平台管理员');
INSERT IGNORE INTO jc_rule(code,points,growth) VALUES('sign',5,5),('checkin',10,10),('purchase',1,1);
INSERT INTO jc_level(name,min_growth,benefits)
SELECT name,n,benefits FROM (
 SELECT '城市新人' name,0 n,'签到、打卡和消费累积成长值' benefits
 UNION ALL SELECT '生活探索者',100,'解锁探索者身份标识'
 UNION ALL SELECT '城市达人',500,'解锁达人身份标识'
) defaults_list WHERE NOT EXISTS (SELECT 1 FROM jc_level);
INSERT INTO jc_region(name,level)
SELECT city,'CITY' FROM (SELECT '长春' city UNION SELECT '杭州' UNION SELECT '深圳' UNION SELECT '哈尔滨') cities
WHERE NOT EXISTS(SELECT 1 FROM jc_region r WHERE r.name=cities.city AND r.level='CITY');
INSERT IGNORE INTO jc_category(name) VALUES('咖啡茶饮'),('美食'),('休闲娱乐'),('景点购票'),('运动场馆');

CREATE TABLE IF NOT EXISTS jc_message_link (
  message_id BIGINT UNSIGNED PRIMARY KEY,
  path VARCHAR(255) NOT NULL
) ENGINE=InnoDB COMMENT='站内信业务入口';

CREATE TABLE IF NOT EXISTS jc_news_card (
  news_id BIGINT UNSIGNED PRIMARY KEY,
  subtitle VARCHAR(180) NOT NULL,
  label VARCHAR(32) NOT NULL,
  cover_id BIGINT UNSIGNED NULL,
  featured BOOLEAN NOT NULL DEFAULT FALSE,
  priority BIGINT NOT NULL DEFAULT 0,
  revision INT UNSIGNED NOT NULL DEFAULT 1,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  KEY(cover_id), KEY(featured,priority)
) ENGINE=InnoDB COMMENT='城市首页轮播与资讯封面';

CREATE TABLE IF NOT EXISTS jc_shop_card (
  shop_id BIGINT UNSIGNED PRIMARY KEY,
  slug VARCHAR(64) NULL,
  picture VARCHAR(20) NOT NULL DEFAULT 'eat',
  original_price INT UNSIGNED NOT NULL DEFAULT 0,
  distance_m INT UNSIGNED NULL,
  rating DECIMAL(2,1) NULL,
  UNIQUE KEY(slug)
) ENGINE=InnoDB COMMENT='门店展示与城市内容关联';

CREATE TABLE IF NOT EXISTS jc_application (
  merchant_id BIGINT UNSIGNED PRIMARY KEY,
  region_id BIGINT UNSIGNED NOT NULL,
  category_id BIGINT UNSIGNED NOT NULL,
  shop_name VARCHAR(90) NOT NULL,
  address VARCHAR(180) NOT NULL,
  contact VARCHAR(40) NOT NULL,
  KEY(region_id)
) ENGINE=InnoDB COMMENT='门店入驻资料';

CREATE TABLE IF NOT EXISTS jc_note_card (
  note_id BIGINT UNSIGNED PRIMARY KEY,
  region_id BIGINT UNSIGNED NOT NULL,
  topic VARCHAR(24) NOT NULL,
  height INT UNSIGNED NOT NULL DEFAULT 300,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  KEY(region_id,topic,note_id)
) ENGINE=InnoDB COMMENT='悦享圈分区与话题';

CREATE TABLE IF NOT EXISTS jc_coupon_info (
  coupon_id BIGINT UNSIGNED PRIMARY KEY,
  region_id BIGINT UNSIGNED NOT NULL,
  paused BOOLEAN NOT NULL DEFAULT FALSE,
  KEY(region_id,paused)
) ENGINE=InnoDB COMMENT='按城市投放的领券批次';

CREATE TABLE IF NOT EXISTS jc_order_line (
  order_id BIGINT UNSIGNED PRIMARY KEY,
  title VARCHAR(180) NOT NULL,
  shop_name VARCHAR(180) NOT NULL,
  visit_day DATE NULL,
  paid_price INT UNSIGNED NOT NULL,
  team_role VARCHAR(12) NULL
) ENGINE=InnoDB COMMENT='下单时的商品、价格与到店安排';

CREATE TABLE IF NOT EXISTS jc_preference (
  user_id BIGINT UNSIGNED NOT NULL,
  region_id BIGINT UNSIGNED NOT NULL,
  label VARCHAR(32) NOT NULL,
  enabled BOOLEAN NOT NULL,
  PRIMARY KEY(user_id,region_id,label)
) ENGINE=InnoDB COMMENT='分城市消息偏好';

CREATE TABLE IF NOT EXISTS jc_itinerary (
  user_id BIGINT UNSIGNED NOT NULL,
  region_id BIGINT UNSIGNED NOT NULL,
  day DATE NOT NULL,
  shop_id BIGINT UNSIGNED NOT NULL,
  minute_of_day SMALLINT UNSIGNED NOT NULL,
  PRIMARY KEY(user_id,region_id,day,shop_id),
  UNIQUE KEY(user_id,day,minute_of_day),
  CHECK(minute_of_day<1440)
) ENGINE=InnoDB COMMENT='个人出行日程';

CREATE TABLE IF NOT EXISTS jc_seed (
  seed_key VARCHAR(80) PRIMARY KEY,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB COMMENT='起始内容导入版本';
