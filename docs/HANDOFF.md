# Ogneliss Dialer — передача в новый чат

Документ для продолжения работы в новом чате. Приложить к первому
сообщению вместе с архивом проекта.

## Что это

Android-диалер (замена системного) — `com.ogneliss.dialer`, бесплатная,
без рекламы и **без доступа в интернет** (это принцип, проверяется
`scripts/check_no_internet.sh`). В Google Play, сайт — ogneliss.ru/dialer.
С 1.5.7 код открыт: Apache 2.0 + NOTICE, github.com/oedante/OgnelissDialer;
название и значок — за автором (`TRADEMARKS.md`).
Автор — Олег (oedante@gmail.com), отзывы — Google Play и форум.

## 30.11.2026 — 2.9.27 (122): техдолг, этап 6б — устаревшие API, Room на Kotlin, снимки (этап 6 закончен)

Разбор — `docs/RELEASE_NOTES_2.9.27.md`. Подавления `DEPRECATION`: 55 → 20 (обзор и заплатка — агенты, проверено
и применено вручную): `CallDetailsCompat.state(call)` вместо `Call.getState()` (API 31+ — `details.state`), `BundleCompat`,
`locales[0]`, Room `fallbackToDestructiveMigration(dropAllTables = false)`. Room — `generateKotlin = true`, схемы те же.
Галерея: «сейчас» — сегодня 15:00 (`ScreenGalleryTest.now`), `ReminderDialog(nowMillis)`; тест контактов ждёт без хода
часов Compose; `CallScreenStart.read(prefsBudgetMs)` — запас в тестах значений. Следующий — этап 7: обзор окон UI.

## 29.11.2026 — 2.9.26 (121): техдолг, этап 6а — порядок «Назад»

Разбор — `docs/RELEASE_NOTES_2.9.26.md`. Обзор всех 16 `BackHandler` (окна — шторки, меню, диалоги — получают «Назад»
раньше экрана; внутри экрана спрашивается объявленный позже). Исправлено: журнал — поиск закрывается одним нажатием
(общий обработчик: выбор → поиск → набранное → клавиатура), открытие клавиатуры извне закрывает поиск; SMS — у поиска
появился обработчик, «новое сообщение» уступает выбору; настройки — поиск; «Правила номеров» — выбор; планшет
(`ListDetailHost`) — карточка справа; экран вызова — тональный набор и заметка; псевдозвонок — клавиатура. Страховка —
`BackPressTest` (4 теста: журнал, SMS, настройки, правила; без исправлений падают все). Заметки обзора устаревших API —
на этап 6б (2.9.27).

## 29.11.2026 — 2.9.25 (120): техдолг, этап 5д — контакты по частям (этап 5 закончен)

Разбор — `docs/RELEASE_NOTES_2.9.25.md`. `ui/screens/ContactsScreen.kt` — 935 строк из 1489: строка контакта —
`ContactRow.kt`; разделы списка («Избранные», буквы) — функции `LazyListScope` в `ContactsList.kt` с держателем
`ContactListEnv` (выбранный контакт и точка касания — `MutableState`); разбор по буквам с отбором и поиском —
`groupContacts` там же, обычная функция (`ContactGroupingTest`). Страховка — `ContactsScreenGalleryTest`: 13 состояний,
16 снимков, после каждого шага побайтно. Этап 5 закончен; следующий по плану — этап 6 (мелочи).

## 29.11.2026 — 2.9.24 (119): техдолг, этап 5г — настройки по частям

Разбор — `docs/RELEASE_NOTES_2.9.24.md`. `settings/Prefs.kt` — 848 строк из 1496: значения настроек —
`AppearanceValues.kt` и `BehaviorValues.kt` (тот же пакет, импорты в коде не менялись), ключи —
`PrefsKeys.kt` (`internal object PrefsKeys`, был `private object Keys`). Пять разборов, оторвавшихся от своих
перечислений, возвращены к ним. Страховка — `PrefsKeysTest`: имя, тип и строка всех 81 ключа сверены до и после
переноса; новая настройка — новая строка в его списке, старые не трогать. Следующий по плану — 5д: ContactsScreen.

## 29.11.2026 — 2.9.23 (118): «Правила номеров» — входящие и исходящие в одном месте

Разбор — `docs/RELEASE_NOTES_2.9.23.md`. Автор: «Можно блокировку объединить с настройкой правил исходящего
вызова. Сделать одно место для настройки правил входящих и исходящих». Экран `BlockListScreen` стал «Правилами
номеров»: белый и чёрный списки, под ними — «Исходящие: SIM по шаблону» (бывший `SimRulesScreen`; строки
и окно правила — `SimRuleParts.kt`, `LazyListScope.outgoingSimRules`), внизу — системный список. Пункты
настроек: в «Защите от спама» — один «Правила номеров» (ключ `block_list`; «Белый список» — `allow_list` — убран,
вёл туда же), в «SIM-картах» — «SIM по шаблону номера» (было «Карта по номеру», автор: «не понятно что
это. Может шаблон?»; маршрут `sim_rules` → тот же экран с `focusOutgoing`:
прокрутка к разделу исходящих, повторяется, пока списки догружаются и человек не тронул список). Хранение
правил не менялось: списки — Room, SIM по шаблону — Prefs (`sim_rules`). Следующий по плану техдолга — 5г:
Prefs, затем ContactsScreen.

## 29.11.2026 — 2.9.22 (117): белый и чёрный списки — своя SIM и время у каждого правила

Разбор — `docs/RELEASE_NOTES_2.9.22.md`. Просьба автора: каждое правило списка (номер или шаблон 8910*, +7910*, *495)
— для обеих SIM, только SIM 1 или только SIM 2. `RuleSim` (data/Models.kt: BOTH/SIM1/SIM2, `covers(slot)`; карта
неизвестна — действует), `NumberRule.sim` и `appliesTo(slot)`, колонка `number_rules.sim` (схема 10, `MIGRATION_9_10`,
прежние — 'both'), резервная копия — поле `sim`. Проверка по карте: вызов (`RulesRepository.decide(e164, slot)` из
`SpamInputCollector`), SMS и MMS (`subId` → `SimRepository.slotForSubscription`), папка «Заблокированные» в SMS (карта
последнего сообщения), пометка в журнале (карта строки). Окно правила (`AddRuleDialog`) — чипы «Обе SIM · SIM 1 · SIM 2»
при двух картах и режим правки (касание правила в списке, `vm.editRule`); в списке у правила одной карты — «Только SIM N».
Вслед — время у правила (автор: «включение правил по времени суток, например с 7:00 по 18:00»): `RuleTime`
(минуты от полуночи, [начало, конец), через полночь — тоже; начало = конец — всегда), `NumberRule.time`, колонки
`fromMinute`/`toMinute` (та же схема 10 и `MIGRATION_9_10` — выпуск один), копия — поля `from`/`to`. Минута — своя
у каждого места: вызов — сейчас, SMS — время получения, MMS — скачивания, папка SMS и журнал — последнего сообщения
или звонка (чтобы запись не меняла папку и пометку в течение дня). Окно правила — «Когда действует»: «Всегда · По
времени», у второго промежуток «9:00 – 18:00», касание конца — часы Material (`PickerDialog`); в списке — «9:00–18:00» со значком
часов. Общие правила защиты по SIM (`SpamSimScope`) остались как были — про поведение, не про номер. Порог Compose — 85/501/196
(лямбда-слот подписи правила, разбор в заметках). Окно правила целиком под Robolectric не снимается (и не снималось) —
чипы сняты отдельно (`RuleDialogGalleryTest`). Следующий по плану техдолга — 5г: Prefs, затем ContactsScreen.

## 29.11.2026 — 2.9.21 (116): техдолг, этап 5в — журнал по частям

Разбор — `docs/RELEASE_NOTES_2.9.21.md`, план — `docs/TECH_DEBT_PLAN.md` (следующий — 5г: Prefs, затем ContactsScreen).
`ui/screens/MainDialerScreen.kt` — 1514 строк из 2497 (кода 748). Вынесено: `JournalRows.kt` (`rememberJournalRows` →
`JournalRows`: готовые строки, закреплённые, дни и подписи, подсказки свайпа, контакты в поиске; 13 входов, 11 выходов),
`JournalDialogs.kt` (12 шторок и диалогов, состояние — объектом `MutableState`). Панель с клавиатурой (`controlPanel`)
осталась в экране. Страховка — `MainDialerScreenGalleryTest`: 15 состояний (телефон, боком, планшет), снимки `dialer_*`,
тест ждёт перечитывание журнала и поиск VM (`refreshJob`, `searchJob`) и кладёт выдачу поиска сам. Снимки — побайтно.
Проверки: см. «Итог прогона» в заметках. На телефоне не проверено.

## 29.11.2026 — 2.9.20 (115): техдолг, этап 5б — карточка абонента по частям

Разбор — `docs/RELEASE_NOTES_2.9.20.md`, план — `docs/TECH_DEBT_PLAN.md` (следующий — 5в: MainDialerScreen, затем Prefs,
ContactsScreen). `ui/screens/SubscriberScreen.kt` — 1306 строк из 2909 (кода 587). Вынесено: `SubscriberHeader.kt`
(`CardHeader`, `CardQuickActions`, постоянные обложки), `SubscriberSections.kt` (разделы списка — функции
`LazyListScope`: номера, заметка и метки, другие контакты, лента вызовов), `SubscriberDialogs.kt` (сводка, QR, выгрузка,
выбор номера, «Написать», напоминание, фото). Приём: изменяемое состояние куска передаётся объектом `MutableState`
(`val xState = remember { mutableStateOf(…) }; var x by xState`), в новой функции — снова `var x by xState`: тело
переносится дословно, чтения на прежних местах. Верхняя полоса с меню «Ещё» осталась в SubscriberScreen (23 параметра).
Страховка — `SubscriberScreenGalleryTest`: 20 состояний (телефон, высокое окно, планшет), даты — март 2025, каждое
состояние — отдельный тест (шторки прошлого снимка иначе оставались поверх). Снимки до и после — побайтно.
Проверки: см. «Итог прогона» в заметках. На телефоне не проверено.

## 29.11.2026 — 2.9.19 (114): техдолг, этап 5а — экран вызова по файлам

Разбор — `docs/RELEASE_NOTES_2.9.19.md`, план — `docs/TECH_DEBT_PLAN.md` (следующий — 5б: SubscriberScreen, затем
MainDialerScreen, Prefs, ContactsScreen). `call/InCallActivity.kt` (3056 строк) — десять файлов в `call/`: InCallActivity
(окно), InCallScreen (координатор: панели, фон, выбор раскладки), InCallCallerState (`rememberInCallCaller` — кто на
линии), InCallPortrait (стоя), InCallCompact (лёжа и «ноутбук»), InCallControls, InCallPanels, InCallCaller, InCallStatus,
InCallSecondLine. Страховка — `InCallScreenGalleryTest`: настоящая InCallActivity, вызовы — `android.telecom.Call`
через скрытый конструктор (`TestCalls` там же), 18 состояний (стоя, лёжа, планшет); таймер 00:00 — время соединения
в будущем; снимки до и после — побайтно. Раскладушка «ноутбуком» снимком не проверяется (у Robolectric нет сгиба).
Порог Compose — 85/499/196: Call и CallAudioState в новых местах вызова, разбор в заметках.
Проверки: см. «Итог прогона» в заметках. На телефоне не проверено.

## 29.11.2026 — 2.9.18 (113): техдолг, этап 4б — DialerViewModel по частям, вторая половина

Разбор — `docs/RELEASE_NOTES_2.9.18.md`, план — `docs/TECH_DEBT_PLAN.md` (следующий — этап 5: InCallActivity, затем
SubscriberScreen, MainDialerScreen, Prefs, ContactsScreen). `ui/DialerViewModel.kt` — 264 строки из 3756, 5 зависимостей:
координатор (выбор с перестройкой журнала, типы для экранов, уборка). Новые части `ui/vm`: JournalPart (чтение журнала,
догрузка, подписи, SIM, положение списков), SearchPart, RowsPart, DeletionPart, DialingPart (звонок, свайпы, окно SIM,
быстрый набор), OwnNumberPart; `CallActionsHolder` — один `CallActions` на VM и части. Осторожно: в части со своим
`refresh(force)` голое `refresh()` Kotlin связывает с `VmPart.refresh()` (через VmContext) — в JournalPart все вызовы
явно `refresh(force = true)`. Страховка — `DialerViewModelJournalTest` (7), написан до переноса; общие помощники тестов
VM — `DialerViewModelTestBase` (ожидание сдвигает часы главного потока Robolectric).
Проверки: 920 unit-тестов без ошибок; снимки 42 маршрутов — побайтно, кроме «О приложении» (версия); release без
предупреждений, 8,50 МБ; lint — 178; Compose — 85/499/188; audit.py, prebuild — 0. На телефоне не проверено.

## 29.11.2026 — 2.9.17 (112): техдолг, этап 4а — DialerViewModel по частям, первая половина

Разбор — `docs/RELEASE_NOTES_2.9.17.md`, план — `docs/TECH_DEBT_PLAN.md` (следующий — 4б: журнал, поиск, строки,
свайпы с SIM). `ui/DialerViewModel.kt` — 2819 строк из 3756, 24 зависимости из 30. Части — `ui/vm`: SwipeSettingsPart,
ArchivePart, SettingsPart, PinnedPart, NotesPart, RemindersPart, BlockingPart, ContactsPart, ToolsPart. У каждой —
интерфейс, VM реализует его делегированием (`ArchiveActions by parts.archive`): вызовы `vm.…` в экранах не менялись.
Общее — `VmContext` (@ViewModelScoped: область, UiState, сообщения, «перечитать журнал»), основа частей — `VmPart`,
набор — `VmParts`. Новый раздел VM — частью с интерфейсом, не методами в самой VM. Осторожно: путь вида
`ui/vm/*Part.kt` в комментарии Kotlin считает началом вложенного комментария — файл «пропадает», KSP пишет
«could not be resolved». Страховка — `DialerViewModelActionsTest` (10): видимый итог действий архива, закреплённых,
блокировки, напоминаний и т. д.; написан до переноса. Части отмечены `@Stable` (долгоживущие, публичное —
неизменные ссылки и потоки; в составные функции не передаются) — порог Compose не поднят.
Проверки: 913 unit-тестов без ошибок; снимки маршрутов — побайтно, кроме «О приложении» (версия) и «Оформления»
(пункт 2.9.16); release без предупреждений, 8,50 МБ; lint — 178; Compose — 85/499/188; audit.py, prebuild — 0.
На телефоне не проверено.

## 29.11.2026 — 2.9.16 (111): техдолг, этап 3 — RootScreen разнесён по файлам; «Не поворачивать экран»

Разбор — `docs/RELEASE_NOTES_2.9.16.md`, план — `docs/TECH_DEBT_PLAN.md` (следующий — этап 4: DialerViewModel).
`ui/RootScreen.kt` — 490 строк из 2063. Маршруты (43) разнесены графами по `ui/navigation`: `SectionRoutes`,
`SettingsRoutes`, `ToolRoutes`, а общее для них — в `RootRoutes`. Полосы и боковая полоса — `RootChrome.kt`;
возвращение в приложение, запросы снаружи, окно после звонка и события — `RootEffects.kt`; ещё
`SettingsCategoryHost.kt` и `ListDetailHost.kt`. Страховка — новый `RootScreenGalleryTest`: настоящий RootScreen,
42 маршрута; снимки до и после совпали побайтно. Тест остаётся для этапов 4–5. `audit.py` и правило
свайпа в `prebuild_check.py` читают новые файлы; обе проверки проверены от обратного. Порог стабильности
Compose: 85/499/188 — `RootRoutes` и `NavHostController` в трёх вызовах, разбор в заметках.
Форум 4PDA (lir44): «Не поворачивать экран» — `SwitchSetting.LOCK_PORTRAIT` в основном «Оформлении», копия для
окон до первого кадра — `util/OrientationLock.kt` (`mirror`). Применяется в MainActivity (сразу при
переключении), InCallActivity и FakeCallActivity. Значок `ScreenLockRotation` (Material Symbols).
Проверки: 903 unit-теста без ошибок (новые: RootScreenGalleryTest, OrientationLockTest, копия в SwitchSettingTest);
снимки маршрутов — побайтно, кроме «О приложении» (версия) и «Оформления» (новый пункт); release-сборка без
предупреждений, 8,50 МБ; lint — 178, как было; audit.py и prebuild_check.py — 0. На телефоне не проверено:
поворот экрана вызова при включённой настройке.

## 28.11.2026 — 2.9.15 (110): техдолг, этап 2б — настройки с выбором одним описанием; «Тип номера в уведомлении о вызове»

Разбор — `docs/RELEASE_NOTES_2.9.15.md`, план — `docs/TECH_DEBT_PLAN.md` (следующий — этап 3: RootScreen;
в конце — этап 7, обзор всех окон по просьбе автора). Однотипный выбор — `settings/ChoiceSetting.kt` (`Choices`,
27 штук): заголовок, варианты по порядку, подпись, пояснение, где значение в снимке, разбор и запись; особые
(язык, тема с акцентом, свайпы, свои фоны и картинки) — в SettingsCommands как были. Письмо пользователя «remove
the label mobile below the name» — переключатель `CALL_NOTIFICATION_NUMBER_TYPE` (по умолчанию вкл.), копия для
уведомления — `CallerCard.showNumberType` из `OgnelissInCallService`. Убран `merge_calls` («Группировать вызовы одного
номера» — с 1.5.5 ни на что не влиял); правила `audit.py` для переключателей и выборов переписаны под описания
(после 2.9.14 прежние молча ничего не проверяли).
Проверки: 899 unit-тестов (новые — ChoiceSettingTest: каждый вариант 27 выборов по кругу) — без ошибок; снимки галереи —
189 побайтно как в 2.9.14, шторка выбора — тоже; в настройках отличаются только «О приложении» (версия), «Экран вызова»
и «Журнал вызовов» (ссылка на расширенные: новый пункт / убранный); остальное — время; релизная сборка без
предупреждений, 8,50 МБ; lint — 178, новых нет (снятые строки journal_style — были бы неиспользуемыми);
стабильность Compose — как была; audit.py — 0. На телефоне не проверено: уведомление о входящем без «Мобильный».

## 28.11.2026 — 2.9.14 (109): техдолг, этап 2а — переключатели настроек одним описанием; «Записывать лог в файл» снова включается

Разбор — `docs/RELEASE_NOTES_2.9.14.md`, план — `docs/TECH_DEBT_PLAN.md` (следующий — 2б: настройки с выбором).
Переключатель — строка в `settings/SwitchSetting.kt` (ключ пункта, ключ хранения, умолчание, `mirror` в SmsSettings);
`Prefs.flow(s)`/`set(s, v)`/`switches` (потоки созданы заранее — их собирают в Compose), `settings[SwitchSetting.X]`
вместо 34 полей SettingsState, `SettingKind.Switch(SwitchSetting.X)` в реестре, `setSwitch` — только побочные действия.
Новому переключателю нужны строка в SwitchSetting, пункт реестра, значок (SettingIcons) и тексты.
Ключи хранения прежние, закреплены `SwitchSettingTest`. Попутно исправлено: «Записывать лог в файл» на экране всегда
«вкл.» (с 1.5.5, `fileLogging = true` в SettingsStateSource); умолчание «Входящий плашкой сверху» расходилось
(SettingsState — «вкл.», Prefs — по прошивке).
Проверки: 894 unit-теста (7 новых, 4 сверки списков ключей заменены одной) — без ошибок; снимки галереи: 195 побайтно
как до правки, в том числе все экраны настроек; отличаются только время (журнал, SMS, карточки, напоминания), дата
в переписке (эталон снят до полуночи по времени сообщений) и версия в «О приложении»; релизная сборка без
предупреждений, 8,48 МБ; lint — новых замечаний нет; стабильность Compose — как была (84/499/185); скрипты чисты.
На телефоне не проверено: «Записывать лог в файл» выкл. → вкл.; переключатели после обновления — прежние.

## 28.11.2026 — 2.9.13 (108): техдолг, этап 1 «страховка» — тесты экстренных номеров, ролей, переборы; CI всерьёз; подсветка T9 и маски «00/810»

Разбор — `docs/RELEASE_NOTES_2.9.13.md`, план всех этапов — `docs/TECH_DEBT_PLAN.md` (по внешнему аудиту
28.11.2026; автор: «давай сделаем план… и закроем техдолг»; что не делаем — этап 0 там же). Следующий —
этап 2: настройка одним описанием (сейчас новая настройка — восемь мест). Затем RootScreen, DialerViewModel,
остальные большие файлы — по одному за выпуск, поведение не меняется, снимки галереи до и после совпадают.
Новые тесты: `EmergencyCallsTest`, `RolesAndPermissionsTest`, `InvariantsTest` (перебор, seed постоянный);
галерея — `*_tablet`, `*_fold`, `*_land`, `*_rtl`. CI: запуск на `master` (было `main`/`develop` — не запускался
после слияния), модуль замеров — `:benchmark:compileBenchmarkBenchmarkKotlin` (было несуществующее
`assembleDebug || true`), `audit.py` с кодом ошибки, `scripts/compose_stability_check.py` (порог —
`compose_stability_baseline.json`; у себя метрики — с `--rerun`, иначе неполные), `scripts/apk_size_check.py`.
«Что нового» прошлых версий — `store/archive/`. Чек-лист выпуска — `docs/RELEASE_CHECKLIST.md`, раздел 0.
Проверки: 890 unit-тестов (36 новых) — без ошибок; релизная сборка без предупреждений, 8,5 МБ; lint — 0 ошибок,
новых предупреждений нет; скрипты `scripts/` — без замечаний (`oss_audit` — только локальный `local.properties`,
он в .gitignore). На телефоне не проверено: подсветка поиска с клавиатуры в именах с дефисом, маска «0049*».

## 26.11.2026 — 2.9.12 (107): по форуму — свои правила спама для SIM 2; предпросмотр экрана вызова; текст SMS до раскрытия

Разбор — `docs/RELEASE_NOTES_2.9.12.md`. Делалось как 2.9.11, но та уже ушла в выпуск (автор: «поднимай версию»):
содержимое 2.9.11 — до PR #62 включительно, правки по форуму (PR #63) — это 2.9.12.
`SpamSimScope.SEPARATE` + `Prefs.spamSim2Rules` (ключи `spam_sim2_*`, без них — как у SIM 1), `SpamPolicy.rulesFor`,
экран `SpamSim2Screen` (маршрут `spam_sim2`, пункт виден по `SettingsRegistry.visibleFor`); предпросмотр —
`FakeCall.preview` / `FakeCallActivity.EXTRA_PREVIEW` (тихо, без FakeTelecomCall), пункт `call_preview` и кнопка
в шторках `CALL_PREVIEW_KEYS` (шторка не закрывается); `sms_hide_text` → выбор `sms_text_mode`
(`sms/SmsTextMode.kt`, `UNTIL_EXPANDED` — BigTextStyle; старое «вкл.» = `HIDE`).
«Что нового»: `store/whats_new_2.9.12.txt` (2.9.11 уже в Google Play — сводный не нужен).
Проверки: 851 unit-тест — без ошибок; релизная сборка без предупреждений; lint — новых замечаний нет; скрипты
`scripts/` — без замечаний. На телефоне не проверено: входящие на каждую SIM в режиме «Свои для каждой SIM»,
предпросмотр (без звука, «Ответить» — вид разговора), уведомление SMS «до раскрытия».

## 25–26.11.2026 — 2.9.11 (106): «Карта по номеру»; подписи одного размера, колонка в две строки; «Создать» в заметках и напоминаниях; без «SIM для действий свайпа»

Разбор — `docs/RELEASE_NOTES_2.9.11.md`. 26.11 (автор: «пользователи просят звонки с разных SIM по маске
номера»; версию не поднимать — 2.9.11 ещё не выпускалась): `settings/SimRules.kt` (маска → слот, хранение
`sim_rules` строками «слот|маска»), `call/SimRouter.kt` («Карта для звонков и SMS» → правило; копии
настроек для `CallActions.placeCall`, чтение с ожиданием для службы), `OgnelissInCallService.pickAccountByRule`
отвечает на SELECT_PHONE_ACCOUNT (`CallManager.holdAccountChoice` прячет окно выбора на время), в
`performSwipe` при правиле — `call()` без окна (запомненная карта главнее правила); экран
`ui/screens/SimRulesScreen.kt`, маршрут `sim_rules`. Следом (автор): правила и по региону/оператору из реестра
(«Краснодар*», «МТС») — `SimRules.namePattern`/`nameMatches`/`operatorMatches`, `NumberFacts` из `NumberingPlan`
в `SimRouter.facts`; точность названия — как «+7 XXX». Сама по оператору карта не выбирается — только по правилу.
25.11: Четыре предложения обзора интерфейса (автор: «я с тобой согласен»).
`FitText.peers` — подпись ужимается по самой широкой из ряда (мерка полужирным): `ActionRow`
(`rowLabels`, `slotLabelRes`), `QuickAction.labelPeers` (карточка), `MenuTileRow`.
`LabeledIconButton.twoLineLabel` — колонка справа: две строки, `RailItem.railLabelRes` (мягкий перенос
в `rail_journal`/`rail_reminders`/`rail_fake_call`), `FitText.hyphenate` + `hyphenatesCleanly`; места
`heightIn(min = 68.dp)`. `ui/screens/NumberPick.kt` — выбор номера полем «Кому» (`NewMessageBar`,
`NewMessageSuggestions` с параметрами) для «Создать» в `NotesScreen`/`RemindersScreen` (`PanelCenter`).
`swipe_sim` убрана: `settings/SwipeSimMigration.kt` (DataMigration в `preferencesDataStore`) — «call» →
`call_sim1`/`call_sim2` во всех 8 ключах свайпов при FIRST/SECOND, ключ удаляется; трубка в строке —
`DialerViewModel.handsetAction` / `SwipeAction.handsetCall`.
«Что нового»: `store/whats_new_2.9.11.txt`; если 2.9.8–2.9.10 не публиковались —
`store/whats_new_2.9.11_since_2.9.7.txt`.
Проверки (26.11, с «Картой по номеру»): 846 unit-тестов — без ошибок; релизная сборка без предупреждений;
lint — новых замечаний нет; `prebuild_check`, `import_check`, `audit`, `ui_roles_check`, `check_no_internet`,
`check_ringing_flag`, `design_tokens_check`, `faq_site --check` — без замечаний. Перенос по слогам
на телефоне не проверен: в Robolectric правил переноса нет (колонка там — по мягкому переносу).
«Карта по номеру» на телефоне не проверена: звонок с правилом из журнала, карточки и из другого
приложения (вопрос «с какой SIM?» не должен появиться), правило по региону и оператору.

## 25.11.2026 — 2.9.10 (105): живой фон — облики, отсвет, батарея; имя «Ogneliss» в уведомлениях

Разбор — `docs/RELEASE_NOTES_2.9.10.md`. Номер — 2.9.10 (автор: «глобальных изменений нет»).
`call_emblem.png` выровнен по центру; `emblemRoom` — эмблема ниже строки состояния.
`call/AmbientPalettes.kt` — цвета обликов (`AmbientStyle` THEME, FLAME, ABSTRACT, SUNSET, NIGHT);
`AmbientArt.glowOf` — отсвет за эмблемой (готовится один раз); `rememberPowerSaveMode` — при
экономии энергии фон неподвижен; разговор > 12 с — 10 кадров/с (`FRAME_MS_CALM`, `CALM_SPEED`).
Имя приложения — `app_label` «Ogneliss», значок — `app_name` у `MainActivity`; `setSubText`
`notif_source_call`/`notif_source_sms` во всех уведомлениях звонков и SMS.
«Что нового»: `store/whats_new_2.9.10.txt`; если 2.9.8–2.9.9 не публиковались —
`store/whats_new_2.9.10_since_2.9.7.txt`.

## 25.11.2026 — 2.9.9 (104): «Назад» из разделов сворачивает приложение; колонка справа настраивается

Разбор — `docs/RELEASE_NOTES_2.9.9.md`. `ui/SectionNavigator.kt`: раздел — основание стека
(`open`: popUpTo прежнего основания inclusive + saveState, restoreState; `openFromOutside`;
`ensureRoot` — переписка снаружи поверх SMS, карточка из уведомления поверх журнала); основание
хранится в RootScreen (`rememberSaveable`). Маршрут контактов — `SectionNavigator.CONTACTS_ROUTE`.
Колонка: `RailItem` (`rail_items`, FolderOrder, «Журнал» обязателен), снизу вверх от кнопки
действия; экран — `MenuFoldersScreen` по маршруту `rail_items`, вход — с «Нижней панели».
2.9.8 в Google Play могла не уйти: «Что нового» — `store/whats_new_2.9.9.txt` (только 2.9.9)
и `store/whats_new_2.9.9_since_2.9.7.txt` (2.9.8 + 2.9.9).

## 25.11.2026 — 2.9.8 (103): форум — свайпы с SIM, длительность, спам по SIM, «Назад»; колонка справа; без Max

Разбор — `docs/RELEASE_NOTES_2.9.8.md`. `SwipeAction.CALL_SIM1/CALL_SIM2` (`simSlotOf`; значок
карты в `DirectActionHint`, в выборе — только при двух SIM). `call_log_duration` →
`Appearance.callLogDuration` → `CallLogCard` (`CallDurationText`). `spam_sim_scope` →
`SpamPolicy.Settings.simScope` + `SpamInput.simSlot` (`OgnelissCallScreeningService` по
`accountHandle`); не своя карта — `listsOnly()`. RootScreen: `openSectionAsRoot` — раздел,
открытый снаружи, — основание навигации; `openSection` без журнала в стеке — тоже основанием.
Колонка: «Меню» сверху, разделы и инструменты (`MenuTool.visible`, `SideRailState.tools` от
`OverflowMenu`), полоса у открытого раздела (`RailCell`); в шапке и в меню этого режима —
без «Меню» и «Инструментов». Max удалён (`SwipeAction.from("max")` → SMS).
В Google Play последней ушла 2.9.7 (автор, 25.11): «Что нового» для 2.9.8 — `store/whats_new_2.9.8.txt`;
сводные `…_since_2.9.0.txt` больше не нужны.

## 24.11.2026 — 2.9.7 (102): экран вызова сразу в своём виде; подписи состояния можно скрыть

Разбор — `docs/RELEASE_NOTES_2.9.7.md`. Письмо пользователя: «экран открывается с мельканием
классической темы» и «скрывать подписи „Входящий“, „Вызов“, оставив таймер».
`call/CallScreenStart.kt`: `InCallActivity`/`FakeCallActivity` до `setContent` читают снимок
настроек вида (`runBlocking`, 250 мс на настройки + 250 мс на свой снимок фона) — начальные
значения потоков; снимок фона — через `LocalStartBackground` в `rememberCustomCallBackground`.
Настройка `call_status_labels` (Экран вызова, расширенная): `CallStatusLabels.shown`,
`LocalCallStatusLabels`, `CallStatusPill(shown)` — прозрачная плашка, место и TalkBack остаются;
«На удержании», «Вызов завершён» и таймер видны всегда.
Тесты «exit value 2» (Windows, 2.9.5): причина — `CrashHandler` вызывал `exitProcess(2)` без
предыдущего обработчика (в unit-тестах его нет); теперь ставится один раз и процесс не убивает.
Для Google Play (последней ушла 2.9.0) — `store/whats_new_2.9.7_since_2.9.0.txt`.

## 24.11.2026 — 2.9.6 (101): настройки по-новому; разделы справа — действие внизу, «Меню» в шапке

Разбор — `docs/RELEASE_NOTES_2.9.6.md`. Автор: «в настройках у нас всё перемешано» → план,
«Согласен». `SettingsRegistry`: `QUICK_ACCESS` → `CONTACTS` («Контакты»: фото, формат имени,
сортировка, закреплённые, быстрый набор, картинки без фото, заметки, мессенджеры);
`GESTURES` — «Панель и жесты» (нижняя панель, запуск, свайпы, отклик); `CALL_LOG` — только
журнал; псевдозвонок — в `CALLS`; `MAINTENANCE` — «Данные» (копии заметок и SMS, выгрузка,
диагностика, сброс). Ключи настроек не менялись. `HOME_GROUPS`: новая группа «Контакты
и сообщения». Колонка справа: разделы сверху, кнопка действия внизу; «Меню» в шапке
(`SectionTopBar` → `SideRailState.listActions` → блок «Действия» в `OverflowMenu`,
`EndDrawer(fromTop)`); `SIDE_RAIL_WIDTH` 60 dp.
Для Google Play (последней ушла 2.9.0) — `store/whats_new_2.9.6_since_2.9.0.txt`.

## 23.11.2026 — 2.9.5 (100): *#06# показывает IMEI, сервисные коды — оба имени метода; облик «Пламя и лиса»

Разбор — `docs/RELEASE_NOTES_2.9.5.md`. Автор: «сервисные коды не работают». `*#06#`: `handleMmi`
разбирает только PIN/PUK → своё окно `ImeiDialog` (`CallActions.readImeis`, IMEI доступен
приложению SMS по умолчанию; иначе — «О телефоне»), `DialerViewModel.imeiInfo`.
`*#*#код#*#*`: `sendDialerSpecialCode` (имя в compileSdk 37), затем прежнее
`sendDialerSpecificSecretCode`. Коды производителей сторонней звонилке недоступны.
Облик живого фона «Пламя и лиса» (`call_ambient_style`, `AmbientStyle.FLAME` через
`LocalAmbientStyle` в `InCallActivity`/`FakeCallActivity`): цвета значка, эмблема
`call_emblem` над именем без фото, золотые волны от неё.
Дополнение 24.11: тесты на Windows падали с кодом 2 — галерея освобождает снимки, тестам 2 ГБ
кучи и до 4 процессов, `-PnoGallery` — без галереи (`docs/BUILD_TROUBLESHOOTING.md`).

## 23.11.2026 — 2.9.4 (99): отдельные значки «SMS» и «Контакты» приложение само не убирает

Разбор — `docs/RELEASE_NOTES_2.9.4.md`. Форум, oleg_p (S23 Ultra): значки пропали после
обновления. Сверка при запуске (`OgnelissApp`) — `SectionIcons.reconcile`: включённые в Android
значки главнее настройки (настройка → «вкл.»), убрать — только переключателем; строка
в журнале при каждой сверке. `Prefs.resetAll` сохраняет `section_icons`. Причина у oleg_p
по коду не установлена — вопросы к нему в заметках выпуска.

## 23.11.2026 — 2.9.3 (98): «Инструменты» меню как папки; проба — разделы справа

Разбор — `docs/RELEASE_NOTES_2.9.3.md`. `MenuTool` (порядок и показ строк «Инструментов»,
`Prefs.menuTools`, FolderOrder без обязательной строки) + значок «настроить» в `MenuActionRows`
через `LocalOpenMenuTools` → маршрут `menu_tools` (`MenuFoldersScreen` с `fixed`/`note`).
`Prefs.panelSide` → `RootScreen.sideMode` (PHONE/FOLDABLE) → `LocalSideRail` + `SideSectionRail`
справа от NavHost в разделах-списках; `ActionRow` в этом режиме передаёт центр и «Меню»
в `SideRailState` и не рисует ряд; `BottomControlPanel`/`ListPanel` — только поиск
и клавиатура. Полоса планшета — `MainSection.entries` (с «SMS»).
В Google Play последней ушла 2.9.0: сводный «Что нового» для выкладки — `store/whats_new_2.9.3_since_2.9.0.txt` (2.9.1–2.9.3); для 2.9.4 — `store/whats_new_2.9.4_since_2.9.0.txt`, для 2.9.5 — `store/whats_new_2.9.5_since_2.9.0.txt`.

## 23.11.2026 — 2.9.2 (97): нижняя панель «вариант А» и конструктор, «Меню» по высоте, клавиатура по скруглению

Разбор — `docs/RELEASE_NOTES_2.9.2.md`. `settings/PanelSlots` (4 места, порядок по роли SMS,
`place` — обмен, «Журнал» не убрать) + `Prefs.panelSlots` → `RootScreen` (`smsDefault` на
ON_RESUME) → `LocalPanelSlots` → `ActionRow`. Центр — `LabeledIconButton(filled)`,
описание для TalkBack — `contentDescription`. Конструктор — `ui/settings/PanelSlotsScreen`
(маршрут `panel_slots`, пункт в «Быстром доступе»). `SectionTopBar.onOpenMenu` — «Меню»
в «⋮». Заметки и напоминания — разделы (`ListPanel`, `SectionMenu`/`SectionLinks`,
`SIBLING_ROUTES`); `SearchBottomBar` удалён. `OverflowMenu`: разделы не с панели —
в «Инструментах», «Приложение» — `MenuTileRow`; `EndDrawer` — по высоте, к низу.
`OgnelissShapeTokens.dialKey` = `shapes.medium`. Значок `OgnelissIcons.Menu`.
Не сделано: белый текст в тёмной теме (автор не решил), разделы сбоку (проба).

## 23.11.2026 — 2.9.1 (96): форум — коды при наборе, одна карта для исходящих, скрытый текст SMS

Разбор — `docs/RELEASE_NOTES_2.9.1.md`. `ServiceCodes`; `OutgoingSim` (ключ `default_sim`) +
`SimCallPlan.outgoing` в `call`/`performSwipe`/`chooseSim`, клавиатуре и переписке;
`sms_hide_text` (`SmsSettings.hideText`, `MessageNotifications`); «Выделить текст» в панели
выбора переписки; `dynamic_color` — снова основной. Нижняя и боковая панель — варианты у автора.

## 22.11.2026 — 2.9.0 (95): тень под шапкой в переписке SMS и карточке

Разбор — `docs/RELEASE_NOTES_2.9.0.md`. `scrollEdgeFade(state, reverse)` у ленты переписки;
`Modifier.shadowBelow(visible)` у шапки карточки (список под шапкой); снимок `sms_chat_long`.

## 22.11.2026 — 2.8.9 (94): телефония необязательна (Google Play), кнопки со скруглением из настроек, стрелки по умолчанию

Разбор — `docs/RELEASE_NOTES_2.8.9.md`. Манифест: `android.hardware.telephony` —
`required="false"`; обёрнуты `NumberInfoRepository.deviceRegion` и `SmsSender.resolveSubId`.
`CallButtons` — прямоугольники `shapes.medium` с подписью внутри, `callButtonHeight()`;
`ComposeBar` — кнопки по середине строки поля (`COMPOSE_ROW`), счётчик под рядом.
`coloredCallArrows` по умолчанию `true`. «Что нового»: `whats_new_2.8.9.txt`
и сводный `whats_new_2.8.9_since_2.7.4.txt`.

## 22.11.2026 — 2.8.8 (93): книга контактов — только когда изменилась (к выкладке)

Разбор — `docs/RELEASE_NOTES_2.8.8.md`. `ContactsRepository.changeStamp` (число контактов
и избранных, время правки и удаления) + `ContactsStamp.mustRead`; `DialerViewModel.doRefresh`
читает книгу только при смене отметки, `contactsReadStamp` пишется вместе с показанным.
Лог автора (2.8.3, nubia) — без ошибок и предупреждений. «Что нового» для Play:
`whats_new_2.8.8.txt` и сводный `whats_new_2.8.8_since_2.7.4.txt`.

## 22.11.2026 — 2.8.7 (92): «Архив» в «Меню» SMS

Разбор — `docs/RELEASE_NOTES_2.8.7.md`. `SmsFolderRows(onArchive)` — «Архив» последней
строкой папок, как в журнале; снимок `menu_sms` в галерее.

## 21.11.2026 — 2.8.6 (91): основные и «Расширенные настройки», отключение уведомлений SMS

Разбор — `docs/RELEASE_NOTES_2.8.6.md`. `SettingEntry.advanced` + `SettingsCategory.ADVANCED`
(`SettingsRegistry.byCategory/advancedOf/screenOf/groupKey`): раздел — основное (≤ 8,
`SettingsRegistryTest`), «Расширенные» — по разделам; ссылка внизу раздела
(`onOpenAdvanced`), поиск и «Вопросы и ответы» ведут через `screenOf`. Настройка
`sms_notifications_off` (опасная, копия в `SmsSettings`): молчит
`MessageNotifications.showForAddress`, «не отправлено» и «MMS не скачано» остаются;
включённый опасный переключатель — красной строкой (`SettingsSwitchRow`).

## 21.11.2026 — 2.8.5 (90): «Заблокированные» в SMS, DAVx⁵, размер текста SMS, поиск, свайп вверх/вниз

Разбор — `docs/RELEASE_NOTES_2.8.5.md`. `SmsFolder.BLOCKED` / `SmsFolders.isBlocked`
(+ `DialerViewModel.numberRules`); `<queries>` SyncAdapter/AccountAuthenticator и
`AccountRules.owned`; настройка `sms_text_scale` (`LocalSmsTextScale`); `ContactSearch.rankLog`;
`AnswerMode.SWIPE_VERTICAL` / `VerticalSwipeToAnswer`. План «Расширенных настроек» — у автора.

## 18.11.2026 — 2.8.4 (89): сборка без предупреждений

Разбор — `docs/RELEASE_NOTES_2.8.4.md`. Самоуправляемые вызовы (`FakeTelecomCall.start`) —
подавление устаревания до решения о Jetpack `core-telecom`; галерея — правило v2.

## 18.11.2026 — 2.8.3 (88): SMS «разговором» на Android 11–12, портреты в уведомлениях круглые

Разбор — `docs/RELEASE_NOTES_2.8.3.md`. Ярлык переписки — `setExcludedFromSurfaces` только
с API 33 (androidx до 33 исключённый ярлык в систему не отдаёт); круглые портреты —
`CallerCard.portrait`.

## 18.11.2026 — 2.8.2 (87): портрет в уведомлениях о пропущенных и напоминаниях, свои картинки в уведомлениях

Разбор — `docs/RELEASE_NOTES_2.8.2.md`. `CallerCard.notifyWithPhoto` (уведомление сразу, с фото —
обновлением), `CallerCard.placeholder` (своя картинка при «Везде», настройки — через
`CallerCard.PrefsEntryPoint`).

## 18.11.2026 — 2.8.1 (86): подписи кнопок разговора над своим фоном вызова

Разбор — `docs/RELEASE_NOTES_2.8.1.md`. Цвет подписей — `customCallControlsColor`
(яркость низа снимка, `CallBackgroundLayer.CONTROLS_BAND_*`), задаётся нижней панели
в `InCallActivity` и `FakeCallActivity`.

## 18.11.2026 — 2.8.0 (85): свои картинки для контактов без фото и неизвестных номеров

Разбор — `docs/RELEASE_NOTES_2.8.0.md`. `ui/components/AvatarPictures.kt` (`LocalAvatarPictures`,
задаётся в `RootScreen`, `InCallActivity`; псевдозвонок — напрямую), файлы —
`CallBackgrounds.Kind.AVATAR_*`, настройки `avatar_no_photo` / `avatar_unknown` / `avatar_scope`
(`AvatarScope`) в разделе «Экран вызова».

## 17.11.2026 — 2.7.9 (84): имя из контактов во всплывающей плашке входящего

Разбор — `docs/RELEASE_NOTES_2.7.9.md`. Имя для уведомлений вызова — `CallerCard.Info.name`
(`PhoneLookup.DISPLAY_NAME`), подставляется в `CallForegroundService.build`.

## 17.11.2026 — 2.7.8 (83): псевдозвонок в Bluetooth-гарнитуре, машине и на часах

Разбор — `docs/RELEASE_NOTES_2.7.8.md`. Псевдозвонок — «свой вызов» приложения в системе
вызовов (`call/FakeTelecomCall.kt`: self-managed PhoneAccount, `FakeCallConnectionService`,
`FakeConnection`); экран (`FakeCallActivity`) создаёт вызов и следит за `FakeTelecomCall.state`.
Плавающий значок вызова — автор отказался (17.11.2026).

## 17.11.2026 — 2.7.7 (82): псевдозвонок по времени, «Контакты» на клавиатуре, кнопки окон

Разбор — `docs/RELEASE_NOTES_2.7.7.md`. Псевдозвонок по времени — уведомлением во весь
экран (`FakeCall.ringFromBackground`, канал `fake_call_ring`), снимает его
`FakeCallActivity.onCreate`. «Контакты» — `BottomControlPanel.onOpenContacts`. Кнопки
`OgnelissDialog` — `FlowRow`.

## 17.11.2026 — 2.7.6 (81): текст над своим фоном вызова под цвет снимка, латиница на клавишах

Разбор — `docs/RELEASE_NOTES_2.7.6.md`. Цвет текста над своим снимком —
`CallBackgroundLayer.darkTextOver` (яркость полосы — `CallBackgrounds.textBandLuminance`),
в экран — `OnPhotoColors(enabled, text)` и `LocalCallTextOnImage`; номер — `CallNumberText`
(общий для `InCallActivity` и `FakeCallActivity`). Клавиатура: латиница третьей строкой
(`Dialpad.kt`, `STACK_MIN` 58 dp).

## 17.11.2026 — 2.7.5 (80): «Меню» карточками, классическая клавиатура, свайпы как в почте, «Экран вызова»

Разбор — `docs/RELEASE_NOTES_2.7.5.md`. Автор выбрал по трём снимкам: «Меню» — вариант «А»
(`MenuFolders.kt`: `OgnelissCard`, строка 44 dp; `EndDrawer` — страница TINTED), клавиатура —
«А» (`Dialpad.kt`: цифра над буквами при ряде ≥ `STACK_MIN`, ниже — прежняя раскладка;
`CallButtons.kt` — круги `callCircleSize()`). Свайпы — `SwipeRevealRow.DirectActionHint`
(по `swipe_action_indicator.dart` почты). Раздел настроек `SettingsCategory.CALL_SCREEN`.
Уведомление SMS без фото — значок `ic_shortcut_sms`. Галерея: `GALLERY_ONLY=имя,имя`.

## 16.11.2026 — 2.7.4 (79): свой фон экрана вызова, «Меню»

Разбор — `docs/RELEASE_NOTES_2.7.4.md`. Фон: `call/CallBackgrounds.kt` (файлы),
`call/CallBackgroundLayer.kt` (какой слой рисовать), `CallScreenParts.CallCustomBackground`,
настройки `call_bg_incoming`/`call_bg_outgoing` (Choice, «Свой снимок» → PickVisualMedia
в `SettingsChoiceDialog`), направление — `CallManager.isIncomingCall`. «Меню»: «Приложение»
строками (`MenuActionRows`), «Настроить папки» — `OgnelissIcons.Tune`.

## 16.11.2026 — 2.7.3 (78): закрытие в окне обрезки фото, раздел запуска

Разбор — `docs/RELEASE_NOTES_2.7.3.md`. `PhotoCropDialog.clampOffset` — пустой
диапазон сдвига (горизонтальный снимок, погрешность дробей) больше не роняет окно
обрезки. `MainActivity`: чтение согласия и раздела запуска — после `super.onCreate`
(Hilt подставляет `startPrefs` там; в 2.7.0–2.7.2 настройка «При запуске открывать»
не работала).

## 16.11.2026 — 2.7.2 (77): повторное согласие с политикой 1.3

Разбор — `docs/RELEASE_NOTES_2.7.2.md`. `CONSENT_VERSION` = 2; принимавшим прежнюю
редакцию — `ConsentScreen(changes = …)`: «Политика обновлена» и карточка «Что
изменилось» (`CONSENT_CHANGES`, строка `consent_changes_v2`). Новая редакция —
поднять `CONSENT_VERSION` и добавить строку резюме в `CONSENT_CHANGES`.

## 16.11.2026 — 2.7.1 (76): перенос на новый телефон, политика 1.3

Разбор — `docs/RELEASE_NOTES_2.7.1.md`. Решение автора — вариант «Б»: при
копировании «телефон на телефон» данные человека переезжают, служебное — нет,
в облако — ничего.
- `data_extraction_rules.xml`: `device-transfer` — база, `datastore/`,
  `sms_settings.xml`; `cloud-backup` — всё исключено (`DeviceTransferTest` сверяет).
- `data/DeviceTransfer.kt`: метка установки в настройках (`install_id`) и в
  `no_backup`; перенос — уборка отложенных SMS, архива журнала, кэша контактов,
  T9, ключей избранного, SIM-кэша, псевдозвонка; перевзвод напоминаний.
  Вызов — первым делом в `OgnelissApp.onCreate`.
- Политика 1.3 (сайт 4 языка, приложение ru/en), FAQ «transfer» переписан.
- Карточка: «История» — только при записях.

## 15.11.2026 — 2.7.0 (75): единое оформление, форум, проверка безопасности

Разбор — `docs/RELEASE_NOTES_2.7.0.md`. Обзор 12 пунктов по отрисовке; решение
автора: «1–6, 9 делаем; 7 — где долгое нажатие и всплывающая форма (журнал,
контакты, SMS) оставить, остальное шторкой; 8–12 принимается».
- Общие куски: `ScreenTopBar`/`ScreenScaffold(topBarOverride)` — шапка;
  `EmptyStateLayout` — пустой экран; `OgnelissTextField` — поле ввода;
  `ChoiceSheet`/`SheetChoiceRow` — выбор; `RowIcon.tint()` — тон значка.
  `ui_roles_check.py` правила 7–9: TopAppBar, TextField, RadioButton — только в них.
- Тексты настроек короче (`SettingsTextLengthTest`), подробности — в FAQ.
- Кнопка псевдозвонка по умолчанию выключена; шторка-подсказка жестов удалена.
- Форум: «Цветные стрелки вызовов» (`CallArrowColor`), «При запуске открывать»
  (`StartSection`, `last_section`).
- Галерея: `ScreenGalleryTest` (Robolectric + `ui-test-junit4`, только тесты) —
  `app/build/gallery/`; ради неё заставка снимается по чтению согласия в
  `MainActivity` (`lifecycleScope`), а не по разметке.
- Безопасность: `data_extraction_rules.xml` — все домены; `Prefs.edit` не пишет
  в журнал номера и свои тексты; CSV — защита от формул; SMS из файла — только
  известные виды; `CallFromOtherApp` — номер только из `tel:`.

## 14.11.2026 — 2.6.0 (74): по форуму (oleg_p) и снимку скрытого номера

Разбор — `docs/RELEASE_NOTES_2.6.0.md`. 2.5.0 опубликована на форуме.
- Номер скрыт: `NumberPresentation` (CallLog NUMBER_PRESENTATION, «-1/-2/-3»);
  группа `hidden:…`, ничья; подпись `hiddenNumberLabel`; строка без кнопки вызова,
  свайпы по номеру пропускаются (`performSwipe`); карточка — серые `QuickAction(enabled)`,
  без «Номеров», заметки, отметки; блокировка — настройка `block_hidden`.
- Поиск по организации: `Contact.company/department/jobTitle` (в кэш не пишется),
  `ContactSearch.orgMatchesText`, T9 — с начала слова; экран «Контакты» —
  `ContactSearch.matchesListQuery` (имя, организация, заметка, номер); организация —
  в строке выдачи и в карточке.
- Фото «По ширине экрана»: `CallPhotoStyle.WIDTH`, `CallPhotoTop`, `photoTopHeight`
  (вызов и псевдозвонок).
- «Контакты»: поле поиска в нижней панели всегда (`ListPanel.onOpenSearch`,
  `PanelSearchButton`); пилюля над списком убрана.
- Отдельные значки «SMS»/«Контакты»: alias `.launcher.Messages/Contacts`
  (выключены в манифесте), настройка `section_icons`, `widget/SectionIcons.kt`;
  значок приложения при них открывает журнал (`MainActivity.sectionRouteOf`).
- `ui_roles_check.py`, правило 6: цвет и размер шрифта числом — только в теме.
- Крайние настройки (шрифт 160 %, масштаб 110 %, 360 dp): кнопки панели — равными
  долями (`ActionRow`), подпись не крупнее 15 dp (`LabeledIconButton.LABEL_MAX`),
  `FitText` в ряду внизу «Меню» и в имени на экране вызова.

## 14.11.2026 — 2.5.0 (73): по форуму и снимку SMS

Разбор — `docs/RELEASE_NOTES_2.5.0.md`. 2.4.1–2.4.5 не опубликованы — вошли в 2.5.0.
- SMS: ссылки, почта, номера, даты нажимаются (`sms/MessageLinks.kt`, `LinkedBody`).
- ACTION_CALL из других приложений: alias `.call.CallFromOtherApp` (только с CALL_PHONE).
- «Прямой вызов»/«Прямое SMS»: лаунчер (`DirectShortcutActivity`, CREATE_SHORTCUT)
  и «⋮» карточки; значок — `ContactShortcuts.direct`.
- Контакты: пилюля поиска над списком (`SearchPill`).
- Вибрация при ответе исходящего: `Prefs.vibrateOnConnect` (по умолчанию вкл.), «Жесты → Вибрация и звук».
- `prebuild_check.py`: activity-alias не ищется как класс.
- «Меню» переделано (автор, по снимкам): «Фильтры» — кнопкой у поиска (не папка);
  поиск — внизу; «Настроить папки» у журнала и контактов (`MenuFoldersScreen`,
  `FolderOrder`, маршруты `journal_folders`, `contact_folders`); инструменты — строками
  (`MenuActionRows`), приложение — значками с подписью внизу; подписи — обычным регистром, как
  подписи разделов (прописные выглядели жирнее; `ui_roles_check.py`, правило 5).

## 13.11.2026 — 2.4.5 (72): звонки в переписке по сторонам

Автор: «входящий и исходящий, как и текст, по разным сторонам экрана». `CallLine`
в ленте переписки: исходящий — справа, остальные — слева (было — по центру).
2.4.1–2.4.4 не опубликованы — вошли в 2.4.5. Разбор — `docs/RELEASE_NOTES_2.4.5.md`.

## 13.11.2026 — 2.4.4 (71): датчик приближения

Автор: «проверь работу датчика приближения». 2.4.1–2.4.3 не опубликованы — вошли в 2.4.4.
Разбор — `docs/RELEASE_NOTES_2.4.4.md`.
- `ProximityLock`: без часового предела (было `acquire(60 мин)` — через час экран у уха
  не гас); при закрытии — `release(waitForFar = true)`.
- `InCallActivity`: датчик — подпиской в `onCreate` (`lifecycleScope`), а не в композиции:
  громкая связь из уведомления вне экрана вызова отпускает датчик.
- `CallScreenRules.proximityWanted`: проводная гарнитура — без датчика (как AOSP).
- `SmartSpeakerPolicy.isNear`: «близко» — < min(максимум, 5 см), как в Android.
- Псевдозвонок — тот же датчик (`FakeCallActivity`, `onAtEarChanged`).

## 13.11.2026 — 2.4.3 (70): логика и отображение звонков

Автор: «логику звонков и их отображение тоже посмотри: входящие, параллельные,
переключение, удержание, создание конференции». 2.4.1 и 2.4.2 не опубликованы — вошли
в 2.4.3. Разбор — `docs/RELEASE_NOTES_2.4.3.md`.
- Экран вызова: имя/номер «залипают» только в пределах линии (`identityCall`);
  конференция — «Конференция» (`CallManager.isConference`), без заметки.
- Уведомление разговора — за текущей линией (`followCurrentLine` по `CallManager.revision`,
  `postOngoing` с подписью и началом); конференция в `onCallAdded` — не входящий.
- `CallLines.waitingAnswer`: удержать нельзя — только «Завершить текущий и ответить»
  (плашка и `ACTION_ANSWER` → `CallManager.answerWaiting`).
- `CallLines.swap`/`canSwap`: только между соединёнными линиями.
- Таймер: `CallScreenRules.connectedSince` (0 от сети — с момента, как увидели) и `timer` (часы).

## 13.11.2026 — 2.4.2 (69): надёжность

Автор по обзору «советы по UI, отладке и надёжности»: «Берём 1, 2, 3, 5, 7. Отклоняем 10.
Остальные в плане» (план — `docs/PROGRESS.md`, вверху). 2.4.1 (68) не опубликована и
вошла в 2.4.2 целиком. Разбор — `docs/RELEASE_NOTES_2.4.2.md`.
- Очередь SMS: строка помечается «отправляется» (отрицательный `atMillis`,
  `SmsQueueRules.claimMark`) и удаляется ПОСЛЕ отправки; прерванная отправка (пометка
  старше 2 мин) — текст в черновик. Схема базы та же. Из будильника — с запасом 6 с.
  WorkManager не взят: срочная задача на Android 8–11 требует видимого уведомления.
- `MessageNotifications.queuedToDraft` — одно уведомление, если отложенное не ушло.
- `CallLines` — правила линий без Telecom; `CallManager` только переводит Call в Line
  и выполняет решение; `CallLinesTest` — 20 сценариев.
- CI: `import_check`, `ui_roles_check`, `design_tokens_check` в «Проверках перед сборкой».
- Выбор номера: мессенджер — значок `Forum` (у `Chat` и `Message` один рисунок).
- **Отклонено автором — не предлагать снова:** портрет на кнопке «Меню», карточка абонента
  как карточка человека в почте, Mail Д9 и Д12.

## 12.11.2026, ночь — 2.4.1 (68): меню и выбор номера

Автор, по снимкам 2.4.0 (уже опубликована): «звонки зелёные, а SMS синие, сим-карту —
привычным образом» и «в боковых панелях слишком много пустого места и всегда разное
расположение элементов». Разбор — `docs/RELEASE_NOTES_2.4.1.md`.
- Выбор номера (`NumberPickerSheet`): звонок `CallGreen`, SMS `MessageBlue`, мессенджер
  тоновый; под кнопкой звонка — `SimBadge`, как в журнале (был красный кружок-счётчик).
- Меню (`OverflowMenu`): поиск, папки, инструменты — подряд сверху, пустое место внизу;
  плитки рядами с весами (FlowRow уводил вторую плитку вниз из-за округления); набор
  и порядок плиток одни во всех разделах; «Мой контакт» — везде
  (`rememberOwnContactEntry`); подпись части меню `MenuBand` — 48 dp всегда.

## 12.11.2026, ночь — 2.4.0 (67): единый вид

Автор (2.3.0 в выпуске): «во всём приложении в разных окнах, панелях, выпадающих
списках разные размеры шрифтов, акценты, оформление… как будто сшито из разных
кусков». Разбор — `docs/RELEASE_NOTES_2.4.0.md`; правила — дизайн-система, раздел
«Роли текста и значков» (в обоих репозиториях); проверка — `scripts/ui_roles_check.py`.
- Заголовок экрана — `titleLarge` («Журнал» как «Настройки»); окна — `SheetTitle` (titleMedium).
- Подписи в ленте — прописными целиком («ЗАКРЕПЛЁННЫЕ», «9 НОЯБРЯ · ПОНЕДЕЛЬНИК»).
- Пункты меню — `bodyLarge`, значки `onSurfaceVariant`.
- Карточка: значки сведений цветом акцента, отступ 16, вторая строка `bodyMedium` — как настройки.
- Чип «С заметкой» — без своего бирюзового.
- **Масштаб в окнах:** шторки, диалоги, меню — отдельные окна, плотность в них
  сбрасывалась на системную; теперь `ScaledWindow` / `ScaledSheetContent` (19 окон),
  проверка в `ui_roles_check.py`.
- **Шапка без поиска и фильтра:** поиск — пилюлей вверху «Меню», «Фильтры» — строкой
  в папках журнала.
- **Тесты параллельно:** `maxParallelForks` = половина ядер. Lint и release — друг
  за другом, не одной командой: вместе lint падает на сгенерированных файлах Hilt.
- **Календарь и часы** (напоминание, «Отправить позже», день рождения) — `PickerDialog`:
  окно приложения в его масштабе и теме; было — системные окна и `DatePickerDialog`
  Material, масштаб туда не доходил. `ui_roles_check.py`, правило 4, ловит готовые
  окна (`AlertDialog`, `DatePickerDialog`, `TimePickerDialog`).
- «⋮» шапки — только действия над списком; «Архив» журнала — только папкой в «Меню».
- Версия 2.4.0 (67), а не 2.3.1: 2.3.1 (66) с ветки была у автора на телефоне.

## 12.11.2026, вечер — 2.3.0 (65): второй вызов, удержание, конференция

Автор: «Логика работы со вторым вызовом во время разговора, удержанием вызова,
конференцией исправна?» и «давай поднимем версию до 2.3.0». Разбор —
`docs/RELEASE_NOTES_2.3.0.md`. Все правки — `call/CallManager.kt`, `InCallActivity.kt`,
`IncomingScreen.kt`, `OgnelissInCallService.kt`.
- «Переключить» — только `unhold()` удержанного (Telecom сам держит активный);
  было hold()+unhold() — двойной запрос удержания.
- «Завершить и ответить» — ответ после завершения текущего (как AnswerOnDisconnected
  системного диалера), запасной ответ через 2 с.
- «Удержать» — только при `CAPABILITY_HOLD`; при второй линии на удержании плитки
  нет (её дело — «Переключить»).
- «Добавить вызов» — и по ответу Telecom (`canAddCall`, `onCanAddCallChanged`).
- Удержанная линия — плашкой, касание переключает.
- Второй входящий при удержанном первом — экран будится (`IncomingScreen.talkingNow`).
- Открыто по плану (Dialer): поле поиска в шапке, портрет на кнопке «Меню»,
  Room `generateKotlin`. Mail: Д9 (вибрация у порога), Д12 (свайп по панели).
- Выпуск — меткой `v2.3.0`.

## 12.11.2026, вечер — 2.2.3 (64): по журналу с realme RMX1851

Автор прислал журнал пользователя с форума (ColorOS, Android 10, версии 2.1.0–2.1.2);
разбор — `docs/RELEASE_NOTES_2.2.3.md`.
- **Второй входящий во время разговора** больше не считается «экран вызова не появился»
  (`IncomingScreen.duringAnotherCall`): ложной полосы «Телефон не дал показать экран
  вызова» нет, экран у уха не будится.
- **Канал «Текущий вызов»** — новый, `call_ongoing_quiet`, без звука и вибрации; прежний
  удаляется (прошивка держала его со звуком уведомления).
- **Журнал разработчика:** отмена фоновых задач не пишется как сбой (`BlockedCallLog`,
  `CallEndWorker`); не тот файл при восстановлении копии — одной строкой.
- Плашка на этой прошивке — подтверждено журналом, исправлено в 2.2.2.
- 2.2.2 выпущена меткой `v2.2.2`; выпуск 2.2.3 — меткой `v2.2.3`.

## 12.11.2026, день — 2.2.2 (63): папки в меню журнала и контактов, значки настроек, плашка на ColorOS/MIUI

Разбор — `docs/RELEASE_NOTES_2.2.2.md`.
- **«Папки» в меню** журнала (`data/JournalFolders.kt`: все, пропущенные, ждут ответа,
  входящие, исходящие, незнакомые, «Архив») и контактов (отборы `ContactFilter`);
  общий компонент `ui/components/MenuFolders.kt`.
- **Настройки:** значок слева у каждой строки (`ui/settings/SettingIcons.kt`, тест
  `SettingIconsTest`) — как `SettingsItem` почты.
- **Переписка:** подпись дня плашкой, имя в шапке `titleMedium` — как беседа почты.
- **Плашка входящего** на MIUI/vivo/ColorOS: по умолчанию выключена, включённая —
  работает (`Prefs.incomingBanner`); под переключателем — что разрешить в телефоне.
- **Подсказка о свайпах** — полосой над журналом один раз (`Prefs.swipeHintDone`).
- Экран вызова проверен отрисовкой на 412 и 360 dp (шрифт до 160 %) — вёрстка держится.
- Не сделано по образцу почты: поле поиска в шапке, портрет на кнопке «Меню»;
  карточка абонента с карточкой человека в почте не сводилась (разные по сути экраны).

## 12.11.2026 — 2.2.1 (62): интерфейс по образцу Ogneliss Mail

Автор: «за референс UI возьмём Ogneliss Mail… масштаб тоже оттуда… чтобы два
приложения были полностью похожи по UI и организации элементов и данных. Давай
сделаем UI сначала». Разбор — `docs/RELEASE_NOTES_2.2.1.md`.
- **Масштаб и размер шрифта** — расчёт почты (`ui/theme/UiScale.kt`): «Авто» по 412 dp,
  85–110 %, ползунок «Размер шрифта» 80–160 %; размеры текста — Material 3, как в почте.
- **Шапка раздела** (`SectionTopBar`): название, поиск, фильтр, «⋮» — журнал, SMS, контакты.
- **Меню** — панель справа (`OverflowMenu` → `EndDrawer`): «Папки» SMS и плитки `TileGrid`.
- Дальше по образцу почты (не сделано): поле поиска в шапке, портрет на кнопке «Меню»,
  «папки» журнала (типы вызовов) в меню, экраны настроек и карточки — сверить с Mail.
- Выпуск — меткой `v2.2.1` (2.2.0 отдельной меткой не выпускалась).

## 11.11.2026, вечер — 2.2.0 (61): SMS как в мессенджерах, папки, виджет

Большой список автора «Делаем: …»; разбор — `docs/RELEASE_NOTES_2.2.0.md`.
- **Переписка:** черновики в базе, отмена отправки и «Отправить позже» — одна
  очередь `sms/SmsQueue.kt`; выбор нескольких (копировать, переслать, избранное,
  удалить); звонки в ленте с SIM (настройка); найденное — с подсветкой.
- **Список SMS:** поиск по тексту всех сообщений; папки (`SmsFolders`) — списком
  в шторке «Ещё», как «Папки» в меню Mail (автор: «за референс UI возьмём
  Ogneliss Mail»); автоудаление кодов (`OtpSweeper`); копия SMS в XML
  (`backup/SmsBackup.kt`).
- **Виджет «Закреплённые»** — звонок в одно касание (`widget/PinnedWidget.kt`).
- **База 9:** `sms_drafts`, `sms_scheduled`, `sms_starred`.
- **Дизайн-система:** Д1 (шкала текста Dialer) и Д9 (вибрация у порога) решены;
  в Mail осталось сделать по ним (документ — PR #90 в Mail).
- Метки `v2.1.3` на GitHub нет (последняя — `v2.1.2`); выпуск 2.2.0 — меткой `v2.2.0`.

## 11.11.2026 — 2.1.3 (60): новое SMS, центр панели, цвет входящих, протягивание

По снимкам автора с телефона; разбор — `docs/RELEASE_NOTES_2.1.3.md`.
- **Новое сообщение:** поле «Кому» на месте нижней панели, подсказки над ним снизу
  вверх (`ui/conversation/NewMessagePicker.kt`); окна по центру больше нет.
- **Центр панели — главное действие раздела** (`PanelCenter`, Д6): SMS — «Написать»,
  контакты — «Создать контакт»; плавающей «Написать» нет.
- **Входящие** — в тоне собеседника (`AvatarPalette.bubble`); время — одно на
  сообщения подряд.
- **Выбор протягиванием** по кружкам — журнал и SMS (`DragSelect.kt`).
- **Форма значков-виджетов** — настройка (`WidgetShape`, «Быстрый доступ»).
- 2.1.2 выпущен (метка `v2.1.2` на 5b10e79); выпуск 2.1.3 — меткой `v2.1.3`.

## 09.11.2026, вечер — 2.1.2 (59): значок снова тёмный

Автор: «давай вернёмся к предыдущему варианту иконки. И для SMS и контактов
переделай»; номер — «Версию сделаем 2.1.2» (`docs/RELEASE_NOTES_2.1.2.md`).
- **Значок приложения** — снова тёмный 1.5.5 (фон `#3A4450`, светло-серая трубка,
  золотое пламя, светлая лиса): `store/source/icon_master_1024.png`; значки
  `mipmap-*`, значок Play, баннер Play, `docs/www/app-icon.png` — пиксель в пиксель
  как в 1.5.5–2.0.x. Заставка — как до 2.1.0 (фон `#3A4450` в обеих темах,
  без подложки значка; `values-night/splash_colors.xml` удалён).
- **Светлый вариант сохранён:** `store/source/icon_master_light_1024.png`,
  `emblem_light_1024.png`, `scripts/make_light_master.py` (пишет только их).
- **Значки «SMS» и «Контакты»** — в стиле тёмного: облачко и силуэт цветом
  трубки, эмблема из значка с тёмным зазором вокруг, как у трубки
  (`scripts/make_section_icons.py`).
- **Автору:** значок в Play Console — `store/play_icon_512.png`, баннер —
  `store/play_feature_1024x500.png` (если светлые уже загружены); сайт —
  `docs/www/app-icon.png` в `site/` репозитория Mail, если там светлый.

## 09.11.2026 — 2.1.1 (58): значки разделов, режим выбора, пометка SIM

v2.1.0 опубликован на GitHub (метка на 2bbc5ff), скачан не был; 2.1.1 — по
решению автора («Поднимай до 2.1.1»), разбор — `docs/RELEASE_NOTES_2.1.1.md`.
- **Режим выбора:** действия внизу (`SelectionBottomBar`, Д2), отметка 24 dp
  (`SelectionMark`) — список не сдвигается.
- **«Ответить» слева** — настройка (`Prefs.swapAnswer`); «Памятка о мошенниках» —
  в «Защите». **Напоминания:** «Позвонить» — своим окном (`CallNumberActivity`,
  на Samsung был выбор приложения без нас); без точных будильников — к сроку
  ступенями (`CallbackReminder.inexactWake`).
- **Значки «SMS» и «Контакты»** — по снимку автора («не соответствуют основному
  значку»): того же семейства, что светлый значок приложения — графитовое
  облачко и силуэт человека с пламенем и лисой (`scripts/make_section_icons.py`,
  эмблема — `store/source/emblem_1024.png` из `make_light_master.py`).
  09.11.2026 вечером переделаны под тёмный значок — раздел выше.
- **Виджет** рисует значок картинкой сам (`widget/WidgetIcon.kt`): 64 dp вместо
  48, без подписи, форма — маска системы, а на MIUI/vivo/ColorOS при круглой
  маске — скруглённый квадрат, как у их лаунчеров; счётчик — на углу значка.
- **Пометка SIM** («▯1» в строках журнала и SMS) — без подложки, значок и цифра
  цветом карты; в поле ввода — «▯ SIM 1» без второй цифры (автор: «заливка SIM
  смотрится странно»); выбор SIM в поле ввода — компактная кнопка «▯1» 48 dp.

## 08.11.2026, вечер — 2.1.0 (57): плашка входящего, светлый значок, слияние в master

- **Входящий плашкой — по умолчанию**, с фото контакта и типом номера
  (`call/CallerCard.kt`); плашка держится, пока звонит; экран погас и включили —
  экран вызова. Разбор — `docs/RELEASE_NOTES_2.1.0.md`, шестая серия.
- **Светлый значок** (фон `#F2F5FA`, графитовая трубка, пламя и лиса прежние):
  `scripts/make_light_master.py` → `make_icons.py`; тёмный исходник 1.5.5 —
  `store/source/icon_master_dark_1024.png` (из него и монохромный слой).
  09.11.2026 автор вернул тёмный — раздел «значок снова тёмный» выше.
- Ветка `ccr-afe8e468-414w5e` слита в `master` по просьбе автора — выпуск
  запускает он (метка `v2.1.0`, `.github/workflows/release.yml`).

## 08.11.2026 — 2.1.0 (57) дополнена: прошивки, SMS без выбора, тихий интерфейс

- **Правила автора:** приложение работает как ожидается на любой прошивке, с Google
  и без, без выбора со стороны человека; ошибки и пояснения не показываются —
  действие выполняется или пропускается; человеку — только критичное с кнопкой
  (принцип 5 `docs/OGNELISS_DESIGN_SYSTEM.md`).
- **Роль SMS:** сама просится только там, где по умолчанию нет приложения с RCS
  (`SmsRole.autoOfferAllowed`); иначе режим «спутник» — «Написать» открывает
  приложение SMS по умолчанию. Настройки `sms_in_app` больше нет.
- **Звонки на прошивках** — `docs/OEM_COMPAT.md`, раздел 2.1.0; **SMS и тихий
  интерфейс** — `docs/RELEASE_NOTES_2.1.0.md`, третья и четвёртая серии.
- Сборка в облаке: зеркало Maven Central от Google — `~/.gradle/init.d/central-mirror.gradle`
  (Maven Central отвечал 429), Robolectric — `robolectric.dependency.repo.url`.

## Сделано 07.11.2026, вторая сессия — 2.1.0 (57)

По списку автора: SMS — свои свайпы («SMS» / «Удалить»), дни, закреплённые переписки,
перелистывание журнал ⇄ SMS ⇄ контакты, каркас без верхней строки и «Написать» кнопкой;
SIM порядковым номером в переписке; цвета SIM (`ui/theme/SimColors.kt`); серые кнопки
звонка и SMS, когда нельзя (`util/CallAvailability.kt`); раздел настроек «SMS» и новые
группы главного экрана. Разбор — `docs/RELEASE_NOTES_2.1.0.md`; сравнение с почтой
и предложения — `docs/MAIL_COMPARISON.md`.

Сборка в облаке: окружение «Ogneliss» (dl.google.com, downloads.gradle.org) — SDK
ставится `sdkmanager "platforms;android-37.0" "build-tools;37.0.0"`; демону Gradle нужен
JDK 17 (`apt-get install openjdk-17-jdk-headless`, в `~/.gradle/gradle.properties`
`org.gradle.java.installations.paths`), а строку `toolchainVendor` в
`gradle/gradle-daemon-jvm.properties` убирать только локально (foojay закрыт).
Тесты — с `LANG=C.UTF-8` и `-Dsun.jnu.encoding=UTF-8` (кириллица в именах тестов).

## Следующая сессия (список от 07.11.2026)

**Прочитать сначала:** этот файл → `docs/PROGRESS.md` (раздел 2.0.0–2.0.2) →
`docs/RELEASE_NOTES_2.0.0.md`, `2.0.1`, `2.0.2` → `store/PLAY_DECLARATION_2.0.0.md` →
`docs/OEM_COMPAT.md` §2.0.0. В коде: `sms/` (SmsRole, SmsSender, MessageStore,
MessageNotifications, OtpDetector), `ui/conversation/`, `ui/RootScreen.kt` (маршруты, окно
после звонка), `MainActivity.kt` (запрос ролей), `util/RoleAccess.kt`.

**Автор — 2.1.0 (57) вместо 2.0.2:** AAB 2.1.0 в тест, «Что нового» — `store/whats_new_2.1.0.txt`;
проверить на телефоне то же, что ниже, плюс: свайпы SMS («SMS» / «Удалить», Настройки → SMS),
закрепление переписки, дни, перелистывание журнал ⇄ SMS ⇄ контакты, серые кнопки в режиме
полёта и без SIM, цвета SIM при двух картах, выбор «SIM 1 / SIM 2» в переписке, шторку «Ещё» в SMS.

**Автор — сборка и проверка (список для 2.0.2, остаётся в силе):**
- собирать из чистой папки или после `git pull`: старый `data/JournalSource.kt` в рабочей
  папке ломает сборку;
- журнал — только звонки, касание — карточка звонков;
- раздел «SMS»: список, поиск в «Ещё», свайп одним действием и панелью кнопок,
  «Удалить из журнала» = удалить переписку с подтверждением; долгое нажатие — карточки,
  «Ещё → Удалить переписку»;
- окно после звонка: поговорить → на рабочий стол → «Позвонить» из браузера — должен открыться
  набор с номером, а не заметка прошлого звонка;
- роль SMS — кнопкой в разделе SMS (с 2.12.4 сама не просится), затем уведомления; входящее SMS — ответ из шторки,
  «Копировать код»; MMS с картинкой; две SIM — карта в строке ввода;
- «Мой контакт» — все номера и почта, портрет;
- фото контакта на весь экран — приближение вокруг пальцев (2.0.2);
- при сбое — `ogneliss.log` и снимки экрана в чат.

**Автор — Google Play:**
- AAB 2.1.0 (57) в тест; «Что нового» — `store/whats_new_2.1.0.txt`;
- обновить декларацию SMS и снять видео (`PLAY_DECLARATION_2.0.0.md` §2–5);
- декларация контактов — до 27.01.2027 (§9);
- описание и краткое описание — `store/LISTING_*.md`; Data safety — без изменений;
- сайт с политикой 1.2 выложить до отправки на проверку (архивы сайта от 06–07.11.2026).

**Следующая сессия (Claude) — по итогам проверки:**
- исправления по логу и снимкам; если 2.1.0 уже загружена — сначала спросить про 2.1.1;
- предложено, ждёт решения автора: страница FAQ на ogneliss.ru (нужны правила nginx);
- старые открытые пункты (`PROGRESS.md`): вычитка de/fr носителем, Room
  `generateKotlin`, метка `v2.1.0` для APK на GitHub (секреты `APK_*`), автопроверка GitHub
  на `main`/`develop` при работе в `master`, чтение журнала без роли «Телефон»;
- лето 2027, targetSdk 38: `MANAGE_CONTACTS` или системные `ACTION_INSERT`/`ACTION_EDIT`
  (`PLAY_COMPLIANCE.md`).

## Состояние

- **2.1.0** (versionCode 57) — к выпуску (`docs/RELEASE_NOTES_2.1.0.md`): SMS как журнал, раздел
  настроек «SMS», цвета SIM, серые кнопки без связи. Номер — решение автора 07.11.2026;
  2.1.0 включает всё из 2.0.2.
- **2.0.2** (versionCode 56) — к выпуску (`docs/RELEASE_NOTES_2.0.2.md`); 2.0.1 (55) ушла в тестирование
  07.11.2026, 2.0.0 (54) — 06.11.2026 (`docs/RELEASE_NOTES_2.0.0.md`). Ветка `sms` влита в `master`
  и держится равной ему. Последний коммит сессии 07.11.2026 — `3f8b30b` (два предупреждения
  компилятора: AutoRedial, PhotoViewer).
  SMS и MMS по выбору человека: «Писать SMS в диалере» (нужна роль телефона,
  `SmsSettings.composeHere`), роль SMS по умолчанию — история, приём, MMS, уведомления с ответом,
  «ответить сообщением». **Журнал — только звонки** (решение автора 07.11.2026; смешанная лента
  и `JournalSource` удалены в 2.0.2). SMS — раздел «SMS» на нижней панели (`MainSection.MESSAGES`,
  `ui/conversation/MessagesScreen.kt` + `MessagesViewModel.kt`): свайпы как в журнале
  (`threadAsGroup`), карточки по долгому нажатию (`CardsOrigin.MESSAGES`). Переписка —
  `ConversationScreen`, маршрут `ConversationRequest.ROUTE`, все «Написать» идут намерением SENDTO
  себе (`ExternalApps.smsIntent`). Роль SMS — `SmsRole.isDefault` через RoleManager (на nubia
  Android 15 `getDefaultSmsPackage` врал); запрос — только по кнопке (до 2.12.4 — сразу после роли телефона);
  отказ разбирает `util/RoleAccess.kt` + `RoleHelpDialog` («ограниченные настройки» Android 15
  для установленных из файла). Коды — `OtpDetector` (на устройстве, тесты), буфер — `SmsClipboard`
  (EXTRA_IS_SENSITIVE). Автовставку кода в чужие поля не делаем. Play — `PLAY_COMPLIANCE.md` §1а/§1б,
  декларации — `store/PLAY_DECLARATION_2.0.0.md`; политика конфиденциальности 1.2. INTERNET
  по-прежнему нет: MMS передаёт система.
- **1.3.1** (versionCode 29) — выпуск без обоев: подтверждение
  необратимых действий, закреплённые при пустом журнале, имя на обложке
  (`docs/RELEASE_NOTES_1.3.1.md`). Внутренний тест → рабочая версия.
- **1.9.0** (versionCode 53, база 8) — к выпуску (`docs/RELEASE_NOTES_1.9.0.md`): «Оформление» как в Ogneliss Mail —
  **свой акцент** (12 готовых и свой цвет, в окне «Цветовой темы» — `ColorThemeDialog`, хранится вместе с темой
  строкой «ТЕМА|#AARRGGBB»), **шрифт** (системный / Roboto из `res/font` / Noto Serif / Roboto Condensed —
  `typographyFor`), **скругление** (× 0,5 / 1 / 1,4 — `CornerScale`, `shapesFor`), **плотность** журнала
  и контактов (`LocalAppearance.rowPadding`, `avatarSize`). Тема строится из `ThemeLook` (`Prefs.themeLook`).
  1.8.4 отдельно не выпускалась — всё ниже входит в 1.9.0.
- **1.8.4** (versionCode 52, база 8) — не выпускалась, вошла в 1.9.0 (`docs/RELEASE_NOTES_1.8.4.md`): автор сравнил экраны
  с Ogneliss Mail — почта стояла на теме «Графит». **Цветовые темы как в почте** (Классика, Небо, Океан,
  Лес, Закат, Графит, Полночь; Оформление → «Цветовая тема»; расчёт `ThemePresetMath` — перенос
  `theme_palette.dart`/`AccentFit`, применение `ThemePresets`; «Классика» — прежние цвета).
  **Плотность как в почте:** строки `OgnelissRowLayout` (двухстрочная 56 dp вместо 72), заголовок
  верхней панели +16 dp, карточки 20 dp. **Шапка карточки:** страница заходит на фото листом 28 dp,
  затемнение под именем тоном снимка (`PhotoPalette`), параллакс, нажатие — фото на весь экран
  (`PhotoViewerDialog`). **Живой фон вызова:** цветовые поля из снимка звонящего или темы, градиенты
  с матрицей, без искр. В 1.8.4 всё из 1.8.3.
- **1.8.3** (versionCode 51, база 8) — к тесту (`docs/RELEASE_NOTES_1.8.3.md`): сигнал перед мелодией
  остался и в 1.8.2 — всплывающее уведомление входящего больше не ставится сразу при блокировке,
  только если экран вызова не показался за 1,5 с (`IncomingScreen.checkShown`); `setOnlyAlertOnce`
  у уведомления вызова; звук обоих каналов вызова — в журнал. В 1.8.3 всё из 1.8.2.
- **1.8.2** (versionCode 50, база 8) — к тесту (`docs/RELEASE_NOTES_1.8.2.md`): жалоба на 1.8.1
  «перед звонком сначала сигнал уведомления» — звенел канал входящих со звуком (первая сборка 1.8.1);
  канал без звука `call_incoming_silent` выходит отдельным номером, звук канала пишется в журнал
  (`IncomingScreen.logChannelSound`). `bundleRelease` без `keystore.properties` не собирается.
  В 1.8.2 всё из 1.8.1.
- **1.8.1** (versionCode 49, база 8) — к внутреннему тесту (`docs/RELEASE_NOTES_1.8.1.md`), по отзыву
  тестировщика 1.8.0 (realme, Android 10: «при звонке не загорается экран») и задачам автора:
  **входящий при выключенном или заблокированном экране** — экран включаем сами (`IncomingScreen.wake`,
  не при «Не беспокоить»), сразу уведомление с полноэкранным показом и кнопками; окно сообщает,
  показалось ли (`onStart/onStop`), не показалось за 1,5 с — уведомление с кнопками;
  **датчик приближения только у уха** (`CallScreenRules.proximityWanted`, `ProximityLock.hold`), пока
  звонит — экран не гаснет. **Экран вызова на любом телефоне:** клавиши тонального набора прячут кнопки
  разговора и ниже по месту (`dtmfKeyHeightDp`), середина панели прокручивается, главные кнопки
  прибиты к низу; лёжа — кнопки разговора справа; 90 % по умолчанию — не поверх увеличенного
  «Размера экрана» и не на планшете. **Волны от имени**, когда нет фото. Вопрос «только
  номеронабиратель, звонки — системным» разобран (раздел 5 заметок): как просили — нельзя, автор:
  «Оставить как есть». **Прошивки** (`docs/OEM_COMPAT.md`): экран входящего на Xiaomi, vivo,
  OPPO/realme/OnePlus и полноэкранные уведомления Android 14+ (`IncomingCallAccess`: шаг мастера,
  строка в «Разрешениях», пункт настроек, вопрос FAQ, полоса «Телефон не дал показать экран вызова»
  после неудачного входящего); канал входящих без звука (`call_incoming_silent`); автозапуск Honor,
  Tecno/Infinix, Samsung; «Приложения по умолчанию» без «Изменения системных настроек».
  **Журнал по дням и плавающая дата — как в Ogneliss Mail** (`JournalDays`, `FloatingDatePill`).
  В 1.8.1 всё из 1.8.0.
- **1.8.0** (versionCode 48, база 7 → 8) — к внутреннему тесту (`docs/RELEASE_NOTES_1.8.0.md`, макет
  `docs/ui_1.8.0.png`): **выбор SIM на всех кнопках звонка и SMS** долгим нажатием — карточками
  у места нажатия, по действию, с меткой «тот же оператор» (`SimChoiceCards.kt`, `chooseSim`,
  `OperatorMatch`); **окна напоминаний и заметок — карточками** (`CardSheetParts.kt`); «Позвонить»
  по центру карточки; настройки без «Дополнительно»; масштаб 90 % по умолчанию; **автодозвон**
  (`RedialPolicy`, `AutoRedial`, `RedialPanel`; «Предлагать» по умолчанию); **имя от оператора**
  (`CallDetailsCompat.networkName`, таблица `network_names`); **тихие часы для незнакомых**
  (`QuietHours`, `SpamPolicy` шаг 8, `QuietCallGate`); **памятка о мошенниках** (`ScamMemo.kt`).
  Исправлено: «Предлагать напоминание после сброса» не читалось; Android 8–9 — «Перезвонить?»
  после «Занято»; Android 8–10 — контакт на экране вызова номером. После построчной проверки:
  пропущенный после тихого звонка — без звука (`QuietCallGate.missedIsQuiet`), пометка «Без
  звука» — у строки тихого звонка, а не у номера (`BlockedCallLog.silencedRows`), второй
  входящий во время разговора не «тихий», причины блокировки и имена от оператора чистятся
  всегда (`NotesCleanupWorker`). В 1.8.0 всё из 1.7.0.
  **Готовые строки журнала снова берутся повторно** (не работало с 1.3.5: отпечатки для записи
  и сравнения считались по-разному): один отпечаток на всё видимое в строке, обстановка сборки
  (`CallLogRowMapper.Context`: подписи, формат даты, пояс, регион), границы дней раз на сборку,
  пересборка в полночь, новая пересборка отменяет прежнюю, карты из книги — только при её
  изменении (`DialerViewModel.bookMapsFor`); заметка с новым текстом и новое фото контакта
  теперь сразу в журнале. Разбор — `docs/PERFORMANCE.md`, тест — `CallLogRowMapperTest`.
- **1.7.0** (versionCode 47, база 7) — в Google Play (`docs/RELEASE_NOTES_1.7.0.md`, макет
  `docs/ui_1.7.0.png`): **свой редактор контактов** (`ui/contactedit/*`, запись —
  `data/ContactEditRepository.kt`, план — `ContactEditModel.kt`): имя по частям, номера и почта
  с типами, работа, день рождения («Без года»), примечание, фото с обрезкой; аккаунт нового
  контакта — выбор с запоминанием; записи мессенджеров и SIM не трогает; «Добавить номер
  к контакту»; системный редактор — запасной путь (на OPPO/OnePlus/realme — Google Контакты).
  Карточка: незнакомому номеру — «В контакты», оператор и регион; шапка без фото с аватаром;
  имя из книги; обложка ближе к верху снимка. Выбор SIM долгим нажатием на «Позвонить»
  и «Написать» (SMS — подсказкой). Журнал — имена из книги сразу. Портрет вызова ниже
  (`CALL_IDENTITY_BIAS`). **«Воздушный» вид** (вариант А): подписи разделов без полос, строки без
  линий (`RowDivider`), имена Medium, аватары светлее без кольца, карточки без рамки, плоские
  панели без тени (`panelTopLine`); прежние границы — только в высоком контрасте
  (`OgnelissSurfaces.outlined`). В 1.7.0 всё из 1.6.2 и 1.6.1.
- **1.6.2** (versionCode 46, база 6 → 7) — к внутреннему тесту (`docs/RELEASE_NOTES_1.6.2.md`), по отзыву
  в Google Play: экран вызова без панели под кнопками и на ровном фоне (живой фон выключен, AMOLED) —
  панель только под фото на весь экран и в высоком контрасте (`bareControls`, `PlainCallBackground`);
  **имена контактов** — «Как показывать имя» («Имя Фамилия» / «Фамилия Имя») и «Сортировка контактов»
  (по имени / по фамилии), Настройки → Оформление (`data/ContactNames.kt`, форма из книги —
  `DISPLAY_NAME_ALTERNATIVE`, в кэше — столбец `nameAlt`); вопрос в FAQ «Как изменить контакт…».
  Своей формы редактирования тогда не было (с 1.7.0 — есть). В 1.6.2 всё из 1.6.1.
- **1.6.1** (versionCode 45) — к внутреннему тесту (`docs/RELEASE_NOTES_1.6.1.md`, макет
  `docs/ui_1.6.1.png`), по снимкам 1.6.0 с телефона: силуэт незнакомого номера светлый
  (`surfaces.avatarGlyph`), кольцо аватара 1 dp и светлее, свайп — светлый тон цвета действия
  с градиентом (значок цветом действия), шторки действий («Ещё» и др.) — как настройки
  (`sheetContainerColor()`, `SheetGroup` = полоса и белая карточка), фильтры — как журнал
  (`listSheetContainerColor()`, `ListSheetGroup` = полоса раздела журнала, без карточки).
  Только вид; в 1.6.1 всё из 1.6.0.
- **1.6.0** (versionCode 44) — собрана у автора, к внутреннему тесту (`docs/RELEASE_NOTES_1.6.0.md`, макет
  `docs/ui_1.6.0.png`): журнал и контакты — соседи (П1, вариант «Б» с уточнением автора:
  переключатель — «таблетка» открытого списка и кружок соседнего, долгое нажатие — список
  разделов), поиск буквами в панели, полоса «Сегодня», экран вызова без подложки под кнопками,
  **«Вопросы и ответы» в приложении** (кнопки под ответами ведут к настройке, найденное
  подсвечивается; страница для сайта — из тех же строк, `scripts/faq_site.py`). Сайт поправлен
  по архиву от 20.10 — `ogneliss-site-2026-10-23.zip` (Apache 2.0, FAQ, возможности 1.6.0;
  `nginx-landing.conf` вставить в NPM заново). В 1.6.0 всё из 1.5.7–1.5.8.
- **1.5.8** (versionCode 43) — к внутреннему тесту (`docs/RELEASE_NOTES_1.5.8.md`): небольшие
  правки обзора интерфейса У1–У8 и П4 — номер в карточке звонит касанием, без звезды в контактах,
  фото под строкой состояния, «Наверх» с числом новых, «Отменить» с отсчётом, ответ сдвигом
  (настройка), «Дополнительно» и «Вернуть как было» в настройках, «Крупный» портрет по умолчанию.
  Дальше — макеты П1–П3 (`docs/UI_AUDIT_2026_10.md`), выбор автора, затем код (1.6).
- **1.5.7** (versionCode 42) — к внутреннему тесту (`docs/RELEASE_NOTES_1.5.7.md`): действия
  по долгому нажатию карточками, удаление с «Отменить», мягкие края портретов, размер фото
  на вызове, «Создать контакт» на Samsung; **код открыт — Apache 2.0 + NOTICE**
  (`docs/OPEN_SOURCE.md`); обзор интерфейса и план — `docs/UI_AUDIT_2026_10.md`.
- **1.5.6** (versionCode 41) — к внутреннему тесту (`docs/RELEASE_NOTES_1.5.6.md`): стиль Ogneliss Mail,
  масштаб интерфейса под экран, портрет вызова по размеру экрана.
- **1.5.5** (versionCode 40) — во внутреннем тесте (`docs/RELEASE_NOTES_1.5.5.md`): стиль мягче,
  новый значок (#3A4450 / #CCAA6D), волны с меняющейся толщиной, свечение, искры;
  фото звонящего — круг (по умолчанию), квадрат или на весь экран, волны от портрета.
- **1.5.4** (versionCode 39) — к внутреннему тесту (`docs/RELEASE_NOTES_1.5.4.md`): кольца на экране
  вызова — мягкие волны.
- **1.5.3** (versionCode 38) — во внутреннем тесте (`docs/RELEASE_NOTES_1.5.3.md`): сплошной список
  (макет B) во всём приложении, кнопки снова «пилюли».
- **1.5.2** (versionCode 37) — к внутреннему тесту (`docs/RELEASE_NOTES_1.5.2.md`): живой фон виден,
  без белой полосы под навигацией, псевдозвонок как вызов, строгий стиль.
- **1.5.1** (versionCode 36) — во внутреннем тесте (`docs/RELEASE_NOTES_1.5.1.md`): живой фон вызова, панель
  до края экрана, состояние вызова для TalkBack, targetSdk 37.
- **1.4.0** (versionCode 35) — внутренний тест → публикация, автор 11.10 (`docs/RELEASE_NOTES_1.4.0.md`):
  новый значок, клавиатура «цифра слева», спокойная палитра (§4), Baseline Profile 1.5.0; «Что нового» — `store/whats_new_1.4.0.txt`.
- **1.3.6** (versionCode 34) — собрана (`docs/RELEASE_NOTES_1.3.6.md`):
  1.3.5 + исправления 06.10.2026; «Что нового» — `store/whats_new_1.3.6.txt`.
- **1.3.5** (versionCode 33) — собиралась 06.10, не публиковалась; описание
  (`docs/RELEASE_NOTES_1.3.5.md`, «Что нового» — `store/whats_new_1.3.5.txt`).
- **1.3.4** (32) — у пользователей в Google Play.
- **1.3.4** (versionCode 32) — готова к внутреннему тесту (05.10): фаза 4
  «Архитектура и интерфейс» (`docs/RELEASE_NOTES_1.3.4.md`).
- **1.3.3** (versionCode 31) — готова к внутреннему тесту (архив
  `OgnelissDialer_1_3_3.zip`): фаза «Новые инструменты» закрыта
  (`docs/RELEASE_NOTES_1.3.3.md`). Каждый шаг — отдельная сборка
  и замер против `docs/BASELINE_1.3.2.md`.
- **1.3.2** (versionCode 30) — готова к внутреннему тесту (архив
  `OgnelissDialer_1_3_2.zip`):
  фаза «Стабилизация» (`docs/RELEASE_NOTES_1.3.2.md`). Сделано в коде всё,
  что не требует телефона; остались за автором — Gradle wrapper
  в архиве, базовые замеры, проверка на release-сборке.
- План — документ «Ogneliss Dialer 1.3.x — инженерный аудит и план»;
  ход работ — `docs/PROGRESS.md` (обновлять после каждой серии и
  присылать отдельным файлом вместе с архивом).
- 1.3.1 (29) в консоли собрана автором: код обоев в ней закомментирован.
  В архиве проекта код обоев удалён полностью.
- 1.3.0 (28) — занята в консоли сборкой с обоями, не выпущена.
- Дальше — инженерная переработка по плану аудита (01.10.2026): фазы
  «Стабилизация» → «Новые инструменты» → «Архитектура и интерфейс» →
  1.4.0. Версии 1.3.4–1.3.6 уже выходили к пользователям; 1.4.0 — следующая
  после 1.3.6 (1.3.7 не собиралась, номер стал 1.4.0).
- `docs/ROADMAP.md` — план, отложенное, решения «по отзывам».

## Сборка и окружение

- minSdk 26 · compileSdk 37 · targetSdk 37 (с 1.5.1) · Gradle 9.7.1 (wrapper в проекте)
- AGP 9.4.1 · Kotlin 2.4.20 · KSP 2.3.12 · Room 2.8.5 · Hilt 2.60.1
- Compose BOM 2026.09.00 (Compose 1.12.1, Material 3 1.4.0), одна активность + `InCallActivity`
- Замеры: `scripts\\phone_check.ps1` (резервная копия → тесты → замеры → установка → память); `DeviceSetup` сам выдаёт разрешения, роль и принимает согласие
- Baseline Profile / benchmark 1.5.0, новый DSL AGP 9: `android.newDsl=false`
  снят в 1.4.0 (откат — `RELEASE_NOTES_1.4.0.md`, §3)
- Профиль запуска (`generateBaselineProfile`) — **с отключённым
  от компьютера телефоном**, иначе ошибка подписи

## Как работаем (сложившиеся правила)

- Общение — по-русски. Комментарии в коде — по-русски, с причиной
  решения («было — стало — почему»), с версией и датой находки.
- Перед упаковкой каждый раз: `python3 scripts/prebuild_check.py`,
  `scripts/kotlin_syntax_check.sh` (kotlinc в окружении Claude),
  `python3 scripts/audit.py`, `python3 scripts/import_check.py` — все
  без замечаний. Синтаксис ≠ компиляция: импорты символов проекта
  проверяет только `import_check.py` (и `private` из чужого файла) (добавлен после сбоя сборки
  01.10.2026 — 17 файлов без импорта `suspendRunCatching`).
- Строки интерфейса — в 4 языках вручную (en, ru, de, fr); остальные
  44 — автоперевод Google Play (не добавлять туда наши 4!). Названия
  марок — `translatable="false"`.
- Строки для журнала разработчика — не в пакетах `ui/` и `call/`
  (аудит считает их строками интерфейса): общие — в `log/`.
- Номера в журнале приложения — только через `Logger.mask` / `maskKey`.
- Подписки на потоки в Compose — `collectAsStateWithLifecycle`, не `collectAsState`.
- Значок — из `store/source/icon_master_1024.png` скриптами `make_icons.py`,
  `make_monochrome.py`, `build_feature_graphic.py` (порядок — `scripts/README.md`);
  файлы значка руками не править.
- Сайт с 11.10.2026 собирается в репозитории Mail (`site/build_site.py`,
  языки по папкам `ru/`, `de/`, `fr/`); `docs/www` здесь — копия, из неё
  берётся `app-icon.png`. Исключение — 1.5.7: документы Dialer (`eula`,
  `terms`, `privacy`, `licenses`) обновлены здесь под лицензию Apache 2.0;
  их нужно перенести в многоязычные исходники сборщика Mail. До переноса
  на сервер выкладываются готовые страницы `ogneliss-site-dialer-1.5.7.zip`.
- Интерфейс — по общей дизайн-системе Dialer и Mail `docs/OGNELISS_DESIGN_SYSTEM.md`
  (одинаковый файл в обоих репозиториях, правка — в обоих; перед упаковкой
  `python3 scripts/design_tokens_check.py --other ../OgnelissMail`) и подробностям
  `docs/DESIGN_SYSTEM.md`; отступы — `Space.*`, не числами. Открытые решения Д1–Д12 —
  раздел 8 общего документа.
- Верх экрана (1.5.8): корень отступает только по бокам и снизу — каждый экран
  сам учитывает строку состояния (`ScreenScaffold` или `Scaffold` с
  `contentWindowInsets = WindowInsets.safeDrawing`). Новый экран без Scaffold
  окажется под часами.
- Большие функции экранов делим при правке блока — выносим его в `*Parts.kt`.
- Иконки — только `OgnelissIcons` (Material Symbols Rounded). Новая — строка
  в `scripts/icons_manifest.json` + `python scripts/build_icons.py`;
  `androidx.compose.material.icons` не подключать.
- Подписи, которые могут не поместиться, — `FitText` (уменьшение
  шрифта вместо переноса посреди слова).
- Сайт `docs/www` — для двух приложений: Dialer в корне каталога, Mail в `mail/`.
  Страницы Mail не править вручную — их собирает `build_mail_pages.py`
  в репозитории Mail.
- Экстренные номера — `util/EmergencyNumbers`; проверять кодом,
  не вызовом.
- В корутинах — `suspendRunCatching` вместо `runCatching` (отмена
  не глотается); в обычном коде — `runCatching`.
- Каждый выпуск: `docs/RELEASE_NOTES_x.y.z.md` (сводка, разделы
  с причинами, проверки) и `store/whats_new_x.y.z.txt` — «Что нового»
  для **27 языков** в формате меток `<ru-RU>…</ru-RU>`, до 500
  знаков на язык. Порядок — как в прошлом файле (ru-RU, ar, cs-CZ,
  da-DK, de-DE, en-US, es-ES, fi-FI, fr-FR, hi-IN, hu-HU, id,
  it-IT, iw-IL, ja-JP, ko-KR, nl-NL, no-NO, pl-PL, pt-BR, ro, sk, sv-SE,
  th, tr-TR, vi, zh-CN); es-419 в файлах не бывает с 1.3.5.
- Код открыт (1.5.7): в комментариях, тестах и макетах — только
  вымышленные номера, имена и фото; перед отправкой в GitHub —
  `python3 scripts/oss_audit.py`.
- Версию поднимаем, когда предыдущая ушла в консоль; правки после
  публикации — в файл изменений следующей версии.
- Архив в выдаче один, итоговый: `OgnelissDialer_x_y_z.zip`
  (`_wip` — пока выпуск собирается).

## Ключевые места в коде

| Что | Где |
|---|---|
| Журнал, нижняя панель, меню «Ещё» | `ui/screens/MainDialerScreen.kt` |
| Карточка абонента, «Написать» | `ui/screens/SubscriberScreen.kt` |
| Действия по долгому нажатию — карточки | `ui/components/ActionCards.kt` (оболочка), `ui/screens/RecordActionCards.kt` (что показать) |
| Мягкий край портрета вызова | `call/SoftPortrait.kt` |
| Движение: пружины, нажатие и удержание, скорость; экран вызова | `ui/components/Motion.kt`, `MotionModifiers.kt`, `MotionScale.kt`; `call/CallMotion.kt` |
| Ответ и отбой: кнопки, трубка из круга, «Показать кнопки» | `call/AnswerControls.kt`, `call/PullToAnswer.kt`, `call/PullToHangup.kt` (`HangupControl`); круг — `call/PullCircle.kt`; настройка `call_control` |
| Номер в карточке: строка и карточки действий | `SubscriberParts.kt` (`NumberRow`), `ui/screens/NumberActionCards.kt` |
| Сообщение с «Отменить» и кольцом-отсчётом | `ui/components/CountdownSnackbar.kt` |
| Отметки изменённых, «Вернуть как было», показ найденного поиском (группы «Дополнительно» с 1.8.0 нет) | `SettingsCategoryScreen.kt` (`SettingReveal`) |
| Лицензия и публикация кода | `LICENSE`, `NOTICE`, `TRADEMARKS.md`, `docs/OPEN_SOURCE.md`, `scripts/oss_audit.py` |
| Шторки: группы, строки | `ui/components/SheetParts.kt` |
| Свой редактор контактов | `ui/contactedit/*`, `data/ContactEditRepository.kt`, `data/ContactEditModel.kt`, `data/ContactPhotos.kt` |
| Подпись раздела, линия между строками, карточка группы | `ui/components/OgnelissPanel.kt` (`SectionBand`, `RowDivider`, `OgnelissCard`) |
| Свайпы: строка, панели, действия | `ui/components/swipe/*`, `DialerViewModel.handleSwipe / revealActionsFor` |
| Свайпы и закреплённые раздела SMS (свои) | `Prefs.smsSwipe*`, `Prefs.smsPinned`, `sms/SmsPins.kt`, `ui/conversation/MessagesScreen.kt` (2.1.0) |
| Роль SMS сама (не при RCS), «Написать» без роли — в приложение SMS | `SmsRole.autoOfferAllowed`, `composeTarget`, `handOff` (2.1.0) |
| Доходят ли SMS: уведомления, автозапуск MIUI — полоса | `sms/SmsHealth.kt` (`problem`, `fix`), `ui/conversation/MessagesParts.kt` (2.1.0) |
| MMS: не скачалось — повторы и «Загрузить» | `sms/MmsDownloads.kt`, `MmsRetryJob` (2.1.0) |
| Цвета SIM | `ui/theme/SimColors.kt`, `SimBadge` (`NumberPickerSheet.kt`) (2.1.0) |
| Значки SMS (счётчик) и «Контакты» на главном экране | `widget/SectionWidgets.kt`, `res/layout/widget_section.xml`, `res/xml/widget_*_info.xml` (2.1.0) |
| Можно ли звонить и писать (серые кнопки) | `util/CallAvailability.kt`, `LocalCallAvailability` в `RootScreen` (2.1.0) |
| Выбор действий свайпа (до 3) | `ui/screens/SwipeActionsDialog.kt` |
| Мессенджеры контакта (по книге) | `data/ContactMessengers.kt` |
| Экран вызова | `call/InCallActivity.kt`, `call/CallManager.kt` |
| Входящий: включить экран, уведомление с кнопками, «окно показалось?» | `call/IncomingScreen.kt` (1.8.1) |
| Правила экрана вызова: датчик у уха, высота клавиш | `call/CallScreenRules.kt` (1.8.1) |
| Разрешения прошивок для экрана входящего, полоса «не дал показать» | `util/IncomingCallAccess.kt` (1.8.1), разбор — `docs/OEM_COMPAT.md` |
| Журнал по дням, плавающая дата | `data/JournalDays.kt`, `ui/components/FloatingDatePill.kt` (1.8.1) |
| Цветовые темы (как в почте), плотность строк | `ui/theme/ThemePresetMath.kt`, `ThemePresets.kt`, `ui/components/OgnelissListRow.kt` (`OgnelissRowLayout`) (1.8.4) |
| Цвета снимка: тон под именем на обложке, тоны живого фона | `ui/theme/PhotoPalette.kt`, `ui/components/PhotoColors.kt` (1.8.4) |
| Фото на весь экран | `ui/components/PhotoViewer.kt` (1.8.4) |
| Оформление: акцент, шрифт, скругление, плотность | `settings/Prefs.kt` (`ThemeLook`, `CornerSize`, `ListDensity`, `UiFont`), `ui/screens/ColorThemeDialog.kt`, `ui/theme/Shape.kt` (`CornerScale`), `Type.kt` (`typographyFor`), `LocalAppearance.kt` (1.9.0) |
| Авто-громкая связь | `call/SmartSpeakerController.kt` |
| Пропущенные + счётчик на значке | `call/MissedCallsNotifier.kt` |
| Диагностика вызовов в журнал | `log/CallDiagnostics.kt` |
| Настройки (реестр, команды, состояние) | `ui/settings/SettingsRegistry.kt`, `settings/*` |
| Выбор языка | `ui/screens/LanguagePickerDialog.kt`, `res/xml/locales_config.xml` |
| Раскладки (телефон/лёжа/планшет) | `ui/adaptive/WindowLayout.kt`, `RootScreen.kt` |
| Сайт и nginx | `docs/www/` (выкладка — `build-pages.sh`) |
| Описание в магазине | `store/LISTING_*.md` |

## Принятые решения (не пересматривать без причины)

- Мелодию звонка играет система (мелодии контактов, «Не беспокоить»).
- Редактирование контактов — свой редактор (1.7.0): системные «Контакты» на OPPO/OnePlus/realme
  не дают править, когда диалер не системный. Меняем только записи аккаунтов, которые это
  разрешают (`supportsUploading` или без синхронизации); мессенджеры и SIM — только чтение.
- Вид — «воздушный» (1.7.0): границы — цвет и отступ, а не полосы, линии и тени; полосы,
  линии, рамки и кольца — только в высококонтрастной теме (`OgnelissSurfaces.outlined`).
- Выбор SIM — одно окно на всё приложение (`chooseSim` → `SimChoiceOverlay` в корне), карточками
  у места нажатия, а не шторкой снизу (1.8.0, автор: «как при долгом нажатии… Пользователям
  такое нравится»). Окна-выборы — тем же видом (`CardSheetParts`).
- Автодозвон по умолчанию — «Предлагать»: без согласия ничего не набирается; экстренные
  и короткие номера не повторяются никогда (1.8.0).
- Тихие часы — беззвучный пропуск, а не блокировка: звонок остаётся в журнале (1.8.0).
- Датчик приближения — только у уха: набор или разговор и звук в разговорном динамике
  или проводной гарнитуре; пока звонит, на громкой и Bluetooth экран не гасится (1.8.1).
- Входящий при выключенном или заблокированном экране — сразу уведомление
  с полноэкранным показом и кнопками, не полагаясь на запуск окна из фона (1.8.1).
- Режима «только набор номера, звонки — системным приложением» нет: экран вызова принадлежит
  роли «Телефон», а журнал без роли запрещён правилами Google Play (автор, 31.10: «Оставить как есть»).
- Журнал — по дням, с плавающей датой, как лента Ogneliss Mail (1.8.1, автор: «можно сделать UI
  одинаковыми»); общие приёмы интерфейса двух приложений держим одинаковыми.
- Цвета и плотность — как в Ogneliss Mail (1.8.4): те же цветовые темы и тот же расчёт цветов
  (`ThemePresetMath` ↔ `theme_palette.dart` почты), строки по тексту (`OgnelissRowLayout`). Меняя
  расчёт в одном приложении — менять и в другом.
- Видеозвонки — отложены до просьб в отзывах (`ROADMAP.md`).
- Флагов в выборе языка нет (язык ≠ страна).
- Зелёный цвет — только звонок; управление — основной (синий).
- Меню — шторками, не выпадающими меню; «Ещё» с 2.1.0 — плитками по 4 в ряд по категориям (`OverflowMenuBody`, `MenuGroup`,
  автор 08.11.2026: «не списком, а панелями»), остальные шторки — группами (`SheetGroup`);
  действия с записью по долгому нажатию — карточками (`ActionCards`, 1.5.7).
- Удаление из журнала — с «Отменить», без окна подтверждения для одной
  записи (`deleteGroupsWithUndo`, 1.5.7).
- Номер в карточке контакта — касание звонит, справа только SMS,
  остальное — долгим нажатием (1.5.8). Ответ на вызов по умолчанию —
  касанием; сдвиг — по выбору (1.5.8).

## Обои рабочего стола как фон — закрыто

Не прошли внутренний тест 1.3.0 (мигание, шлейфы, задержки). Разбор
и условия возможного возврата — `docs/WALLPAPER_ANALYSIS.md`.
