#!/usr/bin/env bash
set +x
set -euo pipefail
umask 077

repo=W0rd3r566/Floxy
keystore="${1:-${XDG_DATA_HOME:-$HOME/.local/share}/floxy-signing/floxy-release.p12}"
gh auth status --hostname github.com
command -v keytool >/dev/null
configured=$(gh variable list --repo "$repo" --json name,value \
    --jq '.[] | select(.name == "FLOXY_CERT_SHA256") | .value')
if [[ -n "$configured" && ! -f "$keystore" ]]; then
    printf 'В GitHub уже закреплён сертификат Floxy. Укажи путь к существующему ключу.\n' >&2
    exit 1
fi

printf 'Хранилище ключа: %s\n' "$keystore"
read -rsp 'Пароль хранилища: ' FLOXY_SETUP_PASSWORD
printf '\n'
if [[ ! -f "$keystore" ]]; then
    if [[ ${#FLOXY_SETUP_PASSWORD} -lt 16 ]]; then
        printf 'Для нового ключа нужен пароль длиной от 16 символов.\n' >&2
        exit 1
    fi
    read -rsp 'Повтори пароль: ' confirmation
    printf '\n'
    if [[ "$FLOXY_SETUP_PASSWORD" != "$confirmation" ]]; then
        printf 'Пароли различаются.\n' >&2
        exit 1
    fi
    unset confirmation
    mkdir -p "$(dirname "$keystore")"
    export FLOXY_SETUP_PASSWORD
    keytool -genkeypair -keystore "$keystore" -storetype PKCS12 -alias floxy \
        -keyalg RSA -keysize 3072 -validity 12000 -dname 'CN=Floxy' \
        -storepass:env FLOXY_SETUP_PASSWORD
fi

export FLOXY_SETUP_PASSWORD
key_details=$(keytool -J-Duser.language=en -J-Duser.country=US -list -v \
    -keystore "$keystore" -storetype PKCS12 -alias floxy -storepass:env FLOXY_SETUP_PASSWORD)
if ! grep -Fxq 'Entry type: PrivateKeyEntry' <<< "$key_details"; then
    printf 'Хранилище не содержит закрытый ключ с псевдонимом floxy.\n' >&2
    exit 1
fi
fingerprint=$(keytool -exportcert -keystore "$keystore" -storetype PKCS12 -alias floxy \
    -storepass:env FLOXY_SETUP_PASSWORD | sha256sum | cut -d' ' -f1)
export -n FLOXY_SETUP_PASSWORD
if [[ -n "$configured" && "$configured" != "$fingerprint" ]]; then
    printf 'Этот ключ отличается от закреплённого сертификата Floxy.\n' >&2
    exit 1
fi

if [[ -z "$configured" ]]; then
    gh variable set FLOXY_CERT_SHA256 --repo "$repo" --body "$fingerprint"
fi
base64 < "$keystore" | tr -d '\n' | gh secret set FLOXY_KEYSTORE_B64 --repo "$repo"
printf '%s' "$FLOXY_SETUP_PASSWORD" | gh secret set FLOXY_KEYSTORE_PASSWORD --repo "$repo"
unset FLOXY_SETUP_PASSWORD
printf 'Подпись настроена. Сохрани резервную копию %s и пароль в отдельном надёжном месте.\n' "$keystore"
