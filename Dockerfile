FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
COPY src src
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/yourbank-2.0.0.jar /app/yourbank.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/yourbank.jar"]
