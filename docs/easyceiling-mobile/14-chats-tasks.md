# 14. Чаты и задачи

**Файлы:** `features/chats/*` (27), `core/services/chat/*` (22), `core/models/chat/*` (10), `features/tasks/*` (6), `core/repositories/{chat,chat_member,chat_message,chat_media,task}_repository.dart`, `core/services/chat/task_service.dart`.

## 1. Назначение

Встроенный мессенджер для обсуждения **заказов** и **задач** внутри компании: вложения, голосовые, упоминания, пересылка, поиск. Плюс лёгкий таск-трекер с напоминаниями.

Наблюдаемая строка: «Обсуждение заказа и связанные задачи в одном месте».

## 2. Чаты: экраны

| Файл | Роль |
|---|---|
| `chats_inbox_screen.dart` | входящие (все чаты) |
| `chats_inbox_filter.dart` | фильтры (заказы/задачи/непрочитанные) |
| `chat_session_view.dart` | лента сообщений |
| `chat_session_controller.dart` | контроллер сессии |
| `chat_session_pool.dart` | пул открытых сессий |
| `chat_info_screen.dart` | информация о чате, участники, медиа |
| `chat_forward_picker_screen.dart` | пересылка |
| `chats_tasks_hub_screen.dart` | общий хаб «чаты + задачи» |
| `widgets/chat_inbox_card.dart`, `task_inbox_card.dart` | карточки |
| `widgets/chat_photo_album.dart` | альбомы фото |
| `widgets/chat_voice_note.dart`, `chat_voice_now_playing_bar.dart` | голосовые |
| `widgets/chat_swipe_to_reply.dart` | свайп-ответ |
| `widgets/chat_mention_picker.dart` | @упоминания |

## 3. Сервисы чата

| Файл | Правило |
|---|---|
| `chat_bootstrap_service.dart` | создание/инициализация чата |
| `chat_message_service.dart` | отправка/редактирование |
| `chat_membership_service.dart` | участники, добавление/исключение |
| `chat_lifecycle_service.dart` | архивирование/удаление |
| `chat_session_pool` | несколько открытых чатов |
| `chat_timeline_sync.dart` | синхронизация ленты |
| `chat_edit_rules.dart` | что можно редактировать |
| `chat_finalize_rules.dart` | финализация сообщений |
| `chat_forward_rules.dart` | пересылка |
| `chat_mention_rules.dart` | упоминания |
| `chat_media_rules.dart` | типы вложений |
| `chat_attachment_storage_rules.dart` | пути Storage |
| `chat_attachment_classify.dart` | классификация вложений |
| `chat_image_send_compress.dart` | сжатие фото |
| `chat_file_display.dart` | отображение файлов |
| `chat_preview_label.dart` | превью в списке |
| `chat_system_notices.dart` | системные сообщения |
| `chat_push_pending_store.dart` | отложенные push |
| `chat_order_chat_search.dart` | поиск по чатам заказа |
| `chat_messages_stats_debug_service.dart` | debug-статистика |

Строки: «`{name}` был добавлен в чат», «`{name}` был исключён из чата», «`{name}` был добавлен в чат по заказу/задаче», «Пользователь больше не сможет писать в этот чат».

## 4. Вложения

- Типы: фото, документы (DOCX/XLSX/PDF), голосовые, файлы.
- `ChatAttachment`, `ChatMediaItem`, `ChatMediaRepository`, `chat_attachment_*`.
- Просмотр документов: `chat_document_preview_screen.dart`, `chat_office_preview_screen.dart`.
- Голосовые: `record` + `audioplayers`, waveform/now-playing.
- Фото: сжатие, альбомы, кэш.
- Storage-пути и правила — `chat_attachment_storage_rules`; удаление — через storage-outbox ([15-sync-offline.md](15-sync-offline.md)).

## 5. Задачи

| Файл | Роль |
|---|---|
| `features/tasks/tasks_screens.dart` | список/хаб |
| `task_editor_screen.dart` | создание/редактирование |
| `task_order_picker_screen.dart` | привязка к заказу |
| `task_notifications_screen.dart` | уведомления по задачам |
| `widgets/task_assignee_sheets.dart` | исполнители |
| `widgets/task_reminder_settings.dart` | напоминания |
| `core/models/chat/task_model.dart` | модель |
| `task_priority.dart`, `task_color.dart`, `task_assignee_reminder.dart` | приоритет/цвет/напоминание |
| `task_service.dart`, `task_repository.dart` | сервис/репозиторий |

- Задача может быть привязана к заказу; имеет исполнителей, приоритет, цвет, дедлайн и напоминания.
- Для каждой задачи создаётся чат (`task` chat) — обсуждение рядом.
- Напоминания — через `task_reminder_coordinator`, `task_remote_reminder_sync` ([18-reminders.md](18-reminders.md)).

## 6. Модели

`ChatModel`, `ChatMessageModel`, `ChatMemberModel`, `ChatAttachment`, `ChatMediaItem`, `TaskModel`, `TaskPriority`, `TaskColor`, `TaskAssigneeReminder`, `ChatIds`.

## 7. Ограничения

- Схема Firestore-коллекций чатов и правила доступа не восстановлены.
- Неизвестны лимиты вложений, политика хранения и шифрование.
- Read receipts/онлайн-статусы не подтверждены.
- Голосовые/видеозвонки не обнаружены (только голосовые сообщения).
