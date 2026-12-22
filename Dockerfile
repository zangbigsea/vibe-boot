# 第一阶段：Maven 构建后端 Fat Jar
FROM maven:3.9.9-eclipse-temurin-17 AS builder
WORKDIR /build
COPY backend/pom.xml ./pom.xml
RUN mvn -q -DskipTests dependency:go-offline
COPY backend/src ./src
RUN mvn -q -DskipTests clean package

# 第二阶段：轻量非 root JRE 17 运行镜像
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app

RUN groupadd -r vibeboot && useradd -r -g vibeboot vibeboot \
    && mkdir -p /app/data/uploads /app/logs \
    && chown -R vibeboot:vibeboot /app

COPY --from=builder /build/target/*.jar /app/app.jar

USER vibeboot
EXPOSE 8080

ENV JAVA_OPTS="-Xms256m -Xmx512m -XX:+UseG1GC" \
    SPRING_PROFILES_ACTIVE=prod \
    TZ=Asia/Shanghai

HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD curl -fsS http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
