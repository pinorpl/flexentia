#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────────────────────
# Genera par de claves RSA 2048-bit para desarrollo local.
# SOLO USAR EN ENTORNOS DE DESARROLLO. Nunca usar estas claves en producción.
#
# Uso: ./scripts/generate-dev-keys.sh
# Salida: user-service/src/main/resources/keys/
# ─────────────────────────────────────────────────────────────────────────────
set -euo pipefail

KEYS_DIR="user-service/src/main/resources/keys"
mkdir -p "$KEYS_DIR"

echo "Generating RSA 2048-bit key pair..."

# PKCS8 format (BEGIN PRIVATE KEY): compatible con RsaKeyConverters.pkcs8()
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 \
    -out "$KEYS_DIR/private-dev.pem" 2>/dev/null

# Clave pública en SubjectPublicKeyInfo (BEGIN PUBLIC KEY): spring.security.oauth2.resourceserver.jwt.public-key-location
openssl rsa -in "$KEYS_DIR/private-dev.pem" \
    -pubout -out "$KEYS_DIR/public-dev.pem" 2>/dev/null

chmod 600 "$KEYS_DIR/private-dev.pem"
chmod 644 "$KEYS_DIR/public-dev.pem"

echo "Keys generated successfully:"
echo "  Private key: $KEYS_DIR/private-dev.pem"
echo "  Public key:  $KEYS_DIR/public-dev.pem"
echo ""
echo "WARNING: These keys are for LOCAL DEVELOPMENT ONLY."
echo "         Use proper key management (Vault, AKV) in production."
