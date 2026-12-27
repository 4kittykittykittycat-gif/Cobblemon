#!/bin/bash
# build.sh <plain|full>: compile the test against the stand-in, weave, link
set -e; cd /home/claude/spike; v=$1
q(){ "$@" 2>&1 | grep -vE 'Picked up|^Note:' || true; }
KC=$(ls lib/kotlin-*1.8.20.jar lib/trove4j* lib/annotations-13* lib/kotlinx* | paste -sd:)
rm -rf port/out port/krefl port/stub; mkdir -p port/out port/krefl port/stub/cobble/rt port/rtc
cat > port/stub/cobble/rt/GenericTable.java <<'J'
package cobble.rt; import java.lang.reflect.Type; class GenericTable { static Type field(String c, String f) { return null; } static Type[] supers(String c) { return null; } static String params(String c) { return null; } static String flags(String c, String f) { return null; } static java.lang.annotation.Annotation[] annotations(String c, String f) { return null; } }
J
q javac -nowarn --release 17 -cp lib/gson-2.10.jar -d port/rtc port/rt/cobble/rt/*.java port/stub/cobble/rt/*.java; rm -f port/rtc/cobble/rt/GenericTable.class
q java -cp $KC org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn -Xallow-kotlin-package -jvm-target 17 -cp port/rtc:lib/kotlin-stdlib-1.8.20.jar:lib/gson-2.10.jar -d port/krefl port/kreflect/*.kt
java -cp port/bin:$(ls lib/teavm-relocated-libs-asm*.jar | paste -sd:) KeepTypes port/out com.google.gson.annotations.,com/google/gson/annotations/,cobbletest/,com/cobblemon/ out/$v lib/gson-2.10.jar 2>&1 | grep -v Picked
echo "== Java"; java -Xverify:all -cp port/out:port/rtc:port/krefl:lib/kotlin-stdlib-1.8.20.jar cobbletest.MainKt 2>&1 | grep -E 'FAIL|END|Error|at ' | head -30
