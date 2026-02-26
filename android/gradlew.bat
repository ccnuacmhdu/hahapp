@echo off
setlocal

set ROOT_DIR=%~dp0
set WRAPPER_JAR=%ROOT_DIR%gradle\wrapper\gradle-wrapper.jar

if not exist "%WRAPPER_JAR%" (
  echo gradle-wrapper.jar ^(binary^) 未提交到仓库。
  echo 你可以用 Android Studio 打开本工程，让它自动下载/生成 wrapper；
  echo 或安装 Gradle 后执行：gradle wrapper
  echo.
  where gradle >nul 2>nul
  if %errorlevel%==0 (
    gradle %*
    exit /b %errorlevel%
  ) else (
    exit /b 1
  )
)

java -classpath "%WRAPPER_JAR%" org.gradle.wrapper.GradleWrapperMain %*

endlocal

