@ECHO OFF
SET "PROJECT_DIR=%~dp0"
CALL "%PROJECT_DIR%services\order-service\mvnw.cmd" -f "%PROJECT_DIR%pom.xml" %*
