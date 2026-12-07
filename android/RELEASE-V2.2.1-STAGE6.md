# Этап 6/6 — выпуск 2.2.1

- `versionName`: 2.2.0 → 2.2.1; `versionCode`: 4 → 5.
- В существующем workflow `Build Android APK` обновлены имя артефакта,
  имя APK, подписи Telegram (включая резервную) и уведомление об ошибке.
  Описание выпуска сообщает об Edge-to-Edge, большой карточке при скрытом
  списке, анимации фона в цветах обложки и переключении настроения волны.
- `NavigationSmokeTest` дополнен проверками наличия фона только у большой
  карточки и доступности трёх чипсов в обоих режимах списка на ширине 320 dp.
  Проверки переключения настроений и анимации уже есть в
  `WaveMoodChipsTest` и `WaveArtworkBackgroundTest`.

Локальные проверки: `git diff --check`, просмотр импортов, синтаксис Kotlin
через PSI-парсер, разбор YAML и `bash -n` для shell-шагов Android workflows.
PSI-проверка не заменяет компиляцию и проверку типов.

Gradle локально не запускался. После push оркестратором workflow
`Verify Android` выполняет unit-тесты, lintDebug, assembleDebug,
assembleDebugAndroidTest и instrumented UI-тесты на API 26 и 35.
Результат CI для этого коммита до push отсутствует. Push, запуск release
workflow и отправка APK в Telegram в рамках этапа не выполняются.
