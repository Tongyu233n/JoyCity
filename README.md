# 悦享同城 JoyCity

**智能化城市生活服务平台** · 从发现身边的好去处，到订下一块今晚能打球的场地。

[界面预览](#界面预览) · [快速启动](#快速启动) · [体验预约](#体验预约) · [技术设计](#技术设计) · [测试与接口](#测试与接口)

![三个账号同时抢一块场地，原订单退款后队首递补，最后由球馆核销](docs/images/relay.gif)

**一块球场，两笔订单，最后收了多少钱？** 首位球友付了 68 元，临时退订，全额退回。候补第一位接到通知，付款后到店核销。球馆净收 **68 元**，剩下的候补者没有被扣款。[查看静态结果图](docs/images/relay.png)

动图录自本地应用。三个独立会话向同一个场次发起请求，谁先锁场由数据库事务决定。订单、候补、消息和核销记录实际落库，支付与退款为模拟交易。

## 界面预览

**长春首页**　切换城市与主题，查看本周日历、服务入口和本地笔记。

![悦享同城长春首页，长春站插画、本周日历、快捷服务和推荐流](docs/images/home.png)

| 选场与候补 | 场馆工作台 |
| --- | --- |
| [![四块球场的晚间价格与候补入口](docs/images/courts.png)](docs/images/courts.png) | [![商家核对净收款、候补成交和退款记录](docs/images/desk.png)](docs/images/desk.png) |
| 查看七天排期。场地满了，可以排队，或直接选择同一时刻的其他空场。 | 查看订单来源、调价、休场、设置放号时间并核销入场凭证。 |

<details>
<summary>更多界面 · 冰雪主题悦享圈与城市运营后台</summary>

![冰雪主题悦享圈图文瀑布流](docs/images/circle.png)

![平台概览与商户分布图](docs/images/admin.png)

</details>

## 当前版本

| 范围 | 可以体验的内容 | 数据存放 |
| --- | --- | --- |
| 账号与预约 | 注册登录、资料、锁场、候补、自动释放、核销、消息、预约账单 | MySQL 与 Redis |
| 场馆经营 | 按营业日查单、管理排期、核对候补成交和净收款 | MySQL，校验经营者与场馆归属 |
| 城市生活 | 长春、杭州、深圳、哈尔滨，附近商家、悦享圈、资讯、地图、订阅 | 浏览器本地样例 |
| 营销与运营 | 优惠券、拼团、积分、内容审核、门店管理与运营图表 | 浏览器本地样例，角色切换仅供预览 |

本机示例中的商家、天气和资讯均为虚构数据。请使用虚构资料。当前版本没有接入真实短信、支付或 AI 服务。

## 快速启动

### 1. 先看前端

需要 Node.js 24 和 npm。下面的命令从仓库所在的父目录开始。

```sh
git clone https://github.com/Tongyu233n/JoyCity.git
cd JoyCity/joy-city-web
npm ci
npm run dev
```

打开 [用户首页](http://127.0.0.1:5186/) 或 [运营后台](http://127.0.0.1:5186/admin.html)。只运行前端时，可以直接打开 [离线预约样例](http://127.0.0.1:5186/#/venues?preview=1)。**三人抢场和跨账号预约需要继续启动后端。**

### 2. 配置数据库与缓存

准备 JDK 17、Maven 3.9、MySQL 8.0.16+ 和支持 Stream 的 Redis。本地验证使用 JDK 17.0.1、Maven 3.9.4、MySQL 8.0.34 和 Redis 8.6.1。

启动 MySQL 与 Redis。新开终端，进入仓库根目录 `JoyCity`，执行以下命令生成本机配置并登录 MySQL。

```sh
node scripts/init-local.mjs
mysql --default-character-set=utf8mb4 -u root -p
```

首次安装在 MySQL 提示符中执行以下语句。脚本创建并选择 `joy_city` 数据库。

```sql
SOURCE joy_city.sql
EXIT
```

> 已从旧版建过表？先备份，再按[升级步骤](joy-city-server/README.md#从旧版升级)执行增量脚本。无需删除旧库。

编辑 `joy-city-server/.env`。脚本会生成随机 JWT 密钥，重复运行会保留已有文件。配置格式为 Java Properties，每行一项，不加引号。

| 配置项 | 本地开发设置 |
| --- | --- |
| `spring.datasource.username` / `spring.datasource.password` | 本机 MySQL 用户名与密码，默认端口 3306 |
| `spring.data.redis.password` | 本机 Redis 密码，没有密码时留空，默认端口 6379 |
| `joycity.jwt-key` | 保留初始化脚本生成的值，每个环境使用独立密钥 |
| `server.address` | `127.0.0.1`，仅本机访问 |
| `joycity.mock-sms` / `joycity.venue-demo` | 本机体验均设为 `true`，旧配置需要补上缺少的项 |

### 3. 启动 Spring Boot

从仓库根目录执行，前端终端保持运行。

```sh
cd joy-city-server
mvn package
java -jar joy-city-bootstrap/target/joy-city.jar
```

打开 [健康检查](http://127.0.0.1:8080/api/v1/health) 应看到 `UP`。再打开 [长春场馆目录](http://127.0.0.1:8080/api/v1/venue/catalog?city=长春)，确认 `playground` 为 `true` 且有「新羽运动中心」。首次启动会生成四座城市各一座示例球馆，每馆四块场地，每天补齐未来七天的排期。

使用 IntelliJ IDEA 时，导入 `joy-city-server/pom.xml`，选择 JDK 17，运行 `JoyCityApplication`，工作目录设为 `joy-city-server`。[端口调整与启动排错](joy-city-server/README.md#启动排错)

## 体验预约

**想快速看结果**，打开 [三人抢场演示](http://127.0.0.1:5186/#/relay)，点击「一键演示」。不需要注册。也可以分步操作，在退订前后观察候补名次和净收款。每轮生成独立场次，记录保存在本机数据库，普通场馆目录不会展示它们。

**想自己操作**，用两个浏览器窗口分别登录不同账号。

1. 在 [场馆预约](http://127.0.0.1:5186/#/venues) 选择明天的场次。点击「登录后继续」，选择注册，用虚构数字手机号获取本机验证码，点击验证码即可填入。
2. 账号 A 锁场并模拟支付。账号 B 在独立浏览器或无痕窗口选同一场次，免费加入候补。
3. A 在 [我的预约](http://127.0.0.1:5186/#/bookings) 退订。B 查看递补通知和待支付订单，在 5 分钟内且开场前确认支付。
4. 打开 [场馆工作台](http://127.0.0.1:5186/#/venue-desk)，点击「体验示例场馆」，选对应城市和营业日，核对退款与递补成交。核销窗口从开场前 30 分钟持续到本场结束前，想立即验证核销请使用独立演示。

## 技术设计

Vue 3、TypeScript、Vite、Pinia 和 Vue Router 构建用户端，管理端使用 Element Plus 与 ECharts。后端采用 Spring Boot 4、Maven 多模块和模块化单体架构。只启动一个 Java 进程。

| 业务问题 | 处理方式 |
| --- | --- |
| 最后一场被同时抢到 | MySQL 按场次加行锁，用生成列唯一索引限制有效占用。同一用户跨场地抢同一时间段，还会锁用户行检查冲突。 |
| 退订时有人插队 | 取消、释放、按队列顺序选人和新锁场在同一事务提交。已订同一时段的候补者自动跳过。 |
| 网络重试重复扣款 | 写入请求携带 `Idempotency-Key`。请求号按用户隔离，重试返回原结果。支付流水和核销记录另有唯一约束。 |
| 数据库已提交但消息没发出 | 业务事务同时写入事件表，定时投递 Redis Stream。消费者按事件键去重，站内信落库后再确认消息。 |
| 退款后营业额虚高 | 商家按开场日汇总未退款的已支付订单。个人按支付、退款各自发生日记账。候补成交额是净收款的一部分。 |

[后端模块说明](joy-city-server/README.md) · [预约服务](joy-city-server/joy-city-reservation/src/main/java/com/tongyu/joycity/reservation/BookingService.java) · [消息投递](joy-city-server/joy-city-message/src/main/java/com/tongyu/joycity/message/VenueNotificationJob.java) · [建表脚本](joy_city.sql) · [早期原型](joy-city-web/static/)

## 测试与接口

- [OpenAPI 3.0 文档](joycity.openapi.json) 可导入 Apifox。标记 `x-joycity-implemented: true` 的操作已实现，其余为设计稿。
- [并发测试](joy-city-server/joy-city-bootstrap/src/test/java/com/tongyu/joycity/reservation/VenueConcurrencyTest.java) 在独立 MySQL 测试库中验证 32 个账号抢同一场只产生一笔订单。这是正确性测试，不代表线上吞吐量。
- [测试指南](docs/testing.md) 包含前端单测、浏览器回归、后端真实连接、并发与跨账号联调的运行命令。

## 许可

原创代码使用 [MIT License](LICENSE)。第三方依赖和 Unsplash 示例照片遵循各自的许可。请勿将本地配置、登录令牌或真实个人资料提交到仓库。
