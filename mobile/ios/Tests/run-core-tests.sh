#!/bin/sh
# Kompiliert die iOS-Kernlogik (Core/*.swift) mit Linux-Swift und testet sie gegen
# den PHP-Testserver. Beide Container laufen in einem internen Docker-Netz ohne Internet.
#   sh mobile/ios/Tests/run-core-tests.sh   (aus dem Projektordner salon_app)
set -e
ROOT="$(cd "$(dirname "$0")/../../.." && (pwd -W 2>/dev/null || pwd))"
docker network create --internal wf-test >/dev/null 2>&1 || true
docker rm -f wf-php >/dev/null 2>&1 || true
# PHP-Server mit frischen Testdaten (gleiche Vorbereitung wie tests/backend/run.sh, ohne die Tests)
docker run -d --name wf-php --network wf-test -v "$ROOT:/src:ro" php:8.3-cli sh -c '
  sed "s#^php /src/tests/backend/run-tests.php.*#sleep 600#; s#127.0.0.1:8080#0.0.0.0:8080#" /src/tests/backend/run.sh > /tmp/serve.sh && sh /tmp/serve.sh' >/dev/null
sleep 3
docker run --rm --network wf-test -v "$ROOT/mobile/ios:/ios:ro" swift:6.0-jammy sh -c '
  mkdir -p /tmp/b && swiftc -swift-version 5 -o /tmp/b/coretests /ios/SalonApp/Core/Models.swift /ios/SalonApp/Core/APIClient.swift /ios/SalonApp/Core/Format.swift /ios/Tests/CoreTests/main.swift \
  && /tmp/b/coretests http://wf-php:8080/app-api.php'
RESULT=$?
docker rm -f wf-php >/dev/null
exit $RESULT
