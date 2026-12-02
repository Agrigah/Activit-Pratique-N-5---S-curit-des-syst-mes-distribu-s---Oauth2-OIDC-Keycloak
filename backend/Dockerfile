FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
ARG MODULE
COPY . .
RUN mvn -B -pl ${MODULE} -am package -DskipTests
RUN cp ${MODULE}/target/${MODULE}-1.0.0.jar /app/application.jar
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/application.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
