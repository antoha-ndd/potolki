# Приложение B. Эндпоинты, маршруты, коллекции и БД

Все значения — строковые литералы из `libapp.so` и `classes.dex`. Где путь не однозначен, это помечено.

## 1. Серверные API

| База | Пути | Модуль | Уверенность |
|---|---|---|---|
| `https://api.easyceiling-cloud.ru` | `/api/v1/mobile/auth/password-reset/request` | auth | высокая |
| | `/api/v1/mobile/auth/verify-email` | auth | высокая |
| | `/api/v1/mobile/send_order` | orders / производство | высокая |
| | `/auth/firebase`, `/auth/session` | обмен Firebase-токена на сессию | средняя (пути есть, привязка к хосту не доказана) |
| `https://api.deepceiling.ru` | `/detect/bboxes` | DeepCeiling (рамки) | высокая |
| | `/detect/polygon-ocr` | DeepCeiling (контур + OCR) | высокая |
| `https://imagine.deepceiling.ru` | базовый хост AI-визуализации; конкретные пути не извлечены | ai_imagine | средняя |
| `https://api.easyceiling.com` | базовый хост (в строке артефакт `...comB`) | неясно | низкая |
| `https://easyceiling.ru` | юридические PDF, лендинг | onboarding/legal | высокая |

Пути, похожие на API AI-биллинга (хост не определён): `/user/current_subscription`, `/user/limits`.

## 2. Firebase

| Параметр | Значение |
|---|---|
| Project ID | `easyceiling-2023` |
| Storage bucket | `easyceiling-2023.firebasestorage.app` |
| Storage-префиксы | `easyceiling/device_export`, `easyceiling_broadcasts` |
| Сервисы | Auth, Firestore, Storage, Functions, Messaging, Crashlytics, Performance (Remote Config — только нативные регистраторы, Dart-пакета нет) |
| FCM-канал | `order_reminders` |
| Вызовы | `httpsCallable` (Cloud Functions) |

## 3. Маршруты приложения (GoRouter)

```
/login  /register  /forgot-password  /complete-profile  /onboarding
/home  /home/orders  /home/ai
/orders  /orders/:id  /orders-archive
/chats  /tasks  /tasks/new
/companies  /companies/:id  /companies/create
/companies/:id/edit  /companies/:id/invite
/invitations  /products  /textures  /trash
/profile  /profile/edit  /settings  /settings/language
/support  /notifications  /reminders
```

## 4. Локальная БД (`easyceiling_sync_v1.sqlite`)

| Таблица | Назначение |
|---|---|
| `synced_documents` | зеркало документов Firestore (`user_id`, `collection`, `id`, `scope_key`, `created_at_ms`, `updated_at_ms`, payload) |
| `pending_firestore_writes` | очередь записи (`path` PK, `payload_json`, `mode`, `merge`, `edit_updated_at_ms`, `first_tracked_at_ms`, `last_tracked_at_ms`) |
| `snapshot_keep_ids` | защита документов от очистки при снапшоте |

Индексы: `idx_synced_document_path`, `idx_synced_scope_index`.

Настройки: WAL, `synchronous=NORMAL`, `busy_timeout=4000`, `foreign_keys=ON`, `user_version`, `quick_check`.

Полные SQL-фрагменты — в [15-sync-offline.md](../15-sync-offline.md).

## 5. Firestore-коллекции (вывод по моделям/репозиториям)

> **Это вывод, а не наблюдение.** Точные имена коллекций в строках не выделены; таблица построена по именам репозиториев и моделей.

| Коллекция (предположительно) | Модель/репозиторий |
|---|---|
| `users` | `UserModel`, `UserRepository` |
| `companies` | `CompanyModel`, `CompanyRepository` |
| `companies/{id}/members` | `CompanyMembershipModel` |
| `invitations` | `InvitationModel`, `InvitationRepository` |
| `orders` | `OrderModel`, `OrderRepository` |
| `orders/{id}/ceilings` | `CeilingModel`, `CeilingRepository` |
| `orders/{id}/payments` | `OrderPaymentItem` |
| `chats` | `ChatModel`, `ChatRepository` |
| `chats/{id}/messages` | `ChatMessageModel`, `ChatMessageRepository` |
| `chats/{id}/members` | `ChatMemberModel`, `ChatMemberRepository` |
| `tasks` | `TaskModel`, `TaskRepository` |
| `products` | `ProductModel`, `ProductRepository` |
| `textures` | `TextureModel`, `TextureRepository` |
| `manufacturers` | `ManufacturerModel`, `ManufacturerRepository` |
| `document_templates` | `DocumentTemplateModel`, `DocumentTemplateRepository` |
| `notifications` | `UserNotificationModel`, `UserNotificationRepository` |
| `production_manufacturers` | `ProductionManufacturerModel` |

Локальное зеркало использует колонку `collection` — значит, схема коллекций **динамическая**, а не жёстко зашитая в таблицы SQLite.

## 6. Внешние ссылки и контакты

- `https://easyceiling.ru/files/LS/*` — политика, соглашение, согласия, условия AI.
- `https://t.me/easyceiling_official`, `https://t.me/EasyCeiling_Official_Bot`
- `https://max.ru/id720504508532_biz`, `https://max.ru/id720504508532_bot`
- `https://vk.com/easyceiling`
- `https://rutube.ru/channel/42302528/`
- `https://play.google.com/store/apps/details?id=com.easyceiling.mobile.client`
- `https://huggingface.co/andraniksargsyan/migan/.../migan_pipeline_v2.onnx` (происхождение модели)
- `https://cloudflare.com/cdn-cgi/trace` (проверка сети/страны)
