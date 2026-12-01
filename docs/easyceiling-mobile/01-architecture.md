# 01. Архитектура приложения

## 1. Слои и каталоги

```
lib/
├── main.dart                  запуск, Firebase.initializeApp, DI, runApp
├── service_locator.dart       get_it: регистрация сервисов/репозиториев/блоков
├── core/
│   ├── router/                GoRouter: маршруты + auth-редирект
│   ├── blocs/                 auth, data_preloader, device_clock, trial_access, app_version
│   ├── models/                50 моделей предметной области (заказ, потолок, чат, документ…)
│   ├── repositories/          25 репозиториев поверх Firestore
│   ├── services/              159 сервисов: синк, медиа, PDF, документы, лазер, AI-мосты…
│   ├── local_db/              Drift/SQLite: зеркало Firestore + очередь записи
│   ├── local_store/           prefs/secure storage, миграции, восстановление кэша
│   ├── documents/             DOCX/XLSX: AST, стили, OOXML-патчи
│   ├── pricing/               наценки, скидки, батч-применение цен
│   ├── reminders/             FCM, локальные уведомления, расписания
│   ├── directory/             справочники: области видимости, поиск, настройки
│   ├── layout/ theme/ widgets/ адаптивность, дизайн-система
│   └── telemetry/             Crashlytics, Performance, политика отчётов
├── features/
│   ├── new_drawing/           180 файлов — редактор чертежа
│   ├── ai_imagine/            118 — AI-визуализация
│   ├── deepceiling/            49 — распознавание эскиза
│   ├── orders/                 41 — заказы (с core/orders)
│   ├── chats/ tasks/           70+ — чаты и задачи
│   ├── document_templates/     25 — шаблоны документов
│   ├── document_hub/           12 — хаб документов
│   ├── production/             13 — отправка в производство
│   ├── texture_directory/      14 — каталог фактур
│   ├── product_directory/      10 — каталог товаров
│   ├── magic_eraser/           11 — MIGAN inpainting
│   ├── companies/ invitations/ 10 — компании и приглашения
│   └── auth/ home/ settings/ … экраны
└── utils/                     локализация, форматы, логирование
```

**Правило слоёв (по именам и структуре):**

```
UI (widget/screen) → Bloc/Cubit → Repository | Service → Firestore / SQLite / HTTP / Storage
```

- Экраны не ходят в Firestore напрямую — только через `core/repositories` или сервисы.
- `core/services` — «толстый» слой: оркестрация, правила, миграции, очереди, планирование.
- `core/blocs` — глобальные состояния (auth, preloader, часы, trial, версия), фичевые блоки — внутри фич.

## 2. Запуск и навигация

1. `main.dart` инициализирует Firebase (`easyceiling-2023`), Crashlytics/Performance, локализацию, `service_locator`.
2. `AuthBloc` восстанавливает сессию Firebase Auth; параллельно `DataPreloaderBloc` тянет справочники/компанию/заказы.
3. `GoRouter` (`core/router/app_router.dart`) применяет `auth_startup_redirect`: неавторизованный → `/login`/`/onboarding`, не заполнивший профиль → `/complete-profile`.
4. `HomeShell` — адаптивный каркас (нижняя навигация на телефоне, rail/меню на планшете): `/home`, `/home/orders`, `/home/ai`, `/chats`, `/tasks`, профиль.
5. Ошибки инициализации → `features/error/initialization_error_screen.dart`; устаревшая версия → `features/update/update_required_screen.dart`.

**Наблюдаемые маршруты** (из пула строк): `/login`, `/register`, `/forgot-password`, `/complete-profile`, `/onboarding`, `/home`, `/home/orders`, `/home/ai`, `/orders`, `/orders/:id`, `/orders-archive`, `/chats`, `/tasks`, `/tasks/new`, `/companies`, `/companies/:id`, `/companies/create`, `/companies/:id/edit`, `/companies/:id/invite`, `/invitations`, `/products`, `/textures`, `/trash`, `/profile`, `/profile/edit`, `/settings`, `/settings/language`, `/support`, `/notifications`, `/reminders`.

## 3. Поток данных: запись заказа (типовой)

```
Экран заказа
  → OrderBloc/Cubit (событие)
    → OrderRepository / ceiling_*_service
      → Firestore SDK (online)  ──┐
      → LocalSyncMirror (SQLite) ─┤→ synced_documents
      → PendingWritesOutbox      ─┘→ pending_firestore_writes
                                   ↓
                    OfflineWriteReconciler / DeltaSync
                                   ↓
                         server commit + повтор при сети
```

- Каждая запись зеркалируется в `synced_documents` (колонки `user_id, collection, id, scope_key, payload_json, updated_at_ms…`).
- Исходящие изменения складываются в `pending_firestore_writes` (`path, payload_json, mode, merge, edit_updated_at_ms, …`).
- При появлении сети `offline_write_reconciler` / `offline_write_flush_plan` проигрывают очередь; `server_commit` и `server_reachability` определяют доступность.
- `device_clock` корректирует время (смещение часов устройства), чтобы `updated_at_ms` не «прыгал».
- Для каталогов — отдельный `catalog_sync` (план, снапшоты, owner-scope); для удалений — `snapshot_keep_ids`, чтобы не затирать свежие данные.

## 4. Поток данных: чтение и офлайн

1. UI подписывается на репозиторий.
2. Репозиторий сначала отдаёт локальное зеркало (мгновенный рендер), затем — снапшот Firestore.
3. Дельта-синк (`core/services/delta_sync`) обновляет только изменённые документы; `scope_key` отделяет личные/компанийные/каталожные области.
4. `DataPreloaderBloc` прогревает справочники и первые страницы, чтобы приложение открывалось на холсте/списке без «крутилки».

## 5. Внешние системы

| Система | Адрес/имя | Назначение |
|---|---|---|
| Firebase Auth | проект `easyceiling-2023` | вход email/пароль, Google, Apple; аноним → привязка |
| Cloud Firestore | — | заказы, потолки, компании, чаты, задачи, шаблоны, справочники |
| Firebase Storage | bucket `easyceiling-2023.firebasestorage.app` | фото, вложения чатов, документы, экспорт |
| Cloud Functions | `httpsCallable` | серверные операции (push, напоминания, удаление аккаунта) |
| FCM | канал `order_reminders` | push о замерах/монтаже/задачах |
| Core API | `https://api.easyceiling-cloud.ru` | `/api/v1/mobile/*`: сброс пароля, подтверждение почты, отправка заказа |
| AI Imagine API | `https://imagine.deepceiling.ru` | генерации, баланс, рефералы, команда, каталог стилей |
| DeepCeiling API | `https://api.deepceiling.ru` | `/detect/bboxes`, `/detect/polygon-ocr`: распознавание чертежа |
| Публичный сайт | `https://easyceiling.ru` | политика, соглашения, условия AI |
| ML Kit / ONNX | локально | QR-коды (barhopper), MIGAN inpainting |

## 6. Кросс-срезовые подсистемы

- **Локализация.** UI-строки в Dart (не ARB): в пуле найдено 16 689 кириллических строк (ru, uk, kk, ky, sr, bg и др.), плюс латиница (es, pt, fr, de, it, tr…). Переключение — `features/settings/language_selection_screen.dart`, каталог языков — `utils/localization/app_language_catalog.dart`.
- **Адаптивность.** `core/layout` (breakpoints, scale, spacing, visual variant) — планшет/телефон, крупные элементы для «в перчатках».
- **Ошибки/диагностика.** `firebase_error_translator`, `utils/logging/app_boot_trace`, `boot_diagnostics_uploader`, debug-сервисы (wipe, stats, integrity).
- **Безопасность.** `flutter_secure_storage` для токенов; PairIP-лицензия на уровне Application; R8 для Java.

## 7. Что важно для повторного использования

1. **Разделение «репозиторий = Firestore» и «сервис = правила»** позволяет тестировать правила без UI.
2. **Собственный sync-слой поверх Firestore** (зеркало + outbox) даёт контроль над merge-конфликтами и офлайн-очередью, но требует дисциплины: каждая запись должна пройти через outbox.
3. **Фичевые bloc-и изолированы**, глобальные — только auth/preloader/clock/trial/version.
4. **Дорогие подсистемы (AI, документы, 3D, BLE) вынесены в отдельные фичи** и не тянут ядро черчения.

## 8. Ограничения

- Схема связей восстановлена по именам файлов/классов и строкам, а не по графу вызовов.
- Направления зависимостей местами предполагаются (например, `core/services` → `core/repositories`); фактический граф может содержать обратные связи.
- Firestore-коллекции перечислены по именам моделей/репозиториев; точные пути и правила безопасности неизвестны.
