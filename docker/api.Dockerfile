# syntax=docker/dockerfile:1
# The API under test, built from its own unmodified source at API_REF.
FROM maven:3-eclipse-temurin-27@sha256:d83a21e811015316979636601b39ad091a98b3dd544268e4ebb3521401daa6b4 AS build
ARG API_REF
WORKDIR /api
ADD https://github.com/NanaYentumey/Extend-a-Working-API-Kakum-Lodge.git#${API_REF} .
# The API's own tests run in its own repository.
RUN mvn -B -ntp package -DskipTests

FROM eclipse-temurin:24.0.2_12-jre@sha256:8cb2387a28af84cf0db0948d9c67d4480192f4e567027a3963f145d218e8b4f2
WORKDIR /app
COPY --from=build /api/target/cabins-api-1.0.0.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
