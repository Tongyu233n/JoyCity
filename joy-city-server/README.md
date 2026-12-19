# 悦享同城 · 后端

JDK 17.0.1、Maven 3.9.4、Spring Boot 4.0.6。单进程启动。IDEA 打开本目录 pom.xml，运行 JoyCityApplication，工作目录设为 joy-city-server。

## 构建与运行

在 joy-city-server 目录执行

```powershell
mvn package
java -jar joy-city-bootstrap/target/joy-city.jar
```

另开终端验证

```powershell
Invoke-RestMethod http://localhost:8080/api/v1/health
```

SERVER_PORT 可覆盖端口。JOYCITY_UPLOAD_DIR 预留本地上传目录，默认相对工作目录 ../uploads。健康检查接口只检查进程，返回 UP 和已加载业务模块数，不探测外部服务。

## 模块职责

- **joy-city-common** 负责公共响应与业务错误
- **joy-city-framework** 负责认证、缓存、文件存储和持久化
- **joy-city-user** 负责账号、权限、积分、会员与签到
- **joy-city-shop** 负责城市、商家、门店、套餐和场地
- **joy-city-marketing** 负责优惠券、秒杀、拼团、营销活动
- **joy-city-trade** 负责订单、支付、退款与核销
- **joy-city-reservation** 负责场次、预约、候补与超时释放
- **joy-city-content** 负责城市资讯、探店笔记、评论和关注
- **joy-city-message** 负责订阅、通知及 Redis Stream 事件投递
- **joy-city-analysis** 负责用户画像、推荐和生活账单
- **joy-city-bootstrap** 负责启动与应用配置

启动模块聚合业务模块，各业务模块依赖 framework，framework 依赖 common。业务控制器、服务和数据访问代码随业务包维护。跨模块调用通过公开服务接口，避免循环依赖。

## 本机配置

使用 [建表脚本](../joy_city.sql) 初始化新数据库。启动不会自动重建表。在本目录复制 .env.example 到 .env，填入实际配置。已有 .env 请保留。JWT 密钥可用 PowerShell 7 生成。

```powershell
[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

本地模拟短信只用于回环地址调试，禁止用于公开部署。关闭模拟后因未接入短信供应商，发送接口返回 503。默认连接本机 MySQL joy_city 和 Redis DB 0。可选真实连接测试通过 JOYCITY_CHECK_LOCAL=true 启用，执行 mvn test。

## 用户接口

导入 [Apifox 文件](../joycity.openapi.json)，已实现的 9 个账户及历史接口标有 x-joycity-implemented。基地址为 http://127.0.0.1:8080/api/v1。

1. POST /auth/codes，传入 phone，在本机响应 data.devCode 取得一次性验证码。60 秒发送间隔，5 分钟有效。
2. POST /auth/register，传入 phone、code、password、nickname。密码至少 8 个字符且最多 72 个 UTF-8 字节。成功返回 data.token。
3. 已注册账号可通过 POST /auth/login 使用手机号与密码，或 POST /auth/sms-login 使用手机号与新验证码。
4. 其余接口携带 Authorization: Bearer <token>。GET /me 查看资料，PATCH /me 修改 nickname 和可选 avatar。
5. POST /visits 提交 kind（VIEW 或 CLICK）和真实门店编号 targetId。GET /me/history?page=1&size=20 查询本人历史，每页最多 100 条。
6. POST /auth/logout 注销当前会话。JWT 与 Redis 会话有效期均为 2 小时。

## 场馆接口

[完整体验路线](../README.md#体验预约) · [测试步骤](../docs/testing.md)

- 访客读取 `GET /venue/catalog?city=长春` 和 `GET /venue/schedule/{shop}?day=YYYY-MM-DD`。日期按北京时间计算，响应时间戳为 UTC。
- 登录用户通过 `POST /slots/{id}/book` 锁场，已占用时通过 `POST /slots/{id}/wait` 排队。`GET /venue/mine` 返回本人的订单、排位和消息。`GET /venue/ledger?year=2026` 返回该年场馆流水。
- 锁场、加入或退出候补、支付、取消、退款及核销请求均需 `Idempotency-Key`，长度 8 到 64 位，允许字母、数字、横线与下划线。每项新操作生成新值，同一操作重试复用原值。下单可用 `X-Expected-Price` 携带页面价格，单位为分。
- `POST /orders/{id}/pay` 模拟支付，`cancel` 释放待支付订单，`refund` 退订已支付但未核销的订单。开场后无法退订。不同账号只能访问各自的订单。
- 场馆经营者通过 `GET /merchant/venues` 获取门店，`GET /merchant/venues/{shop}/report?day=YYYY-MM-DD` 获取经营报表。`PATCH /merchant/slots/{id}` 可修改未占用场次，`POST /merchant/verify` 核销凭证。
- 演示接口使用 `X-JoyCity-Demo: local`，仅在本机回环地址且开启示例开关时开放。独立体验场的三个球友与一位经营者使用临时会话，示例场馆经营者只管理示例馆。退出页面不会清除数据库中的演示记录。

### 事务与消息

场次是预约写入的串行边界。锁场事务先获取场次行锁，再检查占用与同一用户的时间冲突。释放场地时，在同一事务中按候补编号顺序尝试递补。递补生成新的待支付订单，不自动扣款。两秒一次的定时任务核对过期占用、已开场的候补和结束后未到场的订单。

业务事务写入 `jc_event`。单体进程内的投递任务发送事件 ID 到以数据库名称区分的 Redis Stream。消费端写入 `jc_message` 后再确认消息，使用事件键处理重复投递。未完成的事件到期后重新投递。Redis 不可用时，通知会延迟，依赖 Redis 会话的受保护请求也会受影响。

### 从旧版升级

先备份 v1 数据库并停止旧应用。进入仓库根目录，执行 `mysql --default-character-set=utf8mb4 -u root -p joy_city`，确认选中正确的数据库后在 MySQL 客户端运行以下语句。

```sql
SELECT DATABASE();
SOURCE migrations/002_venue_relay.sql
SHOW TABLES LIKE 'jc_venue_%';
```

应看到 `jc_venue_command` 与 `jc_venue_demo`。该脚本适用于仓库旧版表结构，新增场次状态、候补有效用户约束和索引，保留已有数据。初次安装直接使用根目录建表脚本。

### 启动排错

| 现象 | 检查方式 |
| --- | --- |
| 无法解析 joycity.jwt-key | 从仓库根目录运行 `node scripts/init-local.mjs`。检查 `joy-city-server/.env` 与 IDEA 工作目录。现有空密钥需要手动填入随机的 32 字节 Base64 值。 |
| MySQL 拒绝连接或找不到表 | 检查端口、账号权限和建表脚本。使用 `JOYCITY_DB_URL` 改地址时保留 UTC 时区参数。 |
| 验证码请求失败、Redis 连接失败 | 先启动 Redis，核对 `spring.data.redis.host`、`port`、`password` 和 `database`。健康检查不会检查 Redis。 |
| 目录为空或无法创建体验场 | 在本机配置中设置 `joycity.venue-demo=true` 和 `server.address=127.0.0.1`，重启后从 Vite 的本机地址打开。不要把体验服务暴露到公网。 |
| 8080 已被占用 | 设置后端环境变量 `SERVER_PORT`，同时把前端环境变量 `JOYCITY_API_TARGET` 设为对应的 `http://127.0.0.1:端口`，重启 Vite。 |
| IDEA 或 Windows 提示无法替换 jar | 停止正在运行该 jar 的旧实例后再执行 `mvn package`。 |

生产环境需要关闭模拟短信与体验开关，配置独立数据库、Redis、密钥和真实业务服务。本仓库提供本机开发与演示流程。
