# 悦享同城 JoyCity

悦享同城是一个基于 Vue 3 和 Spring Boot 的开源城市生活服务平台。逛逛同城笔记，找一家附近的好店，或者约朋友打场球，都可以从这里开始。

[界面预览](#界面预览) · [快速启动](#快速启动) · [技术栈](#技术栈) · [开发文档](#开发文档)

[![悦享同城首页，长春站与暖橙主题](docs/images/home.png)](docs/images/home.png)

## 界面预览

第一站是长春。试着把城市切到杭州，首页的长春站就变成了雷峰塔。深圳和哈尔滨也有各自的地标、商家和同城笔记。右上角可以切换「暖橙」和「冰雪」两套主题。

### 从一篇探店笔记开始

小满在悦享圈分享了桂林路的一家咖啡馆。笔记里写着靠窗的位置能看见街角，评论里有人补了一句，下午三点还有阳光。点一下笔记里的店名，就能看到地址和营业时间。

| 悦享圈 · 冰雪主题 | 探店笔记 · 门店与评论 |
| :---: | :---: |
| [![悦享圈的图文推荐](docs/images/circle.png)](docs/images/circle.png) | [![桂林路咖啡馆的笔记详情](docs/images/note.png)](docs/images/note.png) |

### 看看附近有什么好吃的

午休只有一小时，按距离找家近的。周末约朋友聚餐，就慢慢挑一家大家都喜欢的。门店页把套餐、优惠券和到店评价放在一起，连店主的回复也能看到。

| 附近商家 · 按距离排序 | 门店详情 · 套餐与评价 |
| :---: | :---: |
| [![附近商家列表](docs/images/shops.png)](docs/images/shops.png) | [![木与光咖啡的营业时间、套餐和评价](docs/images/shop.png)](docs/images/shop.png) |

### 在长春逛一天

上午去南湖公园散步，下午在桂林路喝杯咖啡，傍晚去红旗街吃烤肉。下次朋友问起“周末去哪儿”，打开生活地图，平时随手收藏的几家店就派上用场了。

| 城市探索 · 漫步长春 | 生活地图 · 收藏的地点 |
| :---: | :---: |
| [![长春一日散步路线](docs/images/explore.png)](docs/images/explore.png) | [![生活地图上的门店和收藏列表](docs/images/map.png)](docs/images/map.png) |

### 约好时间，再挑场地

和朋友约好晚上七点打球，常去的 1 号场已经有人订了。选中这个时段，就能看到同一时间还空着的场地。如果还是喜欢 1 号场，可以免费加入候补，等收到通知再付款。

| 场馆预约 · 候补与相邻空场 | 场馆工作台 · 排期与核销 |
| :---: | :---: |
| [![选择羽毛球场次或加入候补](docs/images/courts.png)](docs/images/courts.png) | [![场馆订单、营业统计和到店核销](docs/images/desk.png)](docs/images/desk.png) |

### 手机里的券包、消息和账单

出门前，翻翻券包，顺手[签到领积分](docs/images/points.png)。路上打开「我的预约」就能查候补排位。月底想看看吃饭、打球花了多少，生活账单里有每笔明细。

| 限时抢券 | 我的预约 | 消息中心 | 生活账单 |
| :---: | :---: | :---: | :---: |
| [![手机领券](docs/images/coupons.png)](docs/images/coupons.png) | [![手机查看候补位置](docs/images/waiting.png)](docs/images/waiting.png) | [![预约与订单通知](docs/images/messages.png)](docs/images/messages.png) | [![场馆和门店消费明细](docs/images/bill.png)](docs/images/bill.png) |

### 商家经营与平台运营

店主可以更新套餐、发券、开团，收到评价后直接回复。平台运营人员在概览页查看订单和待办，处理商家入驻、社区举报，也能在[轮播与资讯](docs/images/articles.png)里安排下一期首页内容。

| 平台管理 · 经营数据与待办 | 商家经营 · 门店优惠与拼团 |
| :---: | :---: |
| [![平台管理概览](docs/images/admin.png)](docs/images/admin.png) | [![商家管理门店优惠和拼团价格](docs/images/merchant.png)](docs/images/merchant.png) |

## 快速启动

准备好 JDK 17、Maven 3.9、Node.js 24、MySQL 8.0.16+ 和 Redis 6+。

### 1. 获取代码

```sh
git clone https://github.com/Tongyu233n/JoyCity.git
cd JoyCity
node scripts/init-local.mjs
```

编辑 `joy-city-server/.env`，填写 `spring.datasource.username`、`spring.datasource.password` 和 `spring.data.redis.password`。初始化脚本会生成 JWT 密钥，并保留已有配置。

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
| 商家经营 | [门店与优惠](http://127.0.0.1:5186/admin.html#/merchant) |
| 平台管理 | [运营后台](http://127.0.0.1:5186/admin.html) |
| 服务状态 | [健康检查](http://127.0.0.1:8080/api/v1/health) |

第一次使用时，从「个人中心」进入注册页，获取并填入验证码，设置昵称和密码。订场后可在「我的预约」查看订单。商家可从场馆工作台进入值班台，按营业日期查看排期。

## 技术栈

| 层级 | 技术 |
| --- | --- |
| 用户端与管理端 | Vue 3、TypeScript、Vite、Pinia、Vue Router、Element Plus、ECharts |
| 服务端 | Java 17、Spring Boot 4、Maven 多模块、MyBatis-Plus、Spring JDBC |
| 数据与消息 | MySQL 8、Redis、Redis Stream |
| 认证 | JWT、Redis 会话、BCrypt |

后端采用 Maven 多模块的单体架构。账号、场馆排期、预约订单、预约消息与场馆账单通过 REST API 读写。社区内容、城市资讯、门店套餐与营销活动保存在当前浏览器中。

### 预约流程

- **锁场**　按场次加行锁，通过唯一索引限制有效占用，并校验同一用户的时段冲突。
- **候补**　已满场次可排队。退订或支付超时后，系统按加入顺序为首位符合条件的用户锁场，保留时间最长五分钟。
- **核销**　商家凭核销码确认入场。按开场日期统计净收款、候补成交额、退款与核销数量。
- **通知**　订单变更和通知事件在同一事务内写入，Redis Stream 消费者按事件编号去重。

## 开发文档

- [服务端配置、模块划分与启动排错](joy-city-server/README.md)
- [数据库表结构](joy_city.sql)
- [OpenAPI 3.0 接口文档](joycity.openapi.json)，可导入 Apifox。已实现的操作标有 `x-joycity-implemented: true`。
- [单元测试、并发测试与浏览器联调](docs/testing.md)

## 许可证

项目代码采用 [MIT License](LICENSE)。第三方依赖和 Unsplash 照片遵循各自的许可。
