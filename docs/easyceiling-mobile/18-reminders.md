# 18. Напоминания, push и уведомления

**Файлы:** `core/reminders/*` — 25 файлов; `features/notifications/*` (3); манифест-компоненты FCM и локальных уведомлений.

## 1. Два канала доставки

| Канал | Когда | Файлы |
|---|---|---|
| **Локальные уведомления** | устройство само планирует по времени (офлайн) | `local_reminder_planner`, `local_notification_queue`, `local_reminder_hub`, `local_reminder_inbox` |
| **Push (FCM)** | сервер/другой участник инициирует; напоминания другим людям | `fcm_push_service`, `firestore_remote_reminder_scheduler`, `remote_reminder_scheduler`, `task_remote_reminder_sync` |

Плюс:
- `reminder_permission_service` — запрос разрешений (Android 13+ `POST_NOTIFICATIONS`, точные будильники);
- `notification_foreground_gate` — не показывать push, если приложение на переднем плане;
- `notification_deep_link`, `notification_open_resolver`, `notification_history_open` — переход по тапу;
- `reminder_notification_copy`, `reminder_schedule_summary`, `reminder_offset_preset` — тексты и пресеты («за 1 день», «за 2 часа»);
- `company_push_copy` — тексты для компании.

## 2. События и правила

| Файл | Роль |
|---|---|
| `reminder_event_kind.dart` | типы событий (замер, монтаж, задача…) |
| `order_reminder_config.dart` | настройка напоминаний заказа |
| `order_reminder_config_store.dart` | хранение |
| `order_reminder_coordinator.dart` | координатор по заказу |
| `task_reminder_coordinator.dart`, `task_reminder_slots.dart` | по задачам |
| `reminder_preferences.dart` + `_store` | общие правила пользователя |
| `reminder_offset_preset.dart` | пресеты смещений |
| `reminder_schedule_summary.dart` | сводка расписания |

Наблюдаемые строки:

- «Время уведомления», «Выберите хотя бы одно время напоминания»;
- «Используются ваши общие правила напоминаний. Ниже — как придёт уведомление и по какому шаблону»;
- «Дополнительно к шаблонам: можно добавить несколько разовых напоминаний»;
- «До трёх удалённых напоминаний со своим временем»;
- «Выбран режим "Своя", но не добавлены шаблоны и точное время. Уведомления по этому заказу приходить не будут»;
- «Дата уже прошла — общие напоминания не ставятся»;
- «`{name}` получит напоминание в ближайшее время».

**Вывод:** напоминание — это набор «событие + смещение + получатель + шаблон/своё время». Можно задавать общие правила и переопределять по заказу/задаче.

## 3. Планирование на устройстве

- `local_reminder_planner` строит расписание; `local_notification_queue` ставит в `flutter_local_notifications` с `zonedSchedule`.
- Точные будильники — `SCHEDULE_EXACT_ALARM`; после перезагрузки — `ScheduledNotificationBootReceiver` восстанавливает.
- `local_reminder_inbox` — «входящие» сработавших напоминаний; `features/notifications/notifications_history_screen.dart` — история.
- Строка: «Здесь появятся напоминания, сообщения чата и другие оповещения после срабатывания».

## 4. Удалённые напоминания

- `firestore_remote_reminder_scheduler` пишет расписание в Firestore; серверная функция/FCM рассылает другим участникам (в т.ч. когда приложение закрыто).
- `task_remote_reminder_sync` — синхронизация напоминаний задач.
- `company_push_copy` — уведомления компании (например, «новый заказ»).

## 5. Каналы и манифест

- Канал по умолчанию: **`order_reminders`** (`default_notification_channel_id`).
- Сервисы: `FlutterFirebaseMessagingService`, `...BackgroundService`.
- Ресиверы: `ScheduledNotificationReceiver`, `ScheduledNotificationBootReceiver`.
- Иконка уведомления — `@mipmap`/`drawable` из ресурсов.

## 6. Ограничения

- Точные шаблоны текстов и тайминги (какие пресеты) не извлечены.
- Неизвестно, какие именно Cloud Functions шлют push и как хранится расписание на сервере.
- Поведение при агрессивном battery-менеджменте (Huawei/Xiaomi) не проверялось.
- Часовые пояса: `timezone` + `flutter_timezone` используются, но логика не восстановлена.
