# Một image duy nhất chứa cả giao diện (React) và máy chủ (Spring Boot).
# JAVA_VERSION phải khớp <java.version> trong backend/pom.xml.
ARG JAVA_VERSION=21

FROM node:24-bookworm-slim AS frontend
WORKDIR /src
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-${JAVA_VERSION} AS backend
WORKDIR /src
COPY backend/pom.xml ./
RUN mvn -B -q dependency:go-offline
COPY backend/src ./src
RUN mvn -B -q clean package -DskipTests \
    && java -Djarmode=tools -jar target/clinic-management-backend-*.jar extract --destination /out \
    && mv /out/clinic-management-backend-*.jar /out/app.jar

FROM eclipse-temurin:${JAVA_VERSION}-jre
WORKDIR /app
RUN useradd --system --uid 10001 clinic && chown clinic /app
USER clinic
COPY --from=backend --chown=clinic /out/ ./
COPY --from=frontend --chown=clinic /src/dist ./frontend

ENV SPRING_PROFILES_ACTIVE=docker \
    TZ=Asia/Ho_Chi_Minh

# Chạy thử một lần (không cần database) để tạo bộ nhớ đệm lớp Java, giúp khởi động nhanh hơn trên máy yếu.
RUN JWT_SECRET=$(head -c 64 /dev/urandom | base64 -w0) \
    java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh \
         -Dspring.flyway.enabled=false -Dspring.jpa.hibernate.ddl-auto=none \
         -Dspring.jpa.database-platform=org.hibernate.dialect.MySQLDialect \
         -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
         -jar app.jar > /tmp/cds.log 2>&1 || { cat /tmp/cds.log; exit 1; }

# Thông số bộ nhớ vừa với gói 512 MB
ENV JAVA_TOOL_OPTIONS="-XX:SharedArchiveFile=/app/app.jsa -Xshare:auto -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k -XX:MaxRAMPercentage=45 -XX:ReservedCodeCacheSize=64m"
EXPOSE 8080
CMD ["java", "-jar", "app.jar"]
