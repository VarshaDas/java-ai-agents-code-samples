# Stage 1: Build
FROM public.ecr.aws/docker/library/maven:3-amazoncorretto-21-al2023 AS builder

COPY ./pom.xml ./pom.xml
COPY src ./src/

RUN mvn clean package -DskipTests -ntp && mv target/*.jar app.jar

# Stage 2: Runtime
FROM public.ecr.aws/docker/library/amazoncorretto:21-al2023

RUN yum install -y shadow-utils

# Least-privilege user
RUN groupadd --system spring -g 1000
RUN adduser spring -u 1000 -g 1000

COPY --from=builder app.jar app.jar

USER 1000:1000
EXPOSE 8080

ENTRYPOINT ["java", "-XX:+TieredCompilation", "-XX:TieredStopAtLevel=1", "-Dspring.main.lazy-initialization=true", "-jar", "/app.jar"]
