# ============================================================
# 多阶段构建 Dockerfile — Spring Boot 3.2.5 + Java 21
# ============================================================
# 阶段1: 构建 (Maven + JDK 21)
FROM maven:3.9-eclipse-temurin-21-alpine AS build
WORKDIR /app

# 先复制 pom.xml 并下载依赖 (利用 Docker 缓存层)
COPY pom.xml .
RUN mvn dependency:go-offline -B -q

# 复制源码并构建
COPY src ./src
RUN mvn package -DskipTests -B -q

# 阶段2: 运行 (JRE 21 精简镜像)
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# 安装 curl 用于健康检查
RUN apk add --no-cache curl

# 创建非 root 用户
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# 从构建阶段复制 JAR
COPY --from=build /app/target/*.jar app.jar

# 切换到非 root 用户
USER appuser

# 健康检查 (利用 Spring Boot Actuator)
HEALTHCHECK --interval=30s --timeout=5s --retries=3 --start-period=40s \
  CMD curl -f http://localhost:8080/actuator/health || exit 1

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
