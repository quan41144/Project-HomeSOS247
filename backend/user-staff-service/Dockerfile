FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /workspace

COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
COPY common-lib ./common-lib
COPY user-staff-service ./user-staff-service

RUN --mount=type=cache,target=/root/.gradle \
    chmod +x gradlew \
    && ./gradlew :user-staff-service:bootJar --no-daemon -x test \
    && cp "$(find /workspace/user-staff-service/build/libs -maxdepth 1 -name '*.jar' ! -name '*-plain.jar' | head -n 1)" /workspace/app.jar

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# ImageSanitizer dùng ImageIO/Graphics2D cần fontconfig trên Alpine
RUN apk add --no-cache fontconfig \
    && addgroup -S appgroup \
    && adduser -S appuser -G appgroup \
    && mkdir -p /app/data/cccd-tmp /app/data/uploads \
    && chown -R appuser:appgroup /app

COPY --from=builder --chown=appuser:appgroup /workspace/app.jar app.jar

USER appuser
EXPOSE 8081

ENTRYPOINT ["java", "-Djava.awt.headless=true", "-jar", "/app/app.jar"]
