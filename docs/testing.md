# JoyCity 测试指南

[返回首页](../README.md) · [服务端说明](../joy-city-server/README.md)

## 基础检查

从仓库根目录分别进入下列目录。前端测试使用 Node.js 24，浏览器测试需要本机安装 Edge，或将环境变量 `JOYCITY_BROWSER` 指向 Chromium 可执行文件。基础浏览器测试会阻止外部图片请求，不写数据库。

```sh
cd joy-city-web
npm ci
npm test
npm run build
npm run test:ui
```

服务端默认运行 Spring 上下文、登录令牌与场馆时间边界测试。以下命令不依赖业务数据。

```sh
cd joy-city-server
mvn test
```

## 在独立 MySQL 库验证并发

测试会创建账号、订单和消息。请使用独立的数据库、JWT 密钥和 Redis 实例或逻辑库。先按[启动教程](../README.md#快速启动)生成本地配置，填入开发环境的连接信息。

以下命令使用 PowerShell 7，在仓库根目录执行。把建表语句中的库名改为独立的 `joy_city_booking_test`，不修改仓库里的原文件。若本机 MySQL 用户不是 root，请替换用户名。

```powershell
$sql = Get-Content ./joy_city.sql -Raw -Encoding utf8
$sql = $sql.Replace('CREATE DATABASE IF NOT EXISTS joy_city ', 'CREATE DATABASE IF NOT EXISTS joy_city_booking_test ')
$sql = $sql.Replace('USE joy_city;', 'USE joy_city_booking_test;')
$sql | mysql --default-character-set=utf8mb4 -u root -p
```

测试库应以 `_test` 结尾。测试会在创建数据前通过 `SELECT DATABASE()` 检查名称。启动 MySQL、Redis 后，在同一终端执行以下命令。

```powershell
$env:JOYCITY_DB_URL = 'jdbc:mysql://127.0.0.1:3306/joy_city_booking_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=UTF-8'
$env:JOYCITY_CHECK_LOCAL = 'true'
$env:JOYCITY_RACE_TEST = 'true'
Set-Location joy-city-server
mvn package
```

| 验证项 | 判断依据 |
| --- | --- |
| 并发锁场 | 32 个用户通过同一屏障开始请求，31 次业务冲突，仅 1 笔订单和 1 条有效占用 |
| 同人跨场地 | 同一用户同时预约两块时段重叠的场地，仅一笔成功 |
| 超时与顺延 | 把本次测试订单设为过期，确认不能支付。并发执行四次释放，跳过已有冲突的第一位，第二位只获得一笔待付单 |
| 时间边界 | 放号时刻可订、开场时刻停止预约，锁场截止不晚于开场。核销窗口包含提前 30 分钟的时刻，不含结束时刻 |
| 核销权限与幂等 | 仅所属门店可以核销，重试相同请求返回首次结果，新请求不能重复核销 |

## API 与浏览器联调

保持上一步的测试库环境变量，在 `joy-city-server` 目录启动独立测试实例。确保 `.env` 里 `server.address=127.0.0.1`、`joycity.venue-demo=true`、`joycity.mock-sms=true`。本机已有其他应用时，请确认未复用相同的签名密钥。

```powershell
java -jar joy-city-bootstrap/target/joy-city.jar --server.port=18081
```

另开 PowerShell 终端，从仓库根目录执行。先构建前端，浏览器脚本会启动临时 Vite 预览服务器。

```powershell
Set-Location joy-city-web
$env:JOYCITY_API_TARGET = 'http://127.0.0.1:18081'
npm run build
npm run test:venue
npm run test:venue:ui
```

- [接口验收](../joy-city-web/tests/venue-api.mjs) 使用长春场馆次日的两个空闲场次，覆盖并发锁场、价格校验、重复支付、退出重排、退款递补、流水对账与 Redis Stream 消息已读。
- [浏览器验收](../joy-city-web/tests/venue-ui.mjs) 在两个浏览器会话中注册账号，验证候补递补、退订、消息、账单、工作台关场与重新开放，并检查手机、平板和桌面布局。请保留长春场馆次日 18 点的默认排期和定价。
- 测试保留记录供核查。请勿在正式数据库执行。停止实例并关闭测试终端后，使用常规开发环境启动项目。
