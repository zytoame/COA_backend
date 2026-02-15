FROM maven:3.9.6-eclipse-temurin-17 AS build
WORKDIR /build

COPY pom.xml .
# 下载依赖
RUN mvn dependency:go-offline -B
COPY /src ./src
# 编译打包
RUN mvn clean package -DskipTests

FROM jdk21
WORKDIR /app

COPY --from=build /build/target/*.jar /app/app.jar

EXPOSE 8000

ENTRYPOINT ["java", "-Djava.library.path=/usr/local/sapjco/lib","-jar","/app/app.jar"]
