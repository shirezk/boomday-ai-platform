FROM maven:3.9-eclipse-temurin-17 AS builder
WORKDIR /build
# B10: 是否在镜像构建阶段跑后端测试，默认跳过以保持原有 -DskipTests 行为；
# 需要时 docker build --build-arg RUN_TESTS=true 开启。
ARG RUN_TESTS=false
COPY pom.xml .
COPY src ./src
RUN if [ "$RUN_TESTS" = "true" ]; then \
      mvn -B clean package; \
    else \
      mvn -B clean package -DskipTests; \
    fi

FROM eclipse-temurin:17-jre
WORKDIR /app
# 视频合成依赖 ffmpeg 与中文字体（字幕烧录）
RUN apt-get update \
    && apt-get install -y --no-install-recommends ffmpeg fonts-noto-cjk \
    && rm -rf /var/lib/apt/lists/*
COPY --from=builder /build/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
