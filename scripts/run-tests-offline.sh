#!/usr/bin/env bash
# 离线跑单元测试：本机 Maven 仓库未缓存 surefire 插件时，mvn -o test 会在
# 插件解析阶段失败（与代码无关）。本脚本等价替代：test-compile 编译全部用例，
# 再用反射运行器逐个执行 @Test 方法并汇总；有网环境直接 mvn test 即可。
set -e
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-$HOME/workspace/tools/jdk-17.0.21.1+2}"
MVN="${MVN:-$HOME/workspace/tools/apache-maven-3.9.9/bin/mvn}"
M2="${M2:-$HOME/.m2/repository}"
"$MVN" -o -Dmaven.repo.local="$M2" -q test-compile
# P17 起单测含服务层假 Mapper 用例，需 Spring/MyBatis/PageHelper 等运行时类一并进 CP
CP="target/classes:target/test-classes:$(find "$M2" -name 'junit-jupiter-api-*.jar' -o -name 'junit-platform-commons-*.jar' -o -name 'opentest4j-*.jar' -o -name 'apiguardian-api-*.jar' -o -name 'fastjson-1*.jar' -o -name 'spring-core-5*.jar' -o -name 'spring-beans-5*.jar' -o -name 'spring-context-5*.jar' -o -name 'spring-aop-5*.jar' -o -name 'spring-expression-5*.jar' -o -name 'spring-tx-5*.jar' -o -name 'spring-jdbc-5*.jar' -o -name 'spring-jcl-5*.jar' -o -name 'mybatis-3*.jar' -o -name 'pagehelper-5*.jar' -o -name 'jsqlparser-*.jar' -o -name 'slf4j-api-*.jar' -o -name 'spring-web-5*.jar' -o -name 'spring-webmvc-5*.jar' -o -name 'jjwt-0*.jar' -o -name 'tomcat-embed-core-*.jar' -o -name 'jackson-databind-*.jar' -o -name 'jackson-core-2*.jar' -o -name 'jackson-annotations-2*.jar' -o -name 'jaxb-api-*.jar' -o -name 'jakarta.activation-1*.jar' | tr '\n' ':')"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -d target/test-runner scripts/TestRunner.java
"$JAVA_HOME/bin/java" -cp "target/test-runner:$CP" TestRunner target/test-classes
