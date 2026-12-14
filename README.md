# 悦享同城 JoyCity —— 智能化城市生活服务平台

以长春为默认城市，提供本地商家发现、悦享圈图文笔记、城市资讯、优惠券、拼团、场馆预约和个人生活账单。支持切换杭州、深圳、哈尔滨及暖橙、冰雪主题。

## 本地体验

使用 Node.js 24 和 npm，在项目根目录执行

```sh
cd joy-city-web
npm ci
npm run dev
```

- [用户端](http://127.0.0.1:5186/) 可直接以访客身份体验。
- [管理工作台](http://127.0.0.1:5186/admin.html) 可切换平台与商家视图。在同一个浏览器打开两个页面即可体验资讯发布、入驻审核、订单核销和预约递补。
- [静态原型](joy-city-web/static/) 保留早期设计稿。

前端使用 Vue 3、TypeScript、Vite、Pinia 和 Vue Router。管理端使用 Element Plus 和 ECharts。运行 `npm run build` 构建，`npm test` 运行单元测试。构建后可运行 `npm run test:ui`，默认使用本机 Edge，也可用环境变量 `JOYCITY_BROWSER` 指定 Chromium 可执行文件。

## 当前进度

注册、登录、个人资料和服务端历史记录对接已有账户服务。其他业务使用当前浏览器的本地演示数据，支付、库存、候补和后台角色切换仅供体验。请使用虚构资料。天气、地图和城市消息均为示例。

后端采用 JDK 17、Maven 多模块、Spring Boot、MySQL 和 Redis。参阅 [服务端说明](joy-city-server/README.md) 初始化本机环境。请勿提交本地配置和凭据。

- [MySQL 初始化脚本](joy_city.sql)
- [OpenAPI 设计文档，可导入 Apifox](joycity.openapi.json)，已实现的账户接口标注了 `x-joycity-implemented`。

## 许可

项目原创代码采用 [MIT 许可证](LICENSE)。第三方依赖及 Unsplash 示例照片遵循各自的授权条款。