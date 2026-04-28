FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /app
COPY services/scm-service/pom.xml .
COPY services/scm-service/src ./src
RUN apk add --no-cache maven && mvn package -DskipTests -q

FROM eclipse-temurin:21-jre-alpine
COPY --from=builder /app/target/scm-service-1.0.0.jar /app.jar
EXPOSE 50053
ENTRYPOINT ["java", "-jar", "/app.jar"]
