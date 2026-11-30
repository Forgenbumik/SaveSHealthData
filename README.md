# SaveSHealthData

Локальное Android-приложение для аналитики прогресса силовых тренировок без сервера, аккаунтов и платных API.

Пользователь продолжает вести дневник в **Hevy**, а приложение автоматически подтягивает ссылки на тренировки через **Android Health Connect** (или по ручному URL), парсит публичные страницы тренировок, объединяет их с историческим CSV-архивом в локальной базе **Room** и строит наглядную динамику по каждому упражнению.

---

## Скриншоты

| Список упражнений | Аналитика и график | История по датам | Синхронизация |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/exercises.png" width="200" alt="Список упражнений"/> | <img src="docs/screenshots/exercise-analytics.png" width="200" alt="График прогресса упражнения"/> | <img src="docs/screenshots/history.png" width="200" alt="История тренировок по датам"/> | <img src="docs/screenshots/sync.png" width="200" alt="Синхронизация Health Connect и Hevy"/> |

---

## Ключевые возможности

- **Аналитика по упражнениям**: поиск по справочнику, последний результат, графики прогресса за `30 дней`, `90 дней`, `Год` и `Всё время` по 4 метрикам — **максимальный вес**, **объём (`кг·повт.`)**, **повторения** и **подходы** (разминочные подходы автоматически исключаются).
- **Синхронизация Health Connect → Hevy**: чтение `ExerciseSessionRecord` (`READ_EXERCISE`) за последние 30 дней, извлечение публичных ссылок Hevy из заметок и загрузка только новых тренировок.
- **Ручное добавление и обновление**: импорт тренировки по публичной ссылке `hevy.com/workout/...`, безопасное обновление по `contentHash` без дубликатов и локальное удаление с подавлением повторного автоимпорта.
- **Однократный CSV-импорт**: парсинг и валидация исторического файла с предпросмотром количества тренировок, упражнений и подходов перед записью в Room.
- **Диагностика Health Connect**: просмотр сырых записей, сегментов и экспорт в JSON через системный документ-пикер.

---

## Стек технологий

| Категория | Технологии |
| :--- | :--- |
| **Язык и UI** | Kotlin `2.4.20`, Jetpack Compose (BOM `2024.09.00`), Material 3, Navigation Compose `2.8.9` (`@Serializable` маршруты) |
| **Архитектура и DI** | Multi-module (`:core` + `:app`), Clean Architecture, Koin `4.0.3`, `StateFlow` |
| **Хранение данных** | Room `2.8.4` (KSP, `Flow`, транзакции, миграции `1→2→3`, `exportSchema = true`), `kotlinx.serialization` |
| **Интеграции** | Android Health Connect `1.2.0-alpha03`, OkHttp `4.12.0`, Jsoup `1.18.3`, Apache Commons CSV `1.12.0` |
| **Тестирование** | JUnit 4, `kotlinx-coroutines-test`, `room-testing` (unit + instrumented тесты DAO и миграций) |

---

## Архитектура

Проект разделён на два Gradle-модуля:

```text
SaveSHealthData/
├── core/                           # Общая инфраструктура (не зависит от фич)
│   ├── database/                   # AppDatabase, Room Entity/DAO, миграции, конвертеры
│   ├── health/                     # Обёртка над Health Connect и разрешениями
│   ├── network/                    # HttpDocumentClient на базе OkHttp
│   ├── files/                      # Запись экспортируемых файлов через ContentResolver
│   ├── time/                       # Работа с диапазонами дат и часовыми поясами
│   └── ui/                         # Material 3 тема и общие Compose-компоненты
└── app/                            # Приложение и feature-пакеты
    ├── app/                        # SaveHealthApplication, DI-модули Koin, NavHost
    └── features/
        ├── exercises/              # Справочник упражнений, графики и аналитика
        ├── history/                # Общая лента тренировок по датам
        ├── sync/                   # Синхронизация Health Connect / Hevy / Room
        ├── legacyimport/           # Предпросмотр и однократный импорт CSV
        └── workouts/               # Диагностика Health Connect и парсер страниц Hevy
```

Каждая фича структурирована по слоям **`domain` → `data` / `presentation`**:
- **`domain`** содержит чистые Kotlin-модели, контракты репозиториев и use cases без зависимостей от Android, Compose, Room и Koin.
- **`data`** реализует репозитории, парсеры (Hevy HTML/JSON, CSV), мапперы и запросы к Room / Health Connect.
- **`presentation`** связывает `ViewModel` (`StateFlow`) и Compose-экраны.

---

## Сборка и запуск

Требования: **JDK 17**, **Android SDK 36** (`minSdk 34`, `targetSdk 36`).

```powershell
# Сборка debug APK
.\gradlew.bat :app:assembleDebug

# Запуск unit-тестов и lint
.\gradlew.bat :app:testDebugUnitTest :core:testDebugUnitTest :app:lintDebug :core:lintDebug
```
