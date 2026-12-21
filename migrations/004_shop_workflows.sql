-- 商家认领与到店服务
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS jc_shop_request (
  merchant_id BIGINT UNSIGNED PRIMARY KEY,
  shop_id BIGINT UNSIGNED NOT NULL,
  KEY(shop_id)
) ENGINE=InnoDB COMMENT='入驻时申请认领的已有门店';

CREATE TABLE IF NOT EXISTS jc_shop_contact (
  shop_id BIGINT UNSIGNED PRIMARY KEY,
  telephone VARCHAR(32) NULL,
  intro VARCHAR(600) NOT NULL DEFAULT '',
  revision INT UNSIGNED NOT NULL DEFAULT 1
) ENGINE=InnoDB COMMENT='门店联系电话与介绍';

CREATE TABLE IF NOT EXISTS jc_shop_stock (
  product_id BIGINT UNSIGNED NOT NULL,
  visit_day DATE NOT NULL,
  capacity INT UNSIGNED NOT NULL,
  reserved INT UNSIGNED NOT NULL DEFAULT 0,
  PRIMARY KEY(product_id,visit_day),
  CHECK(reserved<=capacity)
) ENGINE=InnoDB COMMENT='景点分日余票';

INSERT IGNORE INTO jc_role(code,name) VALUES('MERCHANT','门店经营者');
