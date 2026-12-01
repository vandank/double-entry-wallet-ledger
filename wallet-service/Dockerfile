# syntax=docker/dockerfile:1
#
# Multi-stage build:
#   stage 1 (build)   : JDK + Maven wrapper -> compiles and packages the Spring Boot jar
#   stage 2 (runtime) : JRE only, non-root user, layered app -> small, safer, cache-friendly image
#
# Build from wallet-service/:   docker build -t wallet-service .
# (or let compose.yml at the repo root build it: docker compose up --build)

# ---------------------------------------------------------------- stage 1: build
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Copy the build definition first: these layers are reused as long as pom.xml doesn't change.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw

COPY src/ src/
# The cache mount keeps ~/.m2 between builds, so dependencies are downloaded only once.
# Tests run in CI (they need Docker for Testcontainers), not inside the image build.
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests

# Split the fat jar into layers, from least to most frequently changing.
RUN java -Djarmode=tools -jar target/*.jar extract --layers --launcher --destination target/extracted

# ---------------------------------------------------------------- stage 2: runtime
FROM eclipse-temurin:21-jre AS runtime

# Never run the app as root inside the container.
RUN groupadd --system spring && useradd --system --gid spring --uid 10001 spring
WORKDIR /app

# One COPY per layer: a code-only change rebuilds just the small "application" layer,
# while the ~100 MB of dependencies stay cached on the host and in the registry.
COPY --from=build /workspace/target/extracted/dependencies/ ./
COPY --from=build /workspace/target/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/target/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/target/extracted/application/ ./

USER spring
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=docker \
    TZ=UTC

# MaxRAMPercentage: size the heap from the container's memory limit, not the host's.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]
