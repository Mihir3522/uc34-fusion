# syntax=docker/dockerfile:1.7
# Build context: services/  (multi-module Maven build)
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /src
COPY pom.xml .
COPY ingestion-service/pom.xml ingestion-service/
COPY equipment-api/pom.xml equipment-api/
RUN --mount=type=cache,target=/root/.m2 mvn -q -B -pl ingestion-service -am dependency:go-offline || true
COPY ingestion-service ingestion-service
RUN --mount=type=cache,target=/root/.m2 mvn -q -B -pl ingestion-service -am package -DskipTests=${SKIP_TESTS:-false}

FROM eclipse-temurin:25-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /src/ingestion-service/target/ingestion-service.jar app.jar
USER app
EXPOSE 8081
HEALTHCHECK --interval=15s --timeout=3s --start-period=60s CMD wget -qO- http://localhost:8081/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
