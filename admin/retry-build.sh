#!/bin/bash
# Retries the admin debug build when the shared sandbox kills the Gradle daemon (OOM). --build-cache keeps finished
# task outputs (e.g. compileDebugKotlin) across killed attempts. Uses the project's locked build.sh.
P=/workspace/projects/06387bbe-d8c1-47b8-9736-aabad93014a8
for i in 1 2 3 4 5 6 7 8; do
  SUTOOR_DIR=$P/work/sutoor-admin bash $P/work/tools/build.sh ar$i "-Dorg.gradle.jvmargs=-Xmx1300m -XX:MaxMetaspaceSize=600m -Dfile.encoding=UTF-8" --max-workers=1 --build-cache :app:assembleDebug
  if grep -q "EXIT 0" $P/work/logs/ar$i.done 2>/dev/null; then echo "OK ar$i" > $P/work/logs/admin-build.result; exit 0; fi
  if grep -q "^e: " $P/work/logs/ar$i.log 2>/dev/null; then echo "COMPILE_ERROR ar$i" > $P/work/logs/admin-build.result; exit 1; fi
  sleep 5
done
echo "GAVE_UP" > $P/work/logs/admin-build.result
