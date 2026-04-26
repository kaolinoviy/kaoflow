@REM ----------------------------------------------------------------------------
@REM Maven Wrapper startup batch script
@REM ----------------------------------------------------------------------------
@IF "%__MVNW_ARG0_NAME__%"=="" (SET "BASE_DIR=%~dp0")

@SET WRAPPER_JAR="%BASE_DIR%.mvn\wrapper\maven-wrapper.jar"
@SET WRAPPER_LAUNCHER=org.apache.maven.wrapper.MavenWrapperMain
@SET DOWNLOAD_URL="https://repo.maven.apache.org/maven2/org/apache/maven/wrapper/maven-wrapper/3.2.0/maven-wrapper-3.2.0.jar"

@IF NOT "%MVNW_VERBOSE%"=="" (
  @ECHO [DEBUG] Checking for maven-wrapper.jar in %WRAPPER_JAR%
)

@IF NOT EXIST %WRAPPER_JAR% (
  @IF NOT "%MVNW_VERBOSE%"=="" (
    @ECHO Downloading from: %DOWNLOAD_URL%
  )
  powershell -Command "&{"^
    "$webclient = new-object System.Net.WebClient;"^
    "if (-not ([string]::IsNullOrEmpty('%MVNW_USERNAME%') -and [string]::IsNullOrEmpty('%MVNW_PASSWORD%'))) {"^
    "  $webclient.Credentials = new-object System.Net.NetworkCredential('%MVNW_USERNAME%', '%MVNW_PASSWORD%');"^
    "}"^
    "[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; $webclient.DownloadFile('%DOWNLOAD_URL%', %WRAPPER_JAR%)"^
    "}"
  if %ERRORLEVEL% -ne 0 (
    echo Failed to download Maven wrapper jar. Please download it manually from %DOWNLOAD_URL%.
    exit /B 1
  )
)

@SET JAVA_EXE="%JAVA_HOME%/bin/java.exe"
@IF NOT EXIST %JAVA_EXE% (
  SET JAVA_EXE=java
)

%JAVA_EXE% -jar %WRAPPER_JAR% %WRAPPER_LAUNCHER% %MAVEN_OPTS% %MAVEN_CMD_LINE_ARGS% %* -f "%BASE_DIR%pom.xml"
