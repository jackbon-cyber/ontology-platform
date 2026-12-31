# d:\myproject\ontology-platform\platform-app\Dockerfile
# 运行镜像：打包已通过 mvn verify 的 Spring Boot 可执行 jar。
FROM eclipse-temurin:21-jre

RUN groupadd --system --gid 10001 ontology \
  && useradd --system --uid 10001 --gid ontology --home-dir /app ontology

WORKDIR /app
COPY target/platform-app-0.1.0-SNAPSHOT.jar /app/platform-app.jar

USER 10001

EXPOSE 8080

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/platform-app.jar"]
