# Stage 1: build the jar file
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
# Tests are skipped here because they need your database
RUN mvn -B clean package -DskipTests

# Stage 2: run it on a smaller image that has only Java
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
# Let Java use at most 70% of the server's small memory for its heap
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-jar", "app.jar"]