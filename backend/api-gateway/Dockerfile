# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /workspace

COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
COPY common-lib/build.gradle ./common-lib/build.gradle
COPY user-staff-service/build.gradle ./user-staff-service/build.gradle
COPY api-gateway/build.gradle ./api-gateway/build.gradle
COPY commerce-service/build.gradle ./commerce-service/build.gradle
COPY payment-service/build.gradle ./payment-service/build.gradle
COPY api-gateway/src ./api-gateway/src

RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    chmod +x gradlew \
    && ./gradlew :api-gateway:bootJar --no-daemon -x test \
    && JAR="$(find api-gateway/build/libs -maxdepth 1 -name '*.jar' ! -name '*-plain.jar' | head -n 1)" \
    && test -n "$JAR" \
    && cp "$JAR" /workspace/app.jar

FROM eclipse-temurin:21-jdk-alpine AS runtime
RUN apk add --no-cache curl \
    && addgroup -S appgroup \
    && adduser -S appuser -G appgroup

WORKDIR /app
COPY --from=builder /workspace/app.jar /app/app.jar
RUN chown appuser:appgroup /app/app.jar

USER appuser
EXPOSE 8080
ENTRYPOINT ["java", "-Djava.awt.headless=true", "-jar", "/app/app.jar"]
