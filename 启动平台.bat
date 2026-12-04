@echo off
chcp 65001 >nul
title 自研报表与BI平台
echo ============================================
echo   自研报表与BI平台  (JDK 17 + Spring Boot 3.5 + Vue 3)
echo ============================================
echo.
echo 正在启动服务，请稍候...
echo 启动后浏览器访问: http://localhost:8088
echo 演示账号: admin / analyst / viewer  密码: 123456（首次登录需改密）
echo 本脚本以 dev profile 启动，连接本机 MySQL 127.0.0.1:3307（请先启动该实例）
echo 停止服务: 关闭本窗口 或 按 Ctrl+C
echo.

set "JAVA_EXE=D:\tools\jdk-17.0.21+9\bin\java.exe"
if not exist "%JAVA_EXE%" set "JAVA_EXE=java"

cd /d "%~dp0backend\target"
"%JAVA_EXE%" -Dfile.encoding=UTF-8 -jar report-bi-platform-1.0.0.jar --spring.profiles.active=dev --server.port=8088

pause
