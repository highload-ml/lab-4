#!/usr/bin/env bash
set -euo pipefail

# Never overwrite an existing key pair: rotating a key invalidates all tokens.
mkdir -p secrets
if [[ -e secrets/jwt-private.pem || -e secrets/jwt-public.pem ]]; then
  echo "JWT key already exists; refusing to overwrite" >&2
  exit 1
fi
umask 077
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out secrets/jwt-private.pem
openssl pkey -in secrets/jwt-private.pem -pubout -out secrets/jwt-public.pem
# Compose runs Java as uid 10001. Keep directory private on the host;
# explicitly mounted individual files must be readable by the container user.
chmod 700 secrets
chmod 644 secrets/jwt-private.pem secrets/jwt-public.pem
