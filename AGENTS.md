# AGENTS.md

本文件为在本仓库内工作的 Codex / AI coding agents 提供项目背景、协作约束、联调注意事项以及用户偏好说明。

## 1. 项目概览

项目名称：电动汽车充电服务应用开发

这是一个课程项目，当前已经完成原型实现，正在进入“联调完善 + 文档整理 + 答辩准备”阶段。

仓库包含 3 个主要子项目：

- `ev-charging-backend`：Spring Boot 后端
- `ev-charging-miniprogram`：微信小程序用户端
- `ev-charging-admin`：运营管理端静态页面

当前默认工作方式是：

- **本地开发联调优先**
- **后端 + 小程序 + 管理端并行完善**
- **必要时直接修改 `main` 分支**

## 2. 工作原则

- 优先修复真实联调问题，不为了“更优雅”做无关重构。
- 先读代码，再改代码，尤其是后端 controller/service、小程序 `utils/`、页面脚本和配置。
- 小步快跑，优先做“能演示、能交付、能讲清楚”的改动。
- 如果是 bug 修复，优先补最小测试后再改实现。
- 后端单测以 **Mockito 单测** 为主，不默认上 `@SpringBootTest`。
- 不要随意修改数据库字段名、接口路径或状态码语义，前后端已有耦合。
- 若用户要求本地联调，优先保持 `127.0.0.1`、本地 MySQL、本地 Redis 的开发流。
- 若用户要求“直接合并到 main”，默认可直接在 `main` 修改、提交、推送。

## 3. 用户协作偏好（非常重要）

这是根据当前用户长期交互习惯整理出的偏好，后续代理应遵守：

### 3.1 工作方式偏好

- 用户倾向于：**“你直接做，不用反复问我。”**
- 对于明显可执行的任务，应先做，再汇报结果。
- 如果确实需要用户配合，优先只索取**最少信息**。
- 不要把任务拆成过多开放式提问。

### 3.2 输出偏好

与用户沟通时优先给出：

1. 根因
2. 最短可执行方案
3. 具体路径 / 命令 / SQL / 文件名

用户更喜欢：

- 直接落地的文档
- 直接改好的文件
- 能提交、能运行、能演示的结果

### 3.3 代码与项目偏好

- 前端 UI 不只是“能用”，还要尽量“看起来像个正经产品”。
- 后端不能只面向用户流程，也要逐步补齐**运营端能力**。
- 文献和综述不能编，必须使用真实来源。
- 项目最终目标不是“炫技”，而是课程作业可交付、可答辩、可讲解。

### 3.4 GitHub 协作偏好

- 可以直接帮用户初始化仓库、提交、推送、邀请队友。
- GitHub 协作者邀请应优先使用 **GitHub 用户名**，不要依赖邮箱。
- 如果用户要求上传项目到 GitHub，默认目标是让仓库可供小组协作使用。

## 4. 本地开发默认配置

### 4.1 后端

默认配置文件：

- `ev-charging-backend/src/main/resources/application.yml`

默认连接信息：

- MySQL：`127.0.0.1:3306`
- DB：`ev_charging`
- 用户名：`root`
- 密码：`123456`
- Redis：`127.0.0.1:6379`
- Redis 密码：空
- HTTP 端口：`8080`

### 4.2 小程序

默认联调地址：

- HTTP：`http://127.0.0.1:8080`
- WebSocket：`ws://127.0.0.1:8080/ws/charging`

关键文件：

- `ev-charging-miniprogram/app.js`
- `ev-charging-miniprogram/utils/config.js`
- `ev-charging-miniprogram/utils/api.js`
- `ev-charging-miniprogram/utils/websocket.js`
- `ev-charging-miniprogram/project.config.json`

当前写入的小程序 AppID：

- `wx4a38d754a0120169`

## 5. 启动与测试命令

### 5.1 后端启动

```bash
cd ev-charging-backend
mvn spring-boot:run
```

### 5.2 后端测试

```bash
cd ev-charging-backend
export JAVA_HOME=/opt/homebrew/opt/openjdk@21
export PATH="$JAVA_HOME/bin:$PATH"
mvn test
mvn test -Dtest=PricingServiceTest
mvn test -Dtest=ChargingServiceTest
mvn test -Dtest=FinanceServiceTest
mvn test -Dtest=WechatAuthServiceTest
mvn test -Dtest=MqttConfigTest
```

本机默认环境变量仍指向 Java 8，但 Homebrew 已安装 JDK 21。后端编译、测试和启动应显式使用 `/opt/homebrew/opt/openjdk@21`，不应再判断为“本机缺少 JDK 21”。

### 5.3 打包

```bash
cd ev-charging-backend
mvn package -DskipTests
```

### 5.4 模拟充电桩

```bash
cd ev-charging-backend/scripts
python pile_simulator.py P0001
```

如用户有特定 Python 环境，也可写成：

```bash
D:/miniconda3/envs/jiaoben/python.exe E:/Code/电动汽车充电服务应用开发/ev-charging-backend/scripts/pile_simulator.py P0001
```

## 6. 数据库初始化规则

初始化 SQL：

- `sql/init.sql`

它只负责建库，不负责建表。表由 JPA 自动创建：

- `spring.jpa.hibernate.ddl-auto=update`

种子数据由：

- `ev-charging-backend/src/main/java/com/evcharging/app/config/DataInitializer.java`

负责写入，但只会在“站点表为空”时执行一次。

### 重要说明

- 如果数据库已经有数据，`DataInitializer` 不会再次灌入。
- 因此“没有空闲桩”“全是离线桩”等问题，通常不是初始化逻辑坏了，而是旧状态没重置。
- 演示前经常需要重置：
  - `t_charging_pile.status`
  - `t_charging_pile.last_heartbeat`
  - `t_charging_order.status`

## 7. MQTT 与实时充电数据

### 默认行为

当前实时电压、电流、功率依赖 MQTT 模拟桩数据。

关键文件：

- `ev-charging-backend/src/main/java/com/evcharging/app/config/MqttConfig.java`
- `ev-charging-backend/scripts/pile_simulator.py`
- `ev-charging-miniprogram/pages/charging/charging.js`

### 想看到实时数据，必须同时满足

1. 后端成功启动
2. MQTT 启用
3. Python 模拟桩脚本已运行
4. 小程序发起充电的 `pileId` 与模拟桩脚本中的 `PILE_ID` 一致

例如：脚本启动 `P0001`，小程序也必须对 `P0001` 发起充电。

### 已知坑位

- 若只开后端和小程序、不启动模拟桩，监控页会一直显示 `0.0 V / 0.0 A / 0.0 kW`
- Python 环境常缺 `paho-mqtt`：

```bash
python -m pip install paho-mqtt
```

- 若出现 `missing scheme in broker URI`，优先检查 `MqttConfig.java`

## 8. 微信登录策略

本地开发默认优先保证业务联调，不强依赖真实微信能力。

相关配置：

- `ev-charging-backend/src/main/resources/application.yml`
- `.env`
- `ev-charging-backend/src/main/java/com/evcharging/app/service/WechatAuthService.java`

当前建议：

- 本地开发默认 `WECHAT_MOCK_LOGIN=true`
- 没有真实 `AppSecret` 时，不要强制切到真实 `code2Session`
- 课程 MVP 已决定暂缓真实微信授权和订阅消息，不将小程序注册及 HTTPS 服务器作为当前任务

### 重要说明

- 只有 AppID 没有 AppSecret，真实微信登录一定会失败
- 仅联调页面和流程时，应保持 mock login 打开

## 9. 状态码约定

### 9.1 充电桩状态

- `0`：空闲
- `1`：充电中
- `2`：故障
- `3`：离线

### 9.2 订单状态

- `0`：进行中
- `1`：待支付
- `2`：已完成
- `3`：已取消

### 9.3 预约状态

- `0`：已预约
- `1`：已使用
- `2`：已取消
- `3`：已过期

### 9.4 用户状态

- `0`：正常
- `1`：已封禁

## 10. 当前项目实际进度（截至 2026-07）

### 已完成

- 用户端核心流程：找桩、扫码、启动充电、实时监控、结束结算、支付
- 预约充电
- 订单历史与账单展示
- 站点评价、收藏、导航
- 小程序首页与充电监控页视觉改版
- 管理端看板、站点管理、桩管理、价格规则、告警管理
- 运营端扩展能力：财务报表、桩远程控制、用户管理、订单管理
- MQTT + WebSocket 实时链路
- Redis 分布式锁防一桩多单
- 峰平谷分时计费
- Python 充电桩模拟器
- Docker 部署文件
- GitHub 私有仓库协作已接入

### 已有测试

- `PricingServiceTest`
- `ChargingServiceTest`
- `FinanceServiceTest`
- `WechatAuthServiceTest`
- `MqttConfigTest`

### 当前主要目标

- 完成多端端到端联调与真机验收
- 补齐小程序故障/离线筛选和真实位置获取
- 验证基础异常场景和需求中的性能指标
- 暂不扩展非 MVP 的远期功能

## 11. 优先阅读文件

### 后端接口

- `ev-charging-backend/src/main/java/com/evcharging/app/controller/ChargingController.java`
- `ev-charging-backend/src/main/java/com/evcharging/app/controller/StationController.java`
- `ev-charging-backend/src/main/java/com/evcharging/app/controller/UserController.java`
- `ev-charging-backend/src/main/java/com/evcharging/app/controller/FinanceController.java`
- `ev-charging-backend/src/main/java/com/evcharging/app/controller/PileControlController.java`
- `ev-charging-backend/src/main/java/com/evcharging/app/controller/UserManagementController.java`

### 后端核心服务

- `ev-charging-backend/src/main/java/com/evcharging/app/service/ChargingService.java`
- `ev-charging-backend/src/main/java/com/evcharging/app/service/PricingService.java`
- `ev-charging-backend/src/main/java/com/evcharging/app/service/HeartbeatMonitorService.java`
- `ev-charging-backend/src/main/java/com/evcharging/app/service/WechatAuthService.java`
- `ev-charging-backend/src/main/java/com/evcharging/app/service/FinanceService.java`
- `ev-charging-backend/src/main/java/com/evcharging/app/service/MqttCommandService.java`

### 后端配置

- `ev-charging-backend/src/main/java/com/evcharging/app/config/MqttConfig.java`
- `ev-charging-backend/src/main/java/com/evcharging/app/config/DataInitializer.java`

### 小程序关键页面

- `ev-charging-miniprogram/pages/index/index.js`
- `ev-charging-miniprogram/pages/station/station.js`
- `ev-charging-miniprogram/pages/scan/scan.js`
- `ev-charging-miniprogram/pages/charging/charging.js`
- `ev-charging-miniprogram/pages/orders/orders.js`
- `ev-charging-miniprogram/pages/profile/profile.js`

## 12. 搜索建议

优先使用：

```bash
rg "关键词" ev-charging-backend ev-charging-miniprogram ev-charging-admin
```

## 13. 不要做的事

- 不要默认把 README 改回 Docker 优先启动说明，除非用户明确要求
- 不要默认关掉本地 mock 登录，除非用户明确要接真实微信登录
- 不要用 `@SpringBootTest` 替换现有 Mockito 单测体系
- 不要假设数据库每次启动都会恢复成初始演示数据
- 不要只改小程序而忽略后端状态机
- 不要编造文献、标准或论文引用
- 不要在 GitHub 协作时仅依赖邮箱判断身份，优先使用 GitHub 用户名 / 主页链接

## 14. 文档维护约定

- 阶段性总结、综述、进展说明优先放在 `项目文档/`
- 若用户要求“写一份说明文档”，默认生成 Markdown 文档，文件名尽量直白
- 若已有文档出现乱码，优先直接重写，不在乱码文本上做增量修补
