# EasyCeiling Mobile 3.4.0 — разбор приложения и документация модулей

**Что это.** Разбор Android-приложения EasyCeiling (замер/чертёж/смета/производство натяжных потолков), снятого с подключённого планшета. Сделан обратной инженерией артефактов: APK → Flutter AOT → имена, пути, строки, ресурсы; Java-оболочка — декомпиляцией JADX через REA.

**Зачем.** Это конкурентный и технический референс для проекта «потолки»: какие модули есть у лидера рынка, как устроены офлайн-синхронизация, лазерные рулетки, AI-визуализация и печатные формы.

---

## 1. Паспорт артефакта

| Параметр | Значение |
|---|---|
| Устройство | Huawei BAH2-W19 (Android-планшет, USB) |
| Пакет | `com.easyceiling.mobile.client` |
| Версия | 3.4.0 (versionCode 44) |
| minSdk / targetSdk | 26 / 37 |
| ABI | `arm64-v8a` (split) |
| Формат | Flutter 3.13.5 (stable), release AOT |
| base.apk | 45 848 021 B, SHA-256 `e7116c622a409d7f84008ed970cf020b0684c909162324eff88b4c5891ea4878` |
| split arm64 | 85 923 065 B, SHA-256 `40691b9e18f075879d2c4fd75f04c17e7496e51696d642a48d900e0068791b30` |
| `libapp.so` | 32 768 904 B, SHA-256 `7e7590d5144fabce67c1033a29df53fe271ad8fdb90617d580fb2b91cc58bcc5` |
| Snapshot hash | `0451907c2eaa8467e848c0067bfe8ed4` |
| Firebase-проект | `easyceiling-2023`, bucket `easyceiling-2023.firebasestorage.app` |

APK вытянут как комплект split-ов (`base`, `arm64_v8a`, `ru`, `xhdpi`); анализ — по base + arm64. Подпись APK не проверялась (в отчёте REA `signature_verification: not_performed`).

## 2. Что реально удалось извлечь

| Слой | Результат | Где лежит |
|---|---|---|
| Java/Kotlin-оболочка | Декомпилированы `MainActivity` и PairIP `Application`; манифест раскодирован | [`re/easyceiling/src/android/`](../../re/easyceiling/src/android/) |
| Dart-структура | **1001** путь исходников `package:easyceiling_draw_client/...` | [`src/dart/file-tree.txt`](../../re/easyceiling/src/dart/file-tree.txt) |
| Dart-символы | **15 402** уникальных mangled-имени классов/методов (без обфускации) | [`src/dart/symbols-mangled.txt`](../../re/easyceiling/src/dart/symbols-mangled.txt) |
| Dart-классы | **918** публичных имён классов/виджетов/сервисов | [`src/dart/class-tokens.txt`](../../re/easyceiling/src/dart/class-tokens.txt) |
| Строки | **166 491** ASCII-строка; **16 689** UI-строк на кириллице (ru/uk/kk/ky/sr/bg…) | [`src/dart/ui-strings-ru.txt`](../../re/easyceiling/src/dart/ui-strings-ru.txt) |
| Ресурсы | 36 иконок инструментов черчения, 64 изображения, ONNX-модель MIGAN (28 МБ), 2 HDR-неба, DOCX-шаблон | [`appendix/assets.md`](appendix/assets.md) |
| Платформа | 8 970 DEX-классов (R8), 6 390 ресурсов, 164 pub-пакета, Firebase, ONNX, BLE | [`02-platform.md`](02-platform.md) |

> **Ключевое ограничение.** В release-AOT нет текста Dart-исходников: Flutter компилирует Dart в машинный код. Поэтому «исходники» здесь — это восстановленная **структура проекта, имена, строки, ресурсы и декомпилированная Java-оболочка**, а не дословные `.dart`-файлы. Подробно — в [`00-method.md`](00-method.md).

## 3. Карта модулей

| # | Модуль | Файлов | Документ |
|---|---|---|---|
| 1 | Платформа Android, сборка, защита, экспорт файлов | — | [02-platform.md](02-platform.md) |
| 2 | Каркас приложения: main, DI, роутер, тема, локализация | 40+ | [03-shell.md](03-shell.md) |
| 3 | Аутентификация, аккаунт, trial | 30+ | [04-auth.md](04-auth.md) |
| 4 | Компании, приглашения, профиль, реквизиты | 25+ | [05-companies-profile.md](05-companies-profile.md) |
| 5 | Заказы, статусы, календарь, платежи | 41 | [06-orders.md](06-orders.md) |
| 6 | Редактор чертежа: геометрия, инструменты, слои, 3D | 180 | [07-drawing.md](07-drawing.md) |
| 7 | Смета, печатные формы, PDF для цеха | 40+ | [08-estimates-print.md](08-estimates-print.md) |
| 8 | Каталоги (фактуры, товары, производители) и цены | 50+ | [09-catalogs-pricing.md](09-catalogs-pricing.md) |
| 9 | AI-визуализация (Imagine): баланс, рефералы, команда | 118 | [10-ai-imagine.md](10-ai-imagine.md) |
| 10 | DeepCeiling: распознавание эскиза по фото | 49 | [11-deepceiling.md](11-deepceiling.md) |
| 11 | Magic Eraser: удаление объектов на фото (MIGAN) | 11 | [12-magic-eraser.md](12-magic-eraser.md) |
| 12 | Документы: DOCX/XLSX/PDF, шаблоны, хаб | 80+ | [13-documents.md](13-documents.md) |
| 13 | Чаты и задачи | 70+ | [14-chats-tasks.md](14-chats-tasks.md) |
| 14 | Офлайн-синхронизация и локальная БД | 30+ | [15-sync-offline.md](15-sync-offline.md) |
| 15 | Медиа: фото, кэши, Storage, восстановление | 30+ | [16-media.md](16-media.md) |
| 16 | Лазерные рулетки по BLE (Bosch/Leica/Condtrol) | 13 | [17-laser.md](17-laser.md) |
| 17 | Напоминания, push, уведомления | 25 | [18-reminders.md](18-reminders.md) |
| 18 | Телеметрия, диагностика, поддержка, версии | 15+ | [19-telemetry.md](19-telemetry.md) |
| 19 | Производство: связка с цехом, QR, статусы | 13 | [20-production.md](20-production.md) |

Общая архитектура — [01-architecture.md](01-architecture.md), методика и ограничения — [00-method.md](00-method.md).

Приложения: [дерево исходников](appendix/source-tree.md) · [эндпоинты, маршруты, БД](appendix/endpoints-db.md) · [ресурсы](appendix/assets.md) · [покрытие каталогов](appendix/coverage.md).

## 4. Технологический стек (наблюдаемый)

- **UI:** Flutter 3.13.5, Material, `flutter_bloc`, `go_router`, `smooth_sheets`, `flutter_quill`, `flutter_scene` (3D), `flutter_gpu` включён.
- **Данные:** Firebase (Auth, Firestore, Storage, Functions, Messaging, Crashlytics, Performance), собственная офлайн-БД на **Drift + SQLite** (`easyceiling_sync_v1.sqlite`), `flutter_secure_storage`, `shared_preferences`.
- **Сеть:** `dio`, `http`, интерсепторы Firebase Performance, JWT для AI/DeepCeiling.
- **AI:** собственный ONNX Runtime (`libonnxruntime.so`) + модель **MIGAN** для inpainting; серверные API `imagine.deepceiling.ru` и `api.deepceiling.ru`.
- **Оборудование:** BLE (`flutter_blue_plus`) для лазерных рулеток Bosch/Leica/Condtrol/Generic UART; камера, ML Kit barcode, геолокация, микрофон.
- **Документы:** `docx_creator`, `excel_plus`, `pdf` + `printing`, собственные OOXML-патчеры для сохранения стилей.
- **Защита:** Google Play PairIP (`com.pairip.application.Application`, `LicenseActivity`), R8-обфускация Java-слоя.
- **Аналитика:** Firebase Crashlytics/Performance, собственные boot-диагностики; отдельный SDK Amplitude **не подтверждён** (строки `Amplitude` относятся к аудиозаписи `record`).

## 5. Архитектура в одном абзаце

Feature-first Flutter-приложение: `main.dart` + `service_locator.dart` (get_it) собирают зависимости, `core/router` ведёт GoRouter с редиректом по auth-состоянию. Каждая фича — `presentation/ui` + `bloc/cubit` + `data`; общие сущности — в `core/models`, доступ к Firestore — в `core/repositories`, бизнес-операции — в `core/services` (159 файлов). Поверх Firestore работает собственный offline-first слой: локальное зеркало документов `synced_documents`, очередь исходящих записей `pending_firestore_writes`, delta/catalog-sync и storage-outbox. Отдельные подсистемы — AI-визуализация (свой JWT-аккаунт и биллинг), DeepCeiling (распознавание эскизов), документооборот (DOCX/XLSX/PDF), чаты/задачи и BLE-рулетки.

## 6. Что из этого полезно проекту «потолки»

1. **Офлайн-first — не «кэш», а зеркало + очередь записи.** У конкурента каждая запись проходит через локальный outbox с `merge`-режимами и последующей сверкой; это готовый паттерн для замера без сети.
2. **Ввод геометрии разложен на 5 режимов** (стороны; углы; диагонали; стороны+углы; стороны+диагонали) — подтверждает боль «замерщик вводит то, что успел снять».
3. **Печатные формы и PDF — отдельный продуктовый слой**: «PDF для производства: чертёж, швы, формы и визуализация», смета заказа, бланк потолка, координаты.
4. **Лазерные рулетки** поддерживаются через BLE-адаптеры трёх брендов + generic UART — это реальная интеграция, а не «в следующих версиях».
5. **AI-распознавание эскиза** вынесено в отдельный сервис DeepCeiling с лимитами/подпиской; на устройстве — только MIGAN для «волшебного ластика».
6. **Документы (DOCX/XLSX)** редактируются внутри приложения с сохранением стилей — сильный, но дорогой в разработке блок.

---

*Документация построена на статических артефактах. Ни один сценарий не наблюдался в runtime; выводы о поведении помечены как «вывод» и опираются на имена, строки и структуру.*
