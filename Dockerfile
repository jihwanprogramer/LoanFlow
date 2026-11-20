# Stage 1: Build (Java 17)
FROM eclipse-temurin:17-jdk-alpine AS builder
WORKDIR /workspace

COPY gradlew .
COPY gradle gradle
COPY build.gradle .
COPY settings.gradle .
COPY src src

# Windows CRLF 제거 + 실행 권한 부여 후 bootJar 생성
RUN sed -i 's/\r$//' gradlew \
    && chmod +x ./gradlew \
    && ./gradlew bootJar -x test --no-daemon \
    && find build/libs -name '*.jar' ! -name '*-plain.jar' -exec cp {} /workspace/application.jar \;

# Stage 2: Runtime (JRE only)
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# 보안: non-root 사용자로 실행
RUN addgroup -S loanflow \
    && adduser -S loanflow -G loanflow

# 민감 정보는 이미지에 넣지 않음. 실행 시 환경변수로 주입:
#   SPRING_PROFILES_ACTIVE, SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME,
#   SPRING_DATASOURCE_PASSWORD, SECURITY_PASSWORD, RRN_ENCRYPTION_KEY, RRN_HMAC_SECRET

COPY --from=builder /workspace/application.jar app.jar
RUN chown loanflow:loanflow app.jar

USER loanflow

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
