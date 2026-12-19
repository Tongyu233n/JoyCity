# 悦享同城 JoyCity

悦享同城是一个基于 Spring Boot 和 Vue 3 的城市生活服务平台，提供商家搜索、图文社区、城市资讯、场馆预约和商家管理等功能。

![悦享同城首页 · 长春](docs/images/home.png)

[功能模块](#功能模块) · [技术栈](#技术栈) · [快速启动](#快速启动) · [开发文档](#开发文档)

## 功能模块

| 模块 | 主要功能 |
| --- | --- |
| 城市首页 | 城市切换、活动轮播、生活日历、分类搜索、暖橙与冰雪主题 |
| 悦享圈 | 图文发布、关注、收藏、点赞、评论和内容管理 |
| 商家与优惠 | 附近商家、团购套餐、限时抢券、拼团、积分兑换 |
| 场馆预约 | 七天排期、分时定价、锁场、候补、退订和到店核销 |
| 个人中心 | 账号管理、预约记录、消息订阅、消费账单 |
| 商家工作台 | 场次管理、订单核销、退款记录和营业统计 |

### 悦享圈

![悦享圈 · 冰雪主题](docs/images/circle.png)

## 技术栈

| 层级 | 技术 |
| --- | --- |
| 用户端与管理端 | Vue 3、TypeScript、Vite、Pinia、Vue Router、Element Plus、ECharts |
| 服务端 | Java 17、Spring Boot 4、Maven 多模块、MyBatis-Plus、Spring JDBC |
| 数据与消息 | MySQL 8、Redis、Redis Stream |
| 认证 | JWT、Redis 会话、BCrypt |

后端采用模块化单体架构。账号、场馆、预约订单、消息和预约账单通过 REST API 读写。社区内容、城市资讯和营销活动当前使用浏览器存储。

### 预约流程

- **锁场**　按场次加行锁，通过唯一索引限制有效占用，并校验同一用户的时段冲突。
- **候补**　已满场次可排队。退订或支付超时后，系统按加入顺序为首位符合条件的用户锁场，保留时间最长五分钟。
- **核销**　商家凭核销码确认入场。按开场日期统计净收款、候补成交额、退款与核销数量。
- **通知**　订单变更和通知事件在同一事务内写入，Redis Stream 消费者按事件编号去重。

## 快速启动

需要 JDK 17、Maven 3.9、Node.js 24、MySQL 8.0.16+ 和 Redis 6+。

### 1. 获取代码

```sh
git clone https://github.com/Tongyu233n/JoyCity.git
cd JoyCity
node scripts/init-local.mjs
```

编辑 `joy-city-server/.env`，填写 MySQL 用户名、密码与 Redis 密码。初始化脚本会生成 JWT 密钥，并保留已有配置。

### 2. 初始化数据库

启动 MySQL 和 Redis。在仓库根目录执行以下命令。

```sh
mysql --default-character-set=utf8mb4 -u root -p
```

登录 MySQL 后执行建表脚本。

```sql
SOURCE joy_city.sql
EXIT
```

已有 v1 数据库请使用[增量升级脚本](joy-city-server/README.md#从旧版升级)。

### 3. 启动后端

```sh
cd joy-city-server
mvn package
java -jar joy-city-bootstrap/target/joy-city.jar
```

使用 IntelliJ IDEA 时，导入 `joy-city-server/pom.xml`，工作目录设为 `joy-city-server`，运行 `JoyCityApplication`。

### 4. 启动前端

在仓库根目录打开另一个终端。

```sh
cd joy-city-web
npm ci
npm run dev
```

| 入口 | 本地地址 |
| --- | --- |
| 用户首页 | [悦享同城](http://127.0.0.1:5186/) |
| 场馆预约 | [选择场次](http://127.0.0.1:5186/#/venues) |
| 场馆工作台 | [管理排期与核销](http://127.0.0.1:5186/#/venue-desk) |
| 平台管理 | [运营后台](http://127.0.0.1:5186/admin.html) |
| 服务状态 | [健康检查](http://127.0.0.1:8080/api/v1/health) |

## 开发文档

- [服务端配置、模块划分与启动排错](joy-city-server/README.md)
- [数据库表结构](joy_city.sql)
- [OpenAPI 3.0 接口文档](joycity.openapi.json)，可导入 Apifox。已实现的操作标有 `x-joycity-implemented: true`。
- [单元测试、并发测试与浏览器联调](docs/testing.md)

## 许可证

项目代码采用 [MIT License](LICENSE)。第三方依赖和 Unsplash 照片遵循各自的许可。
