# 外卖系统

这个课程实验支持顾客在多家门店之间浏览菜单，并按店结算。商家处理接单、备餐和配送，平台管理员查询客户记录与销售报表。

## 当前进度

顾客点餐、商家菜单管理、接单配送、确认收餐、拒单退款、超时关闭、客户日志和销售报表已实现。三类账号使用同一登录入口，根据角色显示工作台。支付和退款均为模拟操作。

剩余模块按最新要求提前完成，提交记录按实际时间分模块保存。网站已部署到 [公网测试入口](http://39.108.111.157/)，顾客可自行注册。部署配置、邮件配置、验收记录与实验报告草稿见 docs。当前使用 HTTP 和独立测试账号，邮件为预览模式，校园网和外部邮箱送达仍待验证，详见 [上线验收](docs/上线验收.md)。

## 本地运行

需要 JDK 17 或更高版本、MySQL 8.4，以及 Node.js 20.19+ 或 22.12+。首次运行时，Maven Wrapper 会下载 Maven 和项目依赖。

在项目根目录准备数据库并启动后端，默认端口为 8080。下面以 PowerShell 7 和 Docker Compose 为例。

```powershell
$env:WAIMAI_DB_PASSWORD = Read-Host '设置本地 MySQL 应用账号密码' -MaskInput
docker compose up -d --wait mysql
.\mvnw.cmd spring-boot:run
```

已有 MySQL 可直接创建空数据库 `waimai`，为应用账号授权管理该库，再设置 `WAIMAI_DB_PASSWORD`。默认账号为 `waimai`，默认连接 `127.0.0.1:3306`，可通过 `WAIMAI_DB_USER` 和 `WAIMAI_DB_URL` 覆盖。自定义 JDBC URL 时保留 `connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true`。Compose 首次启动时初始化密码并保留数据卷，之后启动沿用现有 MySQL 账号密码。

macOS 和 Linux 可在 shell 中设置同名环境变量，运行 `./mvnw spring-boot:run`。

另开一个终端启动前端。

```sh
cd frontend
npm ci
npm run dev
```

打开 [http://localhost:5173](http://localhost:5173) 浏览门店。Vite 把 `/api` 请求转发到本地 Spring Boot。运行 `npm run build` 可生成 `frontend/dist/`，然后运行 `npm run preview` 可在后端运行时预览构建结果。

### 浏览验收

1. 用「鲜汤」搜索，结果只剩鲜汤面馆。清除搜索并筛选「营业中」，四季茶铺从列表隐藏。
2. 打开巷口饭铺，切换「饮品」，可查看标为「已售罄」的桂花酸梅汤。恢复全部分类后，点击鸡腿饭查看详情和 ¥18 单价。
3. 返回门店列表并打开四季茶铺，页面显示「休息中」，仍能浏览柠檬红茶。
4. 注册并登录一个顾客账号。在巷口饭铺加购两份鸡腿饭，小计显示 ¥36。到鲜汤面馆加购一份番茄鸡蛋面，返回巷口饭铺仍显示两份鸡腿饭。
5. 注销后重新登录，能找回两家店各自的购物车。改用另一账号登录，两家店的购物车都为空。
6. 切回原账号，在巷口饭铺只勾选两份鸡腿饭，用虚构的收餐信息提交。核对餐费 ¥36、配送费 ¥2 和合计 ¥38。鲜汤面馆购物车应保持原样。
7. 在详情页点击「模拟付款」，确认状态变为「待接单」。刷新后从「我的订单」打开该单，检查成交价、付款流水和进度。另一账号不能查看这笔订单。

### 查询接口

| 请求 | 结果 |
| --- | --- |
| `GET /api/v1/stores?isOpen=true&page=1&size=20` | 当前营业的门店列表 |
| `GET /api/v1/stores/7` | 巷口饭铺，含起送价和配送费 |
| `GET /api/v1/stores/7/dishes` | 巷口饭铺的上架菜单 |
| `GET /api/v1/dishes/42` | 鸡腿饭详情，单价 1800 分 |

门店列表支持 `q` 和 `isOpen`，菜单支持 `q` 和 `category`。分页从第 1 页开始，默认每页 20 条，最多 100 条。列表返回 `items`、`total`、`page` 和 `size`。金额均以人民币分表示。参数有误或查无资源时，返回包含 `code`、`message` 和 `requestId` 的 JSON 响应。

### 账号与购物车接口

| 请求 | 结果 |
| --- | --- |
| `POST /api/v1/auth/register` | 用 `email` 和 `password` 注册顾客 |
| `POST /api/v1/auth/login` | 返回访问令牌、到期时间和用户资料 |
| `GET /api/v1/auth/me` | 读取当前用户资料 |
| `POST /api/v1/auth/logout` | 撤销当前会话 |
| `GET /api/v1/carts/{storeId}` | 查询本人在该店的购物车 |
| `PUT /api/v1/carts/{storeId}/items/{dishId}` | 用 `{"quantity":2}` 覆盖目标份数 |
| `DELETE /api/v1/carts/{storeId}/items/{dishId}` | 移除本人购物车行 |

登录后通过 `Authorization: Bearer <token>` 调用受保护的接口。浏览器在当前标签页保留登录，服务端会话有效期为 24 小时。密码经过 PBKDF2 哈希，数据库只保存令牌摘要。购物车行由账号、门店和菜品共同定位，加购时校验库存，扣库存安排在下单阶段。

### 顾客订单接口

| 请求 | 结果 |
| --- | --- |
| `POST /api/v1/orders` | 首次下单返回 201。同一顾客使用相同键和请求重试返回 200 和原订单，复用键但内容不同返回 409 |
| `GET /api/v1/orders?page=1&size=10` | 本人的订单，按时间倒序，可选 `state=PAID` 等状态筛选 |
| `GET /api/v1/orders/{id}` | 成交快照、收餐信息、状态记录、模拟付款流水 |
| `POST /api/v1/orders/{id}/pay` | 15 分钟内按订单总额模拟付款，重试返回原流水 |
| `POST /api/v1/orders/{id}/cancel` | 手动取消待付款订单，只恢复一次库存，不自动加回购物车 |

下单请求头需提供 `Idempotency-Key`（8 至 64 个字符，每次新结算生成一个，网络重试保持不变）。请求体示例如下。

```json
{
  "storeId": 7,
  "items": [{"dishId": 42, "quantity": 2, "priceFen": 1800}],
  "deliveryFeeFen": 200,
  "shipping": {"recipient": "顾客甲", "phone": "13800000000", "address": "东门取餐点"},
  "note": "少辣"
}
```

金额单位为分。服务端核对购物车份数、现价、营业状态、库存和配送费，起送门槛只计算餐费。结算失败会回滚整笔操作。超过付款期限后无法支付，后台每分钟关闭到期订单并释放库存，也可手动取消。

### 商家和平台工作台

公开注册只能创建顾客。商家、管理员通过环境变量初始化，见 [模块进度](docs/模块进度.md)。登录后可进入商家工作台或平台管理。

商家可以维护营业设置和菜品，查询本店订单，依次接单、配送和登记送达，也可在接单前拒单退款。顾客在已送达订单中确认收餐。管理员可查询和启停顾客、查看浏览购买日志、管理邮件任务及查看平台报表。商家销售报表只汇总本店。

详细说明见 [部署说明](docs/部署说明.md)、[邮件配置](docs/邮件配置.md) 和 [验收记录](docs/验收记录.md)。34 项原设计接口与通知管理扩展见 [接口文档](docs/openapi.yaml)。

### 构建验证

使用单独的 MySQL 测试库，配置 `WAIMAI_DB_URL`、`WAIMAI_DB_USER` 和 `WAIMAI_DB_PASSWORD`，运行 `.\mvnw.cmd verify`。Flyway 会为测试库建表并导入演示数据，购物车测试事务结束后回滚。前端在 `frontend` 目录运行 `npm run build`。

## 七天开发计划

从第 1 天起，每天围绕一个可验证的功能提交实际改动。

| 日期 | 开发内容 | 当天可以验证的结果 |
| --- | --- | --- |
| 第 1 天 · 12 月 26 日 | 建立后端工程，加入门店、菜单查询和演示数据 | 四个查询接口可访问，筛选、分页和错误响应通过测试 |
| 第 2 天 · 12 月 27 日 | 建立 Vue 顾客页面，接入门店列表和详情菜单 | 在浏览器中搜索门店、筛选菜品、识别售罄和停业状态 |
| 第 3 天 · 12 月 28 日 | 引入 MySQL 和初始化脚本，实现注册、登录、注销及按店购物车 | 顾客能重新登录并取回各店购物车，两位顾客的数据相互隔离 |
| 第 4 天 · 12 月 29 日 | 实现下单、服务端核价、库存扣减、模拟付款和历史订单 | 可以完成一笔付款，重复提交不会重复生成订单或扣库存 |
| 第 5 天 · 12 月 30 日 | 实现商家菜单管理、接单与配送、收餐确认和邮件通知 | 商家能处理本店订单，顾客能从订单页确认收餐 |
| 第 6 天 · 12 月 31 日 | 补齐拒单退款、未付款自动关闭、客户日志和销售报表 | 取消和退款后库存恢复，完成订单计入报表，权限边界经过验证 |
| 第 7 天 · 1 月 1 日 | 验证端到端流程，完善部署配置、测试与实验报告 | 有可重现的部署步骤、验收过程和截图，配置好云主机后可提供站点地址 |

技术方案采用 Vue 3、Spring Boot 3 和 MySQL，计划以 Nginx 提供 HTTPS。

## 目录

| 路径 | 内容 |
| --- | --- |
| `pom.xml` | Java 版本、Spring Boot 依赖与打包配置 |
| `frontend/` | Vue 顾客端、Vite 配置和演示图片 |
| `compose.yaml` | 本地 MySQL 服务及持久化数据卷 |
| `src/main/java/io/github/gzj2006/waimai/catalog` | 门店和菜品响应、查询和分页 |
| `src/main/java/io/github/gzj2006/waimai/auth` | 顾客账号与会话 |
| `src/main/java/io/github/gzj2006/waimai/cart` | 分店购物车 |
| `src/main/java/io/github/gzj2006/waimai/order` | 顾客结算、订单查询、模拟付款与取消 |
| `src/main/resources/db/migration` | MySQL 建表和演示数据脚本 |
| `src/main/java/io/github/gzj2006/waimai/web` | API 错误响应 |
| `src/main/resources/application.yml` | 应用配置 |
| `src/test/java/io/github/gzj2006/waimai` | 菜单、账号与购物车接口测试 |

课程提交信息待本人填写姓名、学号和班级。代码仓库为 https://github.com/Gzj2006/Food_System ，实验报告中的公网地址及测试账号在正式部署后填写。

演示图片的来源、作者和许可见 [图片署名](frontend/image-credits.md)。
