# Stage 1: build the jar with the Maven wrapper.
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /app

# Dependencies first, so this layer is cached until pom.xml changes.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN ./mvnw -B dependency:go-offline

# Tests run in CI (they need Docker for Testcontainers), so they are skipped here.
COPY src/ src/
RUN ./mvnw -B package -DskipTests

# Stage 2: only the JRE and the jar, running as a non-root user.
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S app && adduser -S app -G app
COPY --from=build /app/target/*.jar app.jar
USER app

EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
