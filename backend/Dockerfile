# Build stage
FROM maven:3.9.9-eclipse-temurin-17 AS build

WORKDIR /app
COPY pom.xml .
COPY src ./src

RUN mvn clean package -DskipTests

# Runtime stage
FROM eclipse-temurin:17-jre

RUN apt-get update && apt-get install -y netcat-openbsd \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --from=build /app/target/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["sh", "-c", "echo 'Testing TiDB...'; nc -vz -w 10 gateway01.ap-northeast-1.prod.aws.tidbcloud.com 4000; echo 'Starting Spring Boot with IPv4...'; exec java -Djava.net.preferIPv4Stack=true -Dserver.port=${PORT:-8080} -jar app.jar"]