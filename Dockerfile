# Этап 1: Сборка приложения
FROM maven:3.8.4-openjdk-11-slim AS builder

WORKDIR /app

# Копируем pom.xml и загружаем зависимости
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Копируем исходный код
COPY src ./src

# Сборка приложения
RUN mvn clean package -DskipTests

# Этап 2: Запуск приложения
FROM openjdk:11-jre-slim

WORKDIR /app

# Копируем JAR файл из этапа сборки
COPY --from=builder /app/target/tarantool-grpc-service-*.jar app.jar

# Копируем скрипт ожидания для Tarantool
COPY wait-for-tarantool.sh /wait-for-tarantool.sh
RUN chmod +x /wait-for-tarantool.sh

# Настройки JVM
ENV JAVA_OPTS="-Xms512m -Xmx1024m -XX:+UseG1GC"

# Экспортируем порт gRPC
EXPOSE 8080

# Скрипт для ожидания запуска Tarantool и старта приложения
ENTRYPOINT ["/wait-for-tarantool.sh", "tarantool:3301", "--", "sh", "-c", "java $JAVA_OPTS -jar app.jar"]