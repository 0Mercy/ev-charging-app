# AGENTS.md

本文件为在本仓库内工作的 Codex / AI coding agents 提供操作约束、项目背景和高频坑位说明。

## 1. 项目概览

项目名称：电动汽车充电服务应用开发

这是一个课程项目，当前处于第 3 周原型实现完成后的联调与完善阶段，主要包含 3 个子项目：

- `ev-charging-backend`：Spring Boot 后端
- `ev-charging-miniprogram`：微信小程序用户端
- `ev-charging-admin`：运营管理端静态页面

当前本仓库以“本地开发联调”作为默认工作方式，不再以 Docker 作为主要启动路径。

## 2. 工作原则

- 优先修复真实联调问题，不要为了“架构更优雅”做无关重构。
- 修改前先读相关代码，尤其是后端 controller / service、小程序 `utils/`、页面脚本和配置文件。
- 如果是 bug 修复，优先补最小测试后再改实现。
- 不要默认启用 `@SpringBootTest` 做业务单测；本项目测试以 Mockito 单测为主。
- 不要随意改动数据库实体字段名、接口路径或状态码语义，前后端已经耦合。
- 若用户要求本地联调，优先保持 `127.0.0.1`、本地 MySQL、本地 Redis 的工作流。

## 3. 本地开发默认配置

### 后端

后端默认配置文件：

- `ev-charging-backend/src/main/resources/application.yml`

默认本地连接信息：

- MySQL：`127.0.0.1:3306`
- DB：`ev_charging`
- 用户名：`root`
- 密码：`123456`
- Redis：`127.0.0.1:6379`
- Redis 密码：空
- HTTP 端口：`8080`

### 小程序

小程序默认联调地址：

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

## 4. 启动与测试命令

### 后端

```bash
cd ev-charging-backend
mvn spring-boot:run
```

### 后端测试

```bash
cd ev-charging-backend
mvn test
mvn test -Dtest=PricingServiceTest
mvn test -Dtest=ChargingServiceTest
mvn test -Dtest=FinanceServiceTest
mvn test -Dtest=WechatAuthServiceTest
mvn test -Dtest=MqttConfigTest
```

### 打包

```bash
cd ev-charging-backend
mvn package -DskipTests
```

### 模拟充电桩

```bash
cd ev-charging-backend/scripts
python pile_simulator.py P0001
```

如果用户使用特定 Python 解释器，也可写成：

```bash
D:/miniconda3/envs/jiaoben/python.exe E:/Code/电动汽车充电服务应用开发/ev-charging-backend/scripts/pile_simulator.py P0001
```

## 5. 数据库初始化规则

初始化 SQL：

- `sql/init.sql`

它只负责建库，不负责建表。表由 JPA 自动创建：

- `spring.jpa.hibernate.ddl-auto=update`

种子数据由：

- `ev-charging-backend/src/main/java/com/evcharging/app/config/DataInitializer.java`

负责写入，但只会在“站点表为空”时执行一次。

### 重要说明

- 如果数据库里已经有数据，`DataInitializer` 不会重新灌入。
- 因此“演示桩全部离线”“没有空闲桩”等问题，通常不是种子数据有问题，而是旧数据状态已经被跑乱。
- 需要演示时，经常要手动重置 `t_charging_pile` / `t_charging_order` 状态，或直接重建数据库。

## 6. MQTT 与实时充电数据

### 默认行为

当前实时电压/电流/功率依赖 MQTT 模拟桩数据。

关键文件：

- `ev-charging-backend/src/main/java/com/evcharging/app/config/MqttConfig.java`
- `ev-charging-backend/scripts/pile_simulator.py`
- `ev-charging-miniprogram/pages/charging/charging.js`

### 要看到实时电流电压，必须同时满足

1. 后端 `mqtt.enabled=true`
2. Spring Boot 成功启动
3. Python 模拟桩脚本已运行
4. 小程序发起的充电桩编号，和模拟桩脚本启动的 `PILE_ID` 一致

例如：如果脚本跑的是 `P0001`，小程序也必须对 `P0001` 发起充电。

### 已知坑位

- `application.yml` 和 `application-dev.yml` 默认都关闭了 MQTT，需要显式开启。
- 如果只启动小程序和后端，不启动模拟桩，充电监控页会一直显示 `0.0 V / 0.0 A / 0.0 kW`。
- Python 环境通常缺少 `paho-mqtt`，需要先安装：

```bash
python -m pip install paho-mqtt
```

### 已修复坑位

`MqttPahoMessageDrivenChannelAdapter` 的构造参数顺序曾经写反，导致启动报错：

- `missing scheme in broker URI`

现已修复。如再出现类似错误，优先检查 `MqttConfig.java`。

## 7. 微信登录策略

本地开发默认应优先保证能联调业务，而不是强依赖真实微信能力。

认证配置位于：

- `ev-charging-backend/src/main/resources/application.yml`
- `.env`
- `ev-charging-backend/src/main/java/com/evcharging/app/service/WechatAuthService.java`

当前建议：

- 本地开发默认 `WECHAT_MOCK_LOGIN=true`
- 没有真实 `AppSecret` 时，不要强制切到真实 `code2Session`

### 重要说明

- 只有 AppID 没有 AppSecret，真实微信登录一定会失败。
- 用户若只想联调页面和业务流程，应保持 mock login 打开。

## 8. 充电桩状态与演示数据

桩状态定义：

- `0`：空闲
- `1`：充电中
- `2`：故障
- `3`：离线

订单状态定义：

- `0`：进行中
- `1`：待支付
- `2`：已完成
- `3`：已取消

### 离线判定

`HeartbeatMonitorService` 每 15 秒扫描一次：

- `lastHeartbeat` 超过 30 秒未更新的桩会被置为离线 `status=3`

因此如果不运行模拟桩，原本空闲的桩也可能逐渐全部离线。

### 常见联调场景

如果用户说：

- “没有在线的桩”
- “P0001 一直在充电”
- “进不去充电”

通常需要检查并可能手动重置：

- `t_charging_pile.status`
- `t_charging_pile.last_heartbeat`
- `t_charging_order.status`

## 9. 小程序 UI 现状与注意点

当前底部 tabBar 图标资源曾出现过文件损坏/空白情况。相关文件：

- `ev-charging-miniprogram/images/home.png`
- `ev-charging-miniprogram/images/home-active.png`
- `ev-charging-miniprogram/images/orders.png`
- `ev-charging-miniprogram/images/orders-active.png`
- `ev-charging-miniprogram/images/profile.png`
- `ev-charging-miniprogram/images/profile-active.png`

如果用户反馈“底部导航没有图形”，优先检查图标资源本身，而不是先怀疑 tabBar 配置。

## 10. 关键架构信息

系统数据流：

```text
Python pile_simulator -> MQTT -> Spring Boot -> WebSocket -> 微信小程序
                                         -> REST API -> 小程序 / 管理端
```

MQTT topic 约定：

- `evcharging/{pileId}/heartbeat`
- `evcharging/{pileId}/data`
- `evcharging/{pileId}/alert`
- `evcharging/{pileId}/command`

## 11. 与代码交互时的建议

### 适合优先阅读的文件

- 后端接口：
  - `ev-charging-backend/src/main/java/com/evcharging/app/controller/ChargingController.java`
  - `ev-charging-backend/src/main/java/com/evcharging/app/controller/StationController.java`
  - `ev-charging-backend/src/main/java/com/evcharging/app/controller/UserController.java`
- 后端核心服务：
  - `ev-charging-backend/src/main/java/com/evcharging/app/service/ChargingService.java`
  - `ev-charging-backend/src/main/java/com/evcharging/app/service/PricingService.java`
  - `ev-charging-backend/src/main/java/com/evcharging/app/service/HeartbeatMonitorService.java`
  - `ev-charging-backend/src/main/java/com/evcharging/app/service/WechatAuthService.java`
- 后端配置：
  - `ev-charging-backend/src/main/java/com/evcharging/app/config/MqttConfig.java`
  - `ev-charging-backend/src/main/java/com/evcharging/app/config/DataInitializer.java`
- 小程序页面：
  - `ev-charging-miniprogram/pages/index/index.js`
  - `ev-charging-miniprogram/pages/station/station.js`
  - `ev-charging-miniprogram/pages/scan/scan.js`
  - `ev-charging-miniprogram/pages/charging/charging.js`

### 搜索建议

优先用：

```bash
rg "关键词" ev-charging-backend ev-charging-miniprogram
```

## 12. 不要做的事

- 不要默认把 README 改回 Docker 优先启动说明，除非用户明确要求。
- 不要把本地 mock 登录默认关掉，除非用户明确要切真实微信登录。
- 不要用 `@SpringBootTest` 替换现有 Mockito 单测体系。
- 不要假设数据库每次启动都会自动恢复为初始演示数据。
- 不要只改小程序而忽略后端状态机；很多“页面问题”其实是后端状态不对。

## 13. 代理输出偏好

与用户沟通时，优先给出：

1. 当前问题的根因
2. 最短可执行修复步骤
3. 如涉及本地环境，明确给出具体路径、命令、SQL

如果用户只想先跑通演示，优先选择“最短路径可用”的方案，而不是更完整但更重的方案。
