# Сборка bambooedisk

Нужны JDK 21, Git и доступ к репозиториям зависимостей. Для Android установите Android SDK Platform 37.2 и Build Tools 37.0.0, задайте `ANDROID_HOME` или `sdk.dir` в локальном `local.properties`. В Windows используйте PowerShell и `.\gradlew.bat`, в macOS — `./gradlew`.

```sh
git clone https://github.com/bambo0e/bambooedisk-app.git
cd bambooedisk-app
```

### Попробовать без аккаунта

```powershell
.\gradlew.bat :desktop:run -PbambooMode=preview
```

Preview использует демонстрационные данные. Режим явно игнорирует заданные реквизиты Telegram. Для образа Apple Silicon смотрите [инструкцию для macOS](Apple-macOS.ru.md).

### Подключить Telegram

Зарегистрируйте **собственное приложение** по [инструкции Telegram](https://core.telegram.org/api/obtaining_api_id). В корне проекта создайте локальный файл `local.properties` и замените оба заполнителя.

```properties
BAMBOO_API_ID=<числовой идентификатор приложения>
BAMBOO_API_HASH=<хеш приложения>
```

Можно задать эти же две переменные в окружении сборки. Значения попадают в бинарные файлы и могут быть извлечены. Не коммитьте локальные настройки, сборки, логи и файлы сессий. Соблюдайте [условия Telegram API](https://core.telegram.org/api/terms).

### Собрать приложение

| Платформа | Команда |
| --- | --- |
| Windows x64, MSI и EXE | `.\build-bamboo.ps1 -Mode Connected -Target Windows -Release` |
| Android 8+, тестовый APK | `.\build-bamboo.ps1 -Mode Connected -Target Android` |
| Android 8+, подписанный APK | `.\build-bamboo.ps1 -Mode Connected -Target Android -Release` |
| macOS, Apple Silicon | `python3 build-macos.py dmg --mode connected` |

Для Windows нужны JDK с jpackage и WiX 3 в PATH. Сценарий PowerShell копирует результаты в `build/bambooedisk/Connected/` и создаёт файлы SHA-256. Для Android Release задайте `KEYSTORE_FILE` (абсолютный путь), `KEYSTORE_PASSWORD`, `KEY_ALIAS` и `KEY_PASSWORD` в окружении. Для обновлений используйте тот же ключ подписи. Храните резервную копию отдельно от Git.

Для Android без PowerShell выполните `./gradlew :android:assembleDebug -PsplitAbis=false -PbambooMode=connected`. APK будет в `android/build/outputs/apk/debug/`.

### Проверить изменения

```sh
./gradlew :ui:desktopTest :shared:desktopTest :desktop:test :android:testDebugUnitTest -PbambooMode=preview -PsplitAbis=false
python3 -B tools/test-macos.py
```

Рендеры экранов находятся в `ui/build/reports/bamboo/`. Проверьте узкое окно, светлую и тёмную темы, клавиатуру и крупный шрифт. Перед публикацией снимков убедитесь, что на них нет данных реального аккаунта.

### Проверка перед распространением

Собирайте выпуск с `--no-configuration-cache`. Сборка использует новые случайные данные для маскировки пары приложения. Это затрудняет поиск по строкам, но все компоненты для восстановления данных входят в клиент. Считайте реквизиты доступными владельцу установщика. Не используйте этот подход для паролей, ключей подписи или сеансов.

Для каждого выпуска Windows и Android запускайте сборку отдельно, чтобы у каждой платформы был свой набор данных. Проверка также требует один 32-байтный ресурс приложения. Его наличие само по себе не подтверждает, что компоненты подходят друг к другу.

Для проверки с той же парой в окружении или в local.properties запустите `python3 tools/check-bundled-identity.py <путь>`. Укажите APK или папку с установленным приложением, содержащую JAR-модули. Для macOS можно указать папку .app из смонтированного DMG. Код выхода 0 означает, что поиск известных открытых представлений в проверенных файлах не дал совпадений, 1 означает совпадение, 2 — неполную проверку.
