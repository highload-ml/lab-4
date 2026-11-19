#!/usr/bin/env bash
set -euo pipefail

kafka_topics=/opt/kafka/bin/kafka-topics.sh
brokers=kafka-1:9092,kafka-2:9092,kafka-3:9092

for topic in tracking.run-status.v1 registry.model-promoted.v1 notifications.dlt.v1; do
  "$kafka_topics" --bootstrap-server "$brokers" --create --if-not-exists \
    --topic "$topic" --partitions 3 --replication-factor 3 --config min.insync.replicas=2
  "$kafka_topics" --bootstrap-server "$brokers" --describe --topic "$topic"
done
