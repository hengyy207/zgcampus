# ZGcampus 后端 Docker 镜像
# 构建：docker build -t zgcampus-backend .
FROM eclipse-temurin:17-jre

WORKDIR /app

# 复制打包好的 jar
COPY target/zgcampus-backend-1.0.0.jar app.jar

# 暴露端口
EXPOSE 8080

# 启动命令
ENTRYPOINT ["java", "-jar", "app.jar"]
