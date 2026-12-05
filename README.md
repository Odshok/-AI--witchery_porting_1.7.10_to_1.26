# Witchery для Minecraft 26.2

Порт Witchery 1.7.10 на Minecraft 26.2 и NeoForge 26.2.0.93.

**Весь программный код этого порта написан с помощью искусственного интеллекта.**

## Сборка

Установите JDK 25 и настройте `JAVA_HOME` или добавьте Java в `PATH`. Для первой сборки нужен Интернет. Gradle Wrapper скачает Gradle и зависимости. Исходный JAR Witchery 1.7.10 и содержимое `refs/` для сборки не требуются.

Из корня репозитория в PowerShell:

```powershell
Set-Location witchery-neoforge-26.2
.\gradlew.bat build
```

На Linux и macOS:

```sh
cd witchery-neoforge-26.2
./gradlew build
```

Готовый мод находится в `witchery-neoforge-26.2/build/libs/`. Для запуска клиента из исходников используйте задачу `runClient`.

## Документация

- [Состояние портирования](PORTING_STATUS.md)
- [Сценарии проверки в игре](PLAYER_TESTS.md)
- [Заметки разработчика](PORTING_MEMORY.md)
