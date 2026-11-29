# Floxy

Нативный VPN-клиент для Android 8.0+. Интерфейс написан на Kotlin и Jetpack Compose с Material 3 Expressive. Android `VpnService` передаёт TUN-дескриптор Xray-core через официальную сборку libXray.

## Возможности

- Профили VLESS, VMess, Trojan, Shadowsocks, SOCKS и Hysteria 2 в поддерживаемых libXray форматах.
- Импорт ссылки, QR-кода из фото или камеры и подписки по HTTPS. Подписки можно обновлять вручную или автоматически через WorkManager примерно каждые шесть часов.
- Замер задержки запросом через выбранный сервер, когда VPN отключён.
- Пропуск через VPN всех, только выбранных или всех, кроме выбранных приложений. Новые правила применяются при переподключении.
- Счётчики загруженных и отправленных байтов за текущий сеанс.
- Светлая, тёмная и системная темы, динамические цвета на Android 12+, несколько палитр, настройка скруглений, кнопки и состава главного экрана.

Подключение требует собственного сервера или профиля от VPN-провайдера. Always-on и sing-box в этой версии ещё не реализованы.

## Сборка

Нужны JDK 21, Android SDK Platform 37.2 и Android SDK Build-Tools 36.0.0. Укажи путь к SDK через `ANDROID_HOME` или позволь Android Studio создать `local.properties`.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Gradle скачает официальный архив libXray v26.11.9 и проверит SHA-256. Если архив уже скачан, его можно передать через `-Pfloxy.xrayArchive=/absolute/path/libxray-android.zip`. APK для отдельных архитектур появятся в `app/build/outputs/apk/debug/`. На Pixel 9a нужен `app-arm64-v8a-debug.apk`.

## Устройство проекта

- `app` — Compose, импорт профилей, подписки, VPN-сервис и адаптер Xray.
- `data` — Room, DataStore и шифрование конфигураций и URL подписок ключом из Android Keystore.
- `TunnelEngine` — граница между VPN-сервисом и ядром. Адаптер другого ядра может использовать тот же жизненный цикл VPN-сервиса.

Исходники встроенных компонентов доступны в [libXray](https://github.com/XTLS/libXray/tree/v26.11.9) и [Xray-core](https://github.com/XTLS/Xray-core/tree/v26.11.9). Их лицензии включены в APK.
