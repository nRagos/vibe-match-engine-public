#!/bin/sh
# ----------------------------------------------------------------------------
# Licensed to the Apache Software Foundation (ASF) under one
# or more contributor license agreements.  See the NOTICE file
# distributed with this work for additional information
# regarding copyright ownership.  The ASF licenses this file
# to you under the Apache License, Version 2.0 (the
# "License"); you may not use this file except in compliance
# with the License.  You may obtain a copy of the License at
#
#    https://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing,
# software distributed under the License is distributed on an
# "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
# KIND, either express or implied.  See the License for the
# specific language governing permissions and limitations
# under the License.
# ----------------------------------------------------------------------------

# ----------------------------------------------------------------------------
# Apache Maven Wrapper startup shell script, version 3.3.2
# ----------------------------------------------------------------------------

# If JAVA_HOME not set, use java command
if [ -n "$JAVA_HOME" ] ; then
  JAVACMD="$JAVA_HOME/bin/java"
else
  JAVACMD="java"
fi

if [ ! -x "$JAVACMD" ] ; then
  if [ -d /usr/lib/jvm/default-jvm ] ; then
    JAVA_HOME=/usr/lib/jvm/default-jvm
    JAVACMD="$JAVA_HOME/bin/java"
  fi
fi

MAVEN_PROJECTBASEDIR=$(cd "$(dirname "$0")" && pwd)
WRAPPER_DIR="$MAVEN_PROJECTBASEDIR/.mvn/wrapper"
WRAPPER_JAR="$WRAPPER_DIR/maven-wrapper.jar"
WRAPPER_LAUNCHER=org.apache.maven.wrapper.MavenWrapperMain

if [ ! -e "$WRAPPER_JAR" ]; then
  WRAPPER_URL=$(grep -m 1 "^wrapperUrl" "$WRAPPER_DIR/maven-wrapper.properties" | cut -d= -f2)
  if [ -n "$WRAPPER_URL" ]; then
    if command -v wget > /dev/null 2>&1; then
      wget -q -O "$WRAPPER_JAR" "$WRAPPER_URL"
    elif command -v curl > /dev/null 2>&1; then
      curl -f -s -o "$WRAPPER_JAR" "$WRAPPER_URL"
    fi
  fi
fi

exec "$JAVACMD" \
  $JVM_CONFIG_MAVEN_PROPS \
  $MAVEN_OPTS \
  $MAVEN_DEBUG_OPTS \
  -classpath "$WRAPPER_JAR" \
  "-Dmaven.multiModuleProjectDirectory=$MAVEN_PROJECTBASEDIR" \
  $MAVEN_WRAPPER_LAUNCHER $MAVEN_CONFIG "$@"
