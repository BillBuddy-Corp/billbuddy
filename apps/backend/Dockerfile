# syntax=docker/dockerfile:1

FROM maven:3.9.9-eclipse-temurin-17 AS builder
WORKDIR /app
COPY pom.xml mvnw ./
COPY .mvn .mvn
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B dependency:go-offline
COPY src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B clean package -DskipTests

FROM eclipse-temurin:17-jre
WORKDIR /app

# Run as an unprivileged user; uploads live on a mounted volume it owns.
RUN groupadd --system --gid 10001 billbuddy \
    && useradd --system --uid 10001 --gid billbuddy --no-create-home billbuddy \
    && mkdir -p /app/uploads \
    && chown -R billbuddy:billbuddy /app

COPY --from=builder --chown=billbuddy:billbuddy /app/target/*.jar app.jar

USER 10001
EXPOSE 8080

# Size the heap from the container's memory limit instead of the host's.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

ENTRYPOINT ["java", "-jar", "app.jar"]
