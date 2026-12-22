# Imagem do servico de auditoria. Gere o jar antes:  mvn install  (na raiz do repositorio)
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/servico-auditoria-*.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
