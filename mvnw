#!/bin/sh

# Run the repository build with the Maven Wrapper shipped with order-service.
SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
exec "$SCRIPT_DIR/services/order-service/mvnw" -f "$SCRIPT_DIR/pom.xml" "$@"
