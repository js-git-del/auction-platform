# ---------- 1단계: 빌드 ----------
FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace

# 의존성 다운로드는 소스가 바뀌어도 캐시되도록 먼저 한다
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
# Windows에서 받은 파일의 줄바꿈(CRLF)이 섞여 있어도 리눅스에서 실행되게 한다
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
RUN ./gradlew --no-daemon dependencies -q > /dev/null 2>&1 || true

COPY src src
RUN ./gradlew --no-daemon bootJar -x test

# ---------- 2단계: 실행 ----------
FROM eclipse-temurin:17-jre
WORKDIR /app

RUN useradd --system --uid 1001 app
COPY --from=build /workspace/build/libs/app.jar app.jar
USER app

EXPOSE 8080
# 서버 시각은 한국 시간 기준 (경매 시작/종료 비교에 쓰인다)
ENTRYPOINT ["java", "-Duser.timezone=Asia/Seoul", "-jar", "app.jar"]
