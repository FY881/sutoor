#!/bin/bash
# Retries the reader build when the shared sandbox OOM-kills the Gradle daemon; --build-cache keeps finished tasks.
# usage: retry-build.sh <prefix> <gradle tasks...>
P=/workspace/projects/06387bbe-d8c1-47b8-9736-aabad93014a8
pre=$1; shift
for i in 1 2 3 4 5 6 7 8; do
  bash $P/work/tools/build.sh $pre$i "-Dorg.gradle.jvmargs=-Xmx1400m -XX:MaxMetaspaceSize=640m -Dfile.encoding=UTF-8" --build-cache --max-workers=1 "$@"
  if grep -q "EXIT 0" $P/work/logs/$pre$i.done 2>/dev/null; then echo "OK $pre$i" > $P/work/logs/$pre.result; exit 0; fi
  if grep -qE "^e: |FAILED|There were failing tests|Compilation error" $P/work/logs/$pre$i.log 2>/dev/null && ! grep -qE "Daemon|killed|OutOfMemory|exit value 137" $P/work/logs/$pre$i.log; then echo "ERROR $pre$i" > $P/work/logs/$pre.result; exit 1; fi
  sleep 5
done
echo "GAVE_UP" > $P/work/logs/$pre.result
