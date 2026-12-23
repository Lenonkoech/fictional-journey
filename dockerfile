# Stage 1: Build
FROM eclipse-temurin:25-jdk-alpine AS build

WORKDIR /workspace

# Copy Maven wrapper and project definition first.
# This improves dependency-layer caching.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./

RUN chmod +x mvnw

# Download dependencies before copying source.
RUN ./mvnw -B dependency:go-offline

# Copy application source.
COPY src/ src/

# Build executable Spring Boot JAR.
RUN ./mvnw -B clean package -DskipTests

# Stage 2: Runtime
FROM eclipse-temurin:25-jre-alpine AS runtime

WORKDIR /app

# Create an unprivileged application user.
RUN addgroup -S ledgerflow \
    && adduser -S ledgerflow -G ledgerflow

# Copy only the executable JAR.
COPY --from=build /workspace/target/*.jar app.jar

# Run the application without root privileges.
USER ledgerflow

EXPOSE 8080

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0"

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
