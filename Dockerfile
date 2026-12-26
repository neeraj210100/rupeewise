# Stage 1: build — Maven compiles and packages the Spring Boot app (Java 21).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Cache dependencies first; this layer is reused when only source changes.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q package -DskipTests

# Stage 2: runtime — only a JRE, so the deployment platform needs no Java runtime installed.
FROM eclipse-temurin:21-jre AS runtime

# Run as a non-root user inside the container.
# groupadd -f tolerates a pre-existing "app" group (base images often take GID/UID 1000);
# no fixed IDs are forced, so there's nothing to conflict with.
RUN groupadd -f app 2>/dev/null || true; \
    useradd -m -g app app 2>/dev/null || true
WORKDIR /app

COPY --from=build /app/target/rupeewise-1.0.0.jar app.jar

EXPOSE 8080
USER app

ENTRYPOINT ["java", "-jar", "app.jar"]
