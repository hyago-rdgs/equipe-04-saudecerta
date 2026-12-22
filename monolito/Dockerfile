# Imagem do monolito. Gere o jar antes:  mvn install  (na raiz do repositorio)
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/saudecerta-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
