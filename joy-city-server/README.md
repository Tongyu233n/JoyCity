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

其余业务接口和 Redis Stream 消费者尚未实现。
