FROM openjdk:17-jdk-slim
WORKDIR /app
COPY target/gateway-*.jar app.jar
EXPOSE 8762
ENTRYPOINT ["java", "-jar", "/app.jar"]