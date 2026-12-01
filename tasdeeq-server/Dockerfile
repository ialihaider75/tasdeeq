FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY pom.xml mvnw mvnw.cmd ./
COPY .mvn .mvn
COPY tasdeeq-server tasdeeq-server
COPY tasdeeq-sim tasdeeq-sim
COPY tasdeeq-client tasdeeq-client
COPY tasdeeq-spring-boot-starter tasdeeq-spring-boot-starter

RUN chmod +x mvnw && ./mvnw -pl tasdeeq-server -am package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

COPY --from=build /workspace/tasdeeq-server/target/tasdeeq-server-*-exec.jar tasdeeq-server.jar

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "tasdeeq-server.jar"]
