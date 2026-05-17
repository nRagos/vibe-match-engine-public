@REM ----------------------------------------------------------------------------
@REM Licensed to the Apache Software Foundation (ASF) under one
@REM or more contributor license agreements.  See the NOTICE file
@REM distributed with this work for additional information
@REM regarding copyright ownership.  The ASF licenses this file
@REM to you under the Apache License, Version 2.0 (the
@REM "License"); you may not use this file except in compliance
@REM with the License.  You may obtain a copy of the License at
@REM
@REM    https://www.apache.org/licenses/LICENSE-2.0
@REM
@REM Unless required by applicable law or agreed to in writing,
@REM software distributed under the License is distributed on an
@REM "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
@REM KIND, either express or implied.  See the License for the
@REM specific language governing permissions and limitations
@REM under the License.
@REM ----------------------------------------------------------------------------

@REM ----------------------------------------------------------------------------
@REM Apache Maven Wrapper startup batch script, version 3.3.2
@REM ----------------------------------------------------------------------------

@IF "%MAVEN_BATCH_ECHO%" == "on"  echo %MAVEN_BATCH_ECHO%

@setlocal

IF "%HOME%" == "" (SET "HOME=%HOMEDRIVE%%HOMEPATH%")

IF NOT "%MAVEN_SKIP_RC%" == "" GOTO skipRcPre
IF EXIST "%USERPROFILE%\mavenrc_pre.cmd" CALL "%USERPROFILE%\mavenrc_pre.cmd"
IF EXIST "%USERPROFILE%\mavenrc_pre.bat" CALL "%USERPROFILE%\mavenrc_pre.bat"
:skipRcPre

IF "%MAVEN_BATCH_PAUSE%" == "on" PAUSE

SET ERROR_CODE=0

SET MAVEN_PROJECTBASEDIR=%~dp0

IF NOT "%JAVA_HOME%" == "" (
  IF EXIST "%JAVA_HOME%\bin\java.exe" (
    SET "JAVA_EXECUTABLE=%JAVA_HOME%\bin\java.exe"
  ) ELSE (
    SET "JAVA_EXECUTABLE=java"
  )
) ELSE (
  SET "JAVA_EXECUTABLE=java"
)

SET WRAPPER_DIR=%MAVEN_PROJECTBASEDIR%.mvn\wrapper
SET WRAPPER_JAR=%WRAPPER_DIR%\maven-wrapper.jar
SET MAVEN_PROJECTBASEDIR_PROP=%MAVEN_PROJECTBASEDIR%
IF "%MAVEN_PROJECTBASEDIR_PROP:~-1%" == "\" SET "MAVEN_PROJECTBASEDIR_PROP=%MAVEN_PROJECTBASEDIR_PROP:~0,-1%"
SET MAVEN_WRAPPER_LAUNCHER=org.apache.maven.wrapper.MavenWrapperMain

FOR /F "usebackq tokens=1,2 delims==" %%A IN ("%WRAPPER_DIR%\maven-wrapper.properties") DO (
  IF "%%A" == "wrapperUrl" SET WRAPPER_URL=%%B
)

IF NOT EXIST "%WRAPPER_JAR%" (
  IF NOT "%WRAPPER_URL%" == "" (
    powershell -Command "& {[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; Invoke-WebRequest -Uri '%WRAPPER_URL%' -OutFile '%WRAPPER_JAR%'}"
  )
)

"%JAVA_EXECUTABLE%" %JVM_CONFIG_MAVEN_PROPS% %MAVEN_OPTS% %MAVEN_DEBUG_OPTS% -classpath "%WRAPPER_JAR%" "-Dmaven.multiModuleProjectDirectory=%MAVEN_PROJECTBASEDIR_PROP%" %MAVEN_WRAPPER_LAUNCHER% %MAVEN_CONFIG% %*

IF ERRORLEVEL 1 GOTO error
GOTO end

:error
SET ERROR_CODE=1

:end
@endlocal & SET ERROR_CODE=%ERROR_CODE%

IF NOT "%MAVEN_BATCH_PAUSE%" == "on" GOTO end2
ECHO Pausing...
PAUSE

:end2
EXIT /B %ERROR_CODE%
