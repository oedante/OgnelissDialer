# Разбор ошибок сборки

## `KSP failed with exit code: PROCESSING_ERROR`

```
e: [ksp] The name 'default' cannot be used because it is a Java keyword.
```

**Причина.** Hilt превращает имя `@Provides`-функции в имя генерируемого
Java-метода. Если оно совпадает с ключевым словом Java, генерация падает.

Коварство в том, что **из Kotlin-кода причина не видна**: компилятор
Kotlin не возражает против `fun default()`, потому что в Kotlin это
обычный идентификатор. Ошибка приходит только на этапе генерации,
и сообщение не указывает файл.

**Решение.** Все `@Provides` и `@Binds` функции называть с префиксом
`provide` / `bind`. Это не стиль, а защита: заодно закрывает `native`,
`final`, `static`, `record` и прочие слова, ключевые в Java,
но не в Kotlin.

Проверка добавлена в `scripts/prebuild_check.py` — ловит до сборки.

## Несовпадение версий KSP и Kotlin

```
ksp-2.2.10-2.0.2 is too old for kotlin-2.4.10.
```

**Причина.** KSP выпускается отдельно под каждую версию Kotlin, и его
версия состоит из двух частей: `<версия Kotlin>-<версия KSP>`.

**Решение.** В `gradle/libs.versions.toml` первая часть версии `ksp`
обязана совпадать с версией `kotlin`:

```toml
kotlin = "2.4.10"
ksp = "2.4.10-2.0.2"   # первая часть = версия Kotlin
```

Актуальную пару смотреть на https://github.com/google/ksp/releases.

Это самая частая причина, по которой проект «вдруг перестал собираться
после обновления Kotlin»: версия KSP обновляется отдельно и молча
отстаёт.

## `kotlinOptions is deprecated`

**Причина.** В Kotlin 2.x блок `kotlinOptions` заменён на
`compilerOptions` и в новых версиях даёт ошибку компиляции скрипта.

**Решение.** Вынести за блок `android { }`:

```kotlin
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
```

## `managedDevices.set(...)` и `useConnectedDevices.set(...)`

**Причина.** В расширении `baselineProfile` это не `Property`, а обычные
поля: изменяемая коллекция и булево значение.

**Решение.**
```kotlin
baselineProfile {
    managedDevices += "benchmarkDevice"
    useConnectedDevices = false
}
```

## PowerShell: свойство `-P…` с точками — в кавычках

`./gradlew help -Pandroid.debug.obsoleteApi=true` в PowerShell падает
с «Task '.debug.obsoleteApi=true' not found»: PowerShell режет аргумент
на первой точке. Аргумент `-P…` с точками пишется в кавычках:
`./gradlew help "-Pandroid.debug.obsoleteApi=true"` (11.10.2026).

## Предупреждения AGP 9 про устаревший DSL

Сообщения вида «API 'applicationVariants' is obsolete», «плагин
`org.jetbrains.kotlin.android` больше не требуется», «опция
`android.newDsl=false` устарела» — **предупреждения, а не ошибки**.
Они приходят от плагинов (Hilt, Baseline Profile), а не от нашего кода.

С 1.4.0 флаг `android.newDsl=false` снят (Baseline Profile 1.5.0), и этих
предупреждений быть не должно. Если появятся — команда
`./gradlew help "-Pandroid.debug.obsoleteApi=true"` покажет, какой плагин
зовёт старый API; откат описан в `RELEASE_NOTES_1.4.0.md`, §3.

Пока сборка идёт, трогать не нужно. Миграция на встроенную поддержку
Kotlin в AGP 9 — отдельная задача, и делать её стоит после того,
как Hilt и KSP выпустят совместимые версии.

## Модуль замеров мешает сборке

`:benchmark` нужен только для Baseline Profile и Macrobenchmark.
Если плагин конфликтует с версией AGP, модуль можно временно отключить:

1. Закомментировать `include(":benchmark")` в `settings.gradle.kts`
2. Закомментировать `baselineProfile(project(":benchmark"))`
   и `alias(libs.plugins.baselineprofile)` в `app/build.gradle.kts`

На работу приложения это не влияет — только на скорость холодного старта.

## `resourceConfigurations` в AGP 9

В AGP 9 свойство переименовано. Если появится ошибка, заменить в
`app/build.gradle.kts`:

```kotlin
// Было
resourceConfigurations += listOf("en", "ru")

// Стало
androidResources {
    localeFilters += listOf("en", "ru")
}
```

Смысл тот же: какие локали попадут в сборку. Список обязан совпадать
с `res/xml/locales_config.xml`, иначе выбор языка в приложении
покажет язык, которого в APK нет.

## Google Play: «APK подписаны другими сертификатами»

```
Добавленные ранее файлы APK подписаны сертификатами с цифровыми отпечатками
SHA1: BA:3B:…, а новый APK-файл – сертификатами с отпечатками SHA1: 90:CB:…
Используйте одинаковые сертификаты
```

**Причина (02.11.2026, 1.8.1):** архив распакован в чистую папку,
а `keystore.properties` не перенесён. Без него выпускная сборка
подписывалась отладочным ключом компьютера (90:CB:…), а Google Play
ждёт ключ загрузки приложения (BA:3B:…).

**Что делать:** перенести `keystore.properties` из прежней папки проекта
(и файл ключа `.jks`, если путь к нему в `storeFile` относительный —
по шаблону это `../ogneliss-release.jks`, то есть корень проекта)
и снова собрать `bundleRelease`. Проверить отпечаток до загрузки:

```powershell
keytool -printcert -jarfile app\build\outputs\bundle\release\app-release.aab
```

SHA1 должен совпасть с Play Console → «Подписи приложений» → «Ключ загрузки»: на 01.01.2027 —
`90:CB:C8:94:…` (прежний `BA:3B:66:1C:…` устарел). С 1.8.1 `bundleRelease` без
`keystore.properties` останавливается с ошибкой, а не подписывает
бандл отладочным ключом.

⚠️ `versionCode` в Play занимается только принятой загрузкой: отклонённый
бандл 49 номер не занял, поднимать версию не нужно.

## generateBaselineProfile: «окно другого приложения: android»

```
IllegalStateException: После подготовки вместо журнала открылся окно другого
приложения: android — замер был бы недостоверен.
> Task :benchmark:benchmarkDeviceNonMinifiedReleaseAndroidTest FAILED
```

**Причина (02.11.2026, 1.8.1):** на эмуляторе сборки профиля всплыло
окно «Process system isn't responding» — не отвечала сама система
эмулятора, а не приложение. Сразу после загрузки она ещё занята, графика
у образа `aosp-atd` программная, и на небыстром компьютере система
не успевает. Окно перекрыло журнал. Снимок экрана у такого образа
чёрный — смотреть надо дерево окон `setup-failed-*.xml`
(`benchmark/build/outputs/managed_device_android_test_additional_output/…`):
в нём заголовок окна (`android:id/alertTitle`).

**Что сделано:** подготовка (`DeviceSetup`) и генератор профиля нажимают
«Подождать» в окнах «не отвечает» и запускают приложение заново;
если приложение действительно упало, причина из буфера сбоев эмулятора
попадает в текст ошибки (`setup-failed-*-crash.txt` рядом со снимком).

**Если повторится:** запустить `generateBaselineProfile` ещё раз, ничего
тяжёлого параллельно не держа (браузер, вторая сборка). Выпуск это
не задерживает: `bundleRelease` берёт профиль, который уже лежит
в `app/src/release/generated/baselineProfiles`.

Строки `AssumptionViolatedException` в отчёте того же прогона — не ошибки:
так замеры пропускаются, пока собирается профиль.

## generateBaselineProfile: INSTALL_FAILED_UPDATE_INCOMPATIBLE

```
Existing package com.ogneliss.dialer signatures do not match newer version
> Task :benchmark:connectedNonMinifiedReleaseAndroidTest FAILED
```

**Причина:** во время сборки профиля к компьютеру был подключён телефон
с включённой отладкой по USB. Кроме эмулятора (benchmarkDevice), сборка
попыталась поставить тестовую версию и на телефон — а там стоит версия
из Google Play с другой подписью. Android отказывается ставить приложение
поверх с чужой подписью — и правильно делает.

**Что делать:** отключить телефон (или отладку по USB) на время
`generateBaselineProfile` — профиль собирается на эмуляторе.

⚠️ **Не удалять приложение с телефона**, чтобы «пропустить» установку:
вместе с ним удалятся заметки, отметки, напоминания и настройки.

В `benchmark/build.gradle.kts` стоит `useConnectedDevices = false`, но
плагин Baseline Profile 1.3.3 проверен только до AGP 9.0-alpha01 —
похоже, с AGP 9.3 он эту настройку соблюдает не полностью.

## GitHub, «Выпуск APK на GitHub»: «a release with the same tag name already exists»

04.11.2026, метка `v1.8.2`. Сборка, подпись и описание прошли, упал
последний шаг — `gh release create`.

**Причина.** Выпуск `v1.8.2` был создан на сайте («Draft a new release»,
12:08): сайт сам поставил метку, метка запустила сборку, а сборка
пыталась создать выпуск, который уже есть. В выпуске на сайте осталось
только «Full Changelog», без APK.

**Исправлено** (`.github/workflows/release.yml`, шаг «Выпуск на GitHub»):
если выпуск с этой меткой уже есть, сборка прикладывает к нему APK
и `.sha256` (`gh release upload --clobber`) и подменяет заголовок
и описание (`gh release edit`); нет — создаёт, как раньше. Выпускать
можно и меткой из командной строки, и кнопкой на сайте.

Перезапуск старой сборки `v1.8.2` («Re-run») не поможет: он берёт
workflow из той метки, где исправления ещё нет. Пустой выпуск `v1.8.2`
можно удалить на сайте (Releases → v1.8.2 → Delete; метка останется) —
его заменит `v1.9.0`.

## generateBaselineProfile: «does not specify a testedAbi» и «failed to report testSuiteFinished»

08.11.2026, 2.1.0, AGP 9.4.1. Сборка заканчивается BUILD SUCCESSFUL,
но в журнале два сообщения.

**«The device "benchmarkDevice" does not specify a "testedAbi"».**
`testedAbi = "x86_64"` в `benchmark/build.gradle.kts` задан с 1.6.0.
AGP 9.4.1 не передаёт это значение задаче подготовки устройства
(`benchmarkDeviceSetup`), а предупреждение печатает именно она.
Это ошибка AGP (её же описывают в других проектах для 9.4.1
и 9.5.0-alpha), менять ничего не нужно. Значение в настройках оставить:
в AGP 10 по умолчанию станет arm64-v8a, и без него замеры упадут.

**`failed to report testSuiteFinished … NullPointerException: Element at
index 1 is null`, затем «Could not find test-result.pb».** Падает
не наш код, а слушатель результатов AGP (`AndroidTestResultListener`)
при записи итогового отчёта: файл с результатами не пишется, сборка
не останавливается. Учтите: задача на управляемом устройстве может
пройти и тогда, когда тесты вообще не запустились.

**Как проверить, что профиль собран:** после задачи должны измениться
`app/src/release/generated/baselineProfiles/baseline-prof.txt`
и `startup-prof.txt` (`git status`). Изменились — профиль новый,
закоммитить оба файла. Не изменились — открыть отчёт
`benchmark/build/reports/androidTests/managedDevice/nonminifiedrelease/allDevices/index.html`
и посмотреть, выполнился ли `BaselineProfileGenerator.generate`.


## generateBaselineProfile: «adb.exe: device offline», затем «There were failing tests»

13.12.2026, 2.10.4, Windows. `assembleDebug` и `testDebugUnitTest` в том же
прогоне прошли, упала только сборка профиля:

```
> Task :benchmark:benchmarkDeviceNonMinifiedReleaseAndroidTest
Failed to list /sdcard/Android/media/com.ogneliss.benchmark/additional_test_output: * daemon not running; starting now at tcp:5037
* daemon started successfully
adb.exe: device offline
> There were failing tests. See the report at: …/managedDevice/nonminifiedrelease/benchmarkDevice/index.html
```

**Причина — связь с эмулятором, а не код.** «daemon not running; starting now»
значит, что посреди прогона пропал сервер adb, через который сборка говорит
с эмулятором. Его останавливает или перезапускает другая программа: чаще всего
Android Studio (открытая, со своим эмулятором или при обновлении SDK), adb
другой версии из второго SDK, `adb kill-server`. Новый сервер видит запущенный
сборкой эмулятор как offline, и тесты на нём засчитываются упавшими.

Рядом в журнале — «Observed package id 'emulator' in inconsistent location
'…\Sdk\emulator.backup'». В папке SDK две копии эмулятора; похоже, осталась
от прерванного обновления. Сборка берёт `Sdk\emulator`, копию пропускает,
но такая копия — признак, что обновление эмулятора могло не закончиться.

**Что делать:**

1. Закрыть Android Studio на время прогона и отключить телефон с отладкой
   по USB (см. INSTALL_FAILED_UPDATE_INCOMPATIBLE выше).
2. Убедиться, что в `%LOCALAPPDATA%\Android\Sdk\emulator` есть `emulator.exe`,
   и убрать из SDK папку `emulator.backup` (удалить или перенести). Если
   `emulator.exe` нет — переустановить Android Emulator в SDK Manager.
3. Перезапустить adb и собрать профиль заново:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" kill-server
   ./gradlew :app:generateBaselineProfile
   ```
4. Проверить результат, как в разделе про testedAbi выше: изменились
   `baseline-prof.txt` и `startup-prof.txt` — закоммитить оба.

Если упало снова, открыть отчёт из сообщения. «Instrumentation run failed»,
«device offline», «Process crashed» без нашего исключения — снова среда.
Наше исключение (например, «окно другого приложения») — разделы выше.

Выпуск это не задерживает: `bundleRelease` берёт профиль, который уже лежит
в `app/src/release/generated/baselineProfiles`.

## testDebugUnitTest на Windows: «Process 'Gradle Test Executor N' finished with non-zero exit value 2»

24.11.2026, 2.9.5, Windows. Перед этим — «Could not write '/127.0.0.1:…'. Connection reset
by peer»: процесс тестов умер целиком, а не упал отдельный тест.

**Причина найдена (2.9.7): `CrashHandler` вызывал `exitProcess(2)`.** Код 2 — его собственный.
Перехватчик падений приложения после записи в журнал передаёт исключение предыдущему
обработчику, а если его нет — завершал процесс с кодом 2. На телефоне предыдущий обработчик
есть всегда (его ставит Android), а в процессе unit-тестов — нет. Robolectric создаёт
приложение (`OgnelissApp.onCreate` → `CrashHandler.install`) заново для каждого теста:
обработчики выстраивались в цепочку, в конце которой — `exitProcess(2)`. Любое необработанное
исключение в фоновом потоке любого теста убивало весь процесс тестов — без отчёта JVM
(`hs_err`) и без упавшего теста в отчёте. Поэтому сбой случайный: 24.11 он один раз
повторился и на Linux, повторный прогон прошёл.

Исправлено в 2.9.7: обработчик ставится один раз; без предыдущего — как JVM по умолчанию
(стек в stderr, процесс живёт). Тест — `CrashHandlerTest`. Теперь такое исключение видно
в выводе тестов как «Exception in thread …», а процесс доходит до конца.

**Прежнее предположение (до 2.9.7) — галерея снимков (`ScreenGalleryTest`).** Она снимает сотни экранов
в одном процессе в режиме графики NATIVE; снимки — память вне кучи Java, сборщик мусора
её почти не видит. До 24.11.2026 снимки не освобождались, и память копилась (в 2.9.5 добавились
полноэкранные экраны вызова с градиентами). Ещё одна возможная причина — графическая
библиотека Robolectric под Windows своя, и рисование экрана вызова через неё до 2.9.5
не проверялось.

**Что сделано (24.11.2026, после 2.9.5):** снимок освобождается сразу после записи; процессу тестов — 2 ГБ кучи
(`maxHeapSize`, у Gradle по умолчанию 512 МБ) и не больше четырёх процессов.

**Если снова падает:**
1. `./gradlew testDebugUnitTest -PnoGallery` — все тесты без галереи. Проходит — дело
   в галерее.
2. `./gradlew testDebugUnitTest --tests "*ScreenGalleryTest"` — одна галерея; с
   `$env:GALLERY_ONLY="call_theme,call_flame"` — только нужные снимки.
3. Файл `app\hs_err_pid*.log`, если появился, — отчёт JVM о падении: прислать его.

## testDebugUnitTest на Windows: `CallScreenStartTest > фото звонящего прочитано…` FAILED (`AssertionError` на `assertNotNull`)

Автор, 26.11.2026, Windows: из 771 теста упал один, `CallScreenStartTest.kt:45`. Название
теста в консоли — «кракозябрами»: консоль Windows в cp866/cp1251, а имена тестов в UTF-8;
на результат это не влияет (в отчёте `app/build/reports/tests` имена читаются).

**Причина — тайм-аут, а не код экрана.** `CallScreenStart.read` ждёт настройки не дольше
`PREFS_BUDGET_MS` (250 мс): это главный поток при открытии экрана вызова, не успели —
значения по умолчанию (у фото звонящего это `null`). Robolectric создаёт контекст заново
в каждом тесте, а с ним и DataStore; тест вызывал `read` первым обращением к настройкам —
чтение с диска «холодное», и на Windows (медленнее файловые операции, антивирус) оно
не укладывалось в 250 мс. На Linux укладывается — поэтому у нас тест проходил.

**Исправлено (2.9.11):** тест сперва читает ожидаемое значение — это прогревает DataStore, —
и только потом `read`: проверяется обычный случай, настройки уже в памяти. Бюджет в коде
не менялся. Если похожее «не тот результат только на Windows» появится у другого теста с
`withTimeoutOrNull` — та же история: прогреть данные до проверяемого вызова.
