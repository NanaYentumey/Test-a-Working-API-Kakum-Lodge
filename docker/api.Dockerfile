# syntax=docker/dockerfile:1
# The API under test, built from its own unmodified source at API_REF.
FROM maven:3.10.3-eclipse-temurin-21@sha256:f730a52ec8fe6a7d1de467e7e06f5dc002691ef6c631ef6b7fb166f56b6e1ba2 AS build
ARG API_REF
WORKDIR /api
ADD https://github.com/NanaYentumey/Extend-a-Working-API-Kakum-Lodge.git#${API_REF} .
# The API's own tests run in its own repository.
RUN mvn -B -ntp package -DskipTests

FROM eclipse-temurin:21.0.13.1_2-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b
WORKDIR /app
COPY --from=build /api/target/cabins-api-1.0.0.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
