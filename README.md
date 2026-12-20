# Домашняя бухгалтерия

Учебная практика УП.01, вариант № 6. Автор — Немов Александр Сергеевич, группа 24ит17.

Android-приложение для личного учёта. Пользователь записывает доходы и расходы по счетам, задаёт месячные лимиты по категориям и просматривает диаграмму расходов. Приложение работает без интернета на Android 8.0 и новее. Интерфейс реализован на Kotlin и Jetpack Compose, данные хранятся в SQLite через Room.

## 03. Мобильное приложение

[Скачать APK v1.1](https://github.com/AlexIT17/home-accounting/releases/download/v1.1/HomeAccounting-1.1.apk) · [Релиз v1.1](https://github.com/AlexIT17/home-accounting/releases/tag/v1.1) · [Архив v1.0](https://github.com/AlexIT17/home-accounting/releases/tag/v1.0)

В версии 1.1 при сохранении операции, лимита или начального остатка приложение проверяет запись суммы. Для `000000` и `01234` появится подсказка. Суммы меньше рубля можно вводить как `0,50` или `0.50`. Нулевой остаток допустим при создании и изменении счёта.

| Счета | Журнал | Бюджеты | Отчёт |
|---|---|---|---|
| ![Счета](docs/03/home.png) | ![Журнал](docs/03/journal.png) | ![Бюджеты](docs/03/budgets.png) | ![Отчёт](docs/03/report.png) |

### Сборка и запуск

1. Откройте корневую папку проекта в Android Studio. Для сборки нужны Android SDK Platform 37, Build Tools 36.0.0 и JDK из Android Studio. В проект включён Gradle Wrapper 9.6.0.
2. Дождитесь Gradle Sync, выберите конфигурацию app и устройство с API 26 или выше. Нажмите Run.
3. Для сборки из PowerShell выполните `.\gradlew.bat assembleDebug`. Установите файл командой `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
4. Для выпуска используйте Build → Generate Signed App Bundle or APK → APK → release. Для установки обновления требуется тот же ключ подписи. Храните его отдельно от репозитория.

### Первое знакомство

При первом запуске доступны два счёта с нулевым остатком и пять категорий. Демонстрационные операции со скриншотов в базу не включены. В карточке счёта можно изменить начальную сумму. Категории открываются с экрана «Мои счета».

Откройте «Бюджеты» и установите лимит на продукты в 3 000 ₽. Через «Операция» добавьте покупку на 650 ₽ в этом же месяце. В бюджете останется 2 350 ₽. Измените сумму в журнале на 850 ₽ и проверьте остаток 2 150 ₽. Добавьте расход на транспорт и откройте «Отчёт», чтобы сравнить доли двух категорий.

### Реализация

- [Схема связей](docs/diagrams/Связи.png) и [исходник ER-диаграммы](docs/diagrams/entities.drawio).
- [Модели Room](app/src/main/java/ru/nemov/homeaccounting/data/Entities.kt) описывают счета, категории, операции и месячные лимиты. Даты хранятся в формате ГГГГ-ММ-ДД, суммы в целых копейках.
- [DAO и репозиторий](app/src/main/java/ru/nemov/homeaccounting/data/Database.kt) выполняют транзакции и SQL-запросы с JOIN, SUM и GROUP BY. Room копирует начальную базу из assets при первом запуске. Учебная база в docs содержит отдельный набор примеров.
- [Главный экран и навигация](app/src/main/java/ru/nemov/homeaccounting/MainActivity.kt) используют общее состояние BooksViewModel. В [формах](app/src/main/java/ru/nemov/homeaccounting/Forms.kt) каждый черновик хранится в FormViewModel своего экрана.
- [Правила расчётов и отбора](app/src/main/java/ru/nemov/homeaccounting/data/Rules.kt) проверяются [тестами JUnit](app/src/test/java/ru/nemov/homeaccounting/data/RulesTest.kt). Команда запуска — `.\gradlew.bat testDebugUnitTest`.

## 07. Тестирование

[Отчёт в PDF](docs/07_Тестирование_Немов.pdf) · [Тест-кейсы и матрица трассировки в Excel](docs/07_Тест-кейсы_Немов.xlsx) · [Снимки проверок](docs/07/screens/)

Контрольная версия после исправлений — коммит 55c3504. Публичный выпуск v1.0 остаётся исходной версией для воспроизведения трёх ошибок. В разделе 6 отчёта описаны четыре дефекта. В подразделе 6.5 приведено замечание преподавателя о ведущих нулях (BUG-004) и результаты проверки в [v1.1](https://github.com/AlexIT17/home-accounting/releases/tag/v1.1). В этом выпуске прошли все 29 тестов JUnit. В таблице ниже приведены результаты основного прогона задания 07 и дополнительной проверки TC-032.

| Проверка | Результат | Подтверждение |
|---|---|---|
| [JUnit и FakeStore](app/src/test/java/ru/nemov/homeaccounting) | 26 из 26 | [Gradle](docs/07/unit.png) |
| [Room в памяти](app/src/androidTest/java/ru/nemov/homeaccounting/DataTest.kt) | 12 на каждой из трёх конфигураций | [Gradle](docs/07/device.png) |
| [Compose и SQLite](app/src/androidTest/java/ru/nemov/homeaccounting/JourneyTest.kt) | 6 на каждой из трёх конфигураций | [Gradle](docs/07/device.png) |
| Функциональные сценарии | 32 из 32 (100 %). В основном прогоне после исправлений пройден 31 сценарий, в v1.1 дополнительно проверен TC-032 | [Таблица и трассировка](docs/07_Тест-кейсы_Немов.xlsx) |
| Покрытие строк пакета data | 71 из 74 (95,9 %) | [JaCoCo](docs/07/coverage.png), [XML](docs/07/accountingCoverage.xml) |

Для повторения проверки запустите эмулятор в Android Studio. Использовались API 26, 34 и 37. Тесты интерфейса очищают базу отдельной debug-сборки с идентификатором ru.nemov.homeaccounting.testing. База подписанного выпуска хранится отдельно.

Из корня проекта в PowerShell выполните команды по порядку.

```powershell
.\gradlew.bat test connectedAndroidTest
.\gradlew.bat :app:accountingCoverage
```

Первую команду в Linux и macOS можно запустить через `./gradlew test connectedAndroidTest`. Откройте отчёты в `app/build/reports/tests/testDebugUnitTest`, `app/build/reports/androidTests/connected/debug` и `app/build/reports/jacoco/accountingCoverage/html`. При проверке числа тестов на устройствах учитывайте, что на каждом эмуляторе должно выполниться 18 проверок. Если при повторном запуске возникает INSTALL_FAILED_ALREADY_EXISTS, удалите с тестового эмулятора только пакеты ru.nemov.homeaccounting.testing и ru.nemov.homeaccounting.testing.test и повторите запуск.

В столбце «Снимок» на листе «Тест-кейсы» приведены имена файлов из [docs/07/screens](docs/07/screens). Дополнительные снимки исходных ошибок — [BUG-001](docs/07/screens/after.png), [BUG-002](docs/07/screens/shift.png) и [BUG-003](docs/07/screens/wrong.png).

## Документы

| Задание | Редактируемый документ | Копия для просмотра |
|---|---|---|
| 08. Требования к программе | [Word](docs/08_Требования_Немов.docx) | [PDF](docs/08_Требования_Немов.pdf) |
| 01. Техническое задание | [Word](docs/01_ТЗ_Немов.docx) | [PDF](docs/01_ТЗ_Немов.pdf) |
| 02. Спецификация | [Word](docs/02_Спецификация_Немов.docx) | [PDF](docs/02_Спецификация_Немов.pdf) |
| 03. Пояснительная записка к приложению | [Word](docs/03_Приложение_Немов.docx) | [PDF](docs/03_Приложение_Немов.pdf) |
| 05. Варианты использования | [Word](docs/05_UseCase_Немов.docx) | [PDF](docs/05_UseCase_Немов.pdf) |
| 06. Макеты интерфейса | [Word](docs/06_Макеты_Немов.docx) | [PDF](docs/06_Макеты_Немов.pdf) |
| 07. Отчёт о тестировании | [Word](docs/07_Тестирование_Немов.docx) | [PDF](docs/07_Тестирование_Немов.pdf) |

В спецификации 02 для версии 1.1 приведены матрица трассировки 50 требований и пять диаграмм. В [каталоге диаграмм](docs/diagrams/) доступны редактируемые файлы draw.io и изображения PNG.

[Скрипт SQLite](schema.sql) создаёт учебную базу с десятью записями в каждой таблице. В [каталоге Room](docs/room/) находятся эта база и справочный листинг слоя данных. При первом запуске приложение использует отдельную базу с двумя счетами и пятью категориями без операций и бюджетов.

Диаграмма вариантов использования доступна в форматах [PNG](docs/diagrams/05_UseCase_Немов.png) и [draw.io](docs/diagrams/05_UseCase_Немов.drawio).

## Интерфейс

[Скачать интерактивный HTML-прототип 1.1](https://github.com/AlexIT17/home-accounting/raw/refs/heads/main/docs/06/06_%D0%9F%D1%80%D0%BE%D1%82%D0%BE%D1%82%D0%B8%D0%BF.html)

Откройте скачанный файл в браузере. В примере за декабрь на карте уже учтены доход 2 000 ₽ и проезд 350 ₽. Нажмите «+ Операция», проверьте отказ для `01234` и сохраните покупку на 650 ₽. Найдите «МОЛОКО», исправьте сумму на 850 ₽ и удалите запись. Обновление страницы возвращает исходные данные.

- [Плагин для импорта макетов в Figma](docs/06/Figma/)
- [Каркасы](docs/06/Wireframes/) и [макеты экранов](docs/06/Mockups/)
- [Компоненты интерфейса](docs/06/UI-kit.png)
- Схема переходов в форматах [PNG](docs/diagrams/06_Навигация.png) и [draw.io](docs/diagrams/06_Навигация.drawio)

Архив Figma до обновления 1.1 — [Прототип](https://www.figma.com/proto/RvqNberqSxudrrFbLJz1uO/Home?node-id=2-1730&page-id=1%3A5&scaling=contain) · [Макеты](https://www.figma.com/design/RvqNberqSxudrrFbLJz1uO). Для версии 1.1 используйте HTML и файлы импорта выше.
