# Multi-stage build: stage 1 has the full JDK + Maven to COMPILE the app,
# stage 2 has only a small Java runtime to RUN it. The final image doesn't
# carry the compiler, Maven, or the source code, so it's smaller and safer.

# ---------- Stage 1: build ----------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app

# Copy only the build files first and download dependencies. Docker caches each
# step: as long as pom.xml doesn't change, this slow download step is reused,
# and rebuilding after a code change takes seconds instead of minutes.
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

# Now copy the source code and build the jar. Tests run in CI (Phase 7), not here.
COPY src src
RUN ./mvnw -B -q package -DskipTests

# ---------- Stage 2: run ----------
# Only a Java 21 runtime (no compiler, no Maven, no source code).
FROM eclipse-temurin:21-jre
WORKDIR /app

# --from=build: take the jar from the stage above, not from your PC
COPY --from=build /app/target/ah-price-tracker-0.0.1-SNAPSHOT.jar app.jar

EXPOSE 8080

# Don't run as root: if the app were ever compromised, the attacker gets far fewer powers
USER 1000

# MaxRAMPercentage=75: Java uses at most 75% of the container's memory
# (matters on a 1 GB AWS free-tier server)
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
