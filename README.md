# 电动汽车充电服务应用开发

课程项目，包含：

- `ev-charging-backend`：Spring Boot 后端
- `ev-charging-miniprogram`：微信小程序
- `ev-charging-admin`：管理端静态页面
- `sql`：本地数据库初始化脚本

## 项目进度与文档

- 当前完成情况、验证状态和后续方向：[开发进度报告](./项目文档/开发进度报告.md)
- 全部文档分类入口：[项目文档索引](./项目文档/README.md)
- 功能待办与优先级：[后续完善清单](./项目文档/后续完善清单.md)

后续开发或新 AI 线程应先阅读开发进度报告，再按任务读取对应专题文档。

## 本地环境

建议准备：

- Java 21
- Maven 3.9+
- MySQL 8.x
- Redis 7.x
- 微信开发者工具
- Python 3.x（仅模拟桩需要）

## 1. 先配置本地 MySQL

后端默认连接信息在 [application.yml](./ev-charging-backend/src/main/resources/application.yml)：

- Host：`127.0.0.1`
- Port：`3306`
- Database：`ev_charging`
- Username：`root`
- Password：`123456`

如果你的本地 MySQL 密码不是 `123456`，把这里改成你自己的密码即可。

第一次使用时，执行 [sql/init.sql](./sql/init.sql)：

```sql
CREATE DATABASE IF NOT EXISTS ev_charging
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE ev_charging;

SET NAMES utf8mb4;
```

可直接在 MySQL 命令行执行：

```bash
mysql -u root -p < sql/init.sql
```

说明：

- 表不需要手动建，Spring Boot 启动时会用 `ddl-auto: update` 自动建表
- 示例数据也不需要手动导，`DataInitializer` 会在数据库为空时自动写入站点、充电桩、评价等演示数据

## 2. 本地 Redis

后端默认连接：

- Host：`127.0.0.1`
- Port：`6379`
- Password：空
- DB：`0`

只要本地 Redis 正常启动即可，不需要额外初始化数据。

## 3. 启动后端

在后端目录执行：

```bash
cd ev-charging-backend
export JAVA_HOME=/opt/homebrew/opt/openjdk@21
export PATH="$JAVA_HOME/bin:$PATH"
mvn spring-boot:run
```

当前 Mac 已通过 Homebrew 安装 JDK 21，但系统默认 `JAVA_HOME` 仍可能指向 Java 8，因此启动和测试前需要执行上面的两行环境设置。

启动成功后访问：

- API 根地址：`http://127.0.0.1:8080`
- 健康检查：`http://127.0.0.1:8080/actuator/health`

本地联调默认已开启微信 `mock login`，所以即使你暂时没有配置小程序 `AppSecret`，也能先跑通登录和业务流程。

## 4. 小程序配置

当前项目已写入你的 AppID：

- `wx4a38d754a0120169`

对应文件：

- [project.config.json](./ev-charging-miniprogram/project.config.json)

小程序默认请求后端地址：

- HTTP：`http://127.0.0.1:8080`
- WebSocket：`ws://127.0.0.1:8080/ws/charging`

对应文件：

- [app.js](./ev-charging-miniprogram/app.js)
- [utils/config.js](./ev-charging-miniprogram/utils/config.js)
- [utils/api.js](./ev-charging-miniprogram/utils/api.js)
- [utils/websocket.js](./ev-charging-miniprogram/utils/websocket.js)

在微信开发者工具里建议确认：

1. 导入目录 `ev-charging-miniprogram`
2. 使用上面的 AppID
3. 本地调试时勾选“不校验合法域名、web-view、TLS 版本以及 HTTPS 证书”

如果开发者工具里依然连不上本机后端，优先检查：

1. 后端是否真的监听在 `8080`
2. MySQL 和 Redis 是否都已启动，后端是否启动成功
3. Windows 防火墙是否拦截了微信开发者工具访问本地 `127.0.0.1:8080`

## 5. 如果你后面要接真实微信登录

目前仓库默认是本地开发模式：

- `.env` 中 `WECHAT_MOCK_LOGIN=true`

如果要切到真实 `wx.login -> code2Session`，你需要同时准备：

1. 小程序 AppID
2. 小程序 AppSecret
3. 将 `.env` 中的 `WECHAT_APP_ID`、`WECHAT_APP_SECRET` 填好
4. 把 `WECHAT_MOCK_LOGIN=true` 改为 `false`

只改 AppID、不配 AppSecret，后端登录会失败。

## 6. 常用命令

```bash
cd ev-charging-backend
export JAVA_HOME=/opt/homebrew/opt/openjdk@21
export PATH="$JAVA_HOME/bin:$PATH"
mvn test
mvn test -Dtest=PricingServiceTest
mvn package -DskipTests
```

模拟桩运行：

```bash
cd ev-charging-backend/scripts
python pile_simulator.py P0001
```
