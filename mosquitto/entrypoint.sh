#!/bin/sh
set -eu

: "${MQTT_SIMULATOR_PASSWORD:?MQTT_SIMULATOR_PASSWORD must be set}"
: "${MQTT_VIEWER_PASSWORD:?MQTT_VIEWER_PASSWORD must be set}"

umask 077
rm -f /tmp/mosquitto.passwd
mosquitto_passwd -b -c /tmp/mosquitto.passwd simulator "$MQTT_SIMULATOR_PASSWORD"
mosquitto_passwd -b /tmp/mosquitto.passwd viewer "$MQTT_VIEWER_PASSWORD"
cp /mosquitto/config/acl /tmp/mosquitto.acl
chmod 600 /tmp/mosquitto.acl
chown mosquitto:mosquitto /tmp/mosquitto.passwd /tmp/mosquitto.acl

exec /docker-entrypoint.sh "$@"
