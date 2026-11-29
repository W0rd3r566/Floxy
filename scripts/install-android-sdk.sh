#!/usr/bin/env bash
set -eu

sdk_cli="$RUNNER_TEMP/android-cli"
curl --fail --location --silent --show-error --retry 2 \
    https://dl.google.com/android/cli/latest/linux_x86_64/android-cli -o "$sdk_cli"
chmod +x "$sdk_cli"
yes | "$sdk_cli" --no-metrics --sdk="$ANDROID_HOME" sdk install \
    'platforms;android-37.2' 'build-tools;36.0.0'
