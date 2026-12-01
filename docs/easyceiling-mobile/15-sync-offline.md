# 15. Офлайн-синхронизация и локальная БД

**Файлы:** `core/local_db/*` (9), `core/services/delta_sync/*` (7), `catalog_sync/*` (7), `storage_outbox/*` (6), `core/services/{offline_write_flush_plan,offline_write_reconciler,server_commit,server_reachability,tracked_write_batch,network_retry}.dart`, `core/services/migration/*` (7), `core/local_store/*` (5), `core/clock/*`.

Это самая технически интересная часть приложения: судя по отдельным таблицам зеркала и очереди записи, поверх Firestore работает **собственный offline-first слой** (в дополнение к кэшу SDK или вместо него — по статике не доказать).

## 1. Локальная БД

| Параметр | Наблюдение |
|---|---|
| Файл | `easyceiling_sync_v1.sqlite` |
| Движок | SQLite через Drift (`app_database.dart`, `app_database.g.dart`) |
| Режим | `PRAGMA journal_mode = WAL`, `synchronous = NORMAL`, `busy_timeout = 4000` |
| Проверки | `PRAGMA quick_check`, `foreign_keys = ON`, `wal_checkpoint(PASSIVE/TRUNCATE)` |
| Версии | `PRAGMA user_version` |

### Таблицы (наблюдаемый SQL)

| Таблица | Колонки/смысл |
|---|---|
| `synced_documents` | `user_id`, `collection`, `id`, `scope_key`, `created_at_ms`, `updated_at_ms`, payload-колонка (точное имя не наблюдено) — **локальное зеркало документов Firestore** |
| `pending_firestore_writes` | `path` (PK), `payload_json`, `mode`, `merge`, `edit_updated_at_ms`, `first_tracked_at_ms`, `last_tracked_at_ms` — **очередь исходящих записей** |
| `snapshot_keep_ids` | `id` — защита свежих документов от очистки при снапшоте |

Индексы:

```sql
CREATE INDEX IF NOT EXISTS idx_synced_document_path
  ON synced_documents (user_id, collection, id);

CREATE INDEX IF NOT EXISTS idx_synced_scope_index
  ON synced_documents (user_id, collection, scope_key, created_at_ms DESC, id DESC, updated_at_ms);
```

### Ключевые запросы (наблюдаемые)

```sql
-- очередь на отправку, в порядке появления
SELECT path, payload_json, mode, merge, edit_updated_at_ms,
       first_tracked_at_ms, last_tracked_at_ms
FROM pending_firestore_writes
ORDER BY first_tracked_at_ms ASC, path ASC;

-- upsert записи в очередь
INSERT INTO pending_firestore_writes (path, payload_json, mode, merge,
       edit_updated_at_ms, first_tracked_at_ms, last_tracked_at_ms)
VALUES (?, ?, ?, ?, ?, ?, ?)
ON CONFLICT(path) DO UPDATE SET payload_json = excluded.payload_json, ...;

-- очистка зеркала, только если нет pending-записи по этому пути
DELETE FROM synced_documents
WHERE user_id = ? AND collection = ? AND scope_key = ? AND updated_at_ms < ?
  AND NOT EXISTS (SELECT 1 FROM snapshot_keep_ids keep WHERE keep.id = synced_documents.id)
  AND NOT EXISTS (SELECT 1 FROM pending_firestore_writes pending
                  WHERE pending.path = synced_documents.collection || '/' || synced_documents.id);
```

**Вывод:** каждая запись идёт в два места — зеркало и outbox; очистка зеркала никогда не удаляет документ с неотправленной записью. Это защита от потери данных при офлайне.

## 2. Поток записи

```
UI → Repository
   → LocalSyncMirror.put(collection, id, scope, payload)   (synced_documents)
   → PendingWritesOutbox.enqueue(path, payload, mode, merge) (pending_firestore_writes)
   → (online) OfflineWriteReconciler → Firestore set/update/delete
   → ack → удаление из очереди, обновление зеркала
```

- `mode` и `merge` в outbox соответствуют `set/update/delete` и `SetOptions(merge: true)`.
- `edit_updated_at_ms` фиксирует время правки, `first_tracked_at_ms` — когда запись попала в очередь.
- `tracked_write_batch.dart` — группировка записей в батч.
- `server_commit.dart` — подтверждение серверной записи.
- `server_reachability.dart` — проверка доступности сервера.
- `network_retry.dart` — политика ретраев.

## 3. Поток чтения и дельта-синк

| Сервис | Роль |
|---|---|
| `local_db/local_sync_mirror.dart` | чтение/запись зеркала |
| `local_db/synced_doc_index.dart` | индекс документов |
| `local_db/scope_materializer.dart` | материализация области (личная/компания/каталог) |
| `local_db/firestore_payload_codec.dart` + `..._decode_isolate.dart` | кодек payload в isolate |
| `delta_sync/delta_sync_handle.dart` | ручка дельты |
| `delta_sync/sync_lifecycle.dart` | жизненный цикл синка |
| `delta_sync/sync_trace.dart` | трассировка |
| `delta_sync/ceiling_drawing_preserve_plan.dart` | не затереть локальный чертёж |
| `delta_sync/directory_query_plan.dart` | запросы справочников |
| `delta_sync/directory_country_change_plan.dart` / `..._prune_plan.dart` | смена страны/чистка |

**Вывод:** синк не «перезаливает всё», а применяет дельту по `scope_key`; локальные правки чертежа имеют приоритет (`preserve_plan`).

## 4. Storage-outbox (файлы)

| Файл | Роль |
|---|---|
| `storage_outbox_service.dart` | общий outbox файлов |
| `storage_outbox_ceiling.dart` | фото/файлы потолка |
| `storage_outbox_chat.dart` | вложения чатов |
| `storage_outbox_chat_order.dart` | вложения чатов заказа |
| `storage_outbox_job.dart` | задания загрузки |
| `delete_retry_queue.dart` | повтор удалений |
| `storage_upload_waiter.dart` | ожидание загрузки |
| `storage_cache/*` | кэш файлов, лимиты, guard |

**Вывод:** загрузка файлов тоже офлайн-first: файл сначала локально, потом — в Storage; удаления ретраятся.

## 5. Часы и конфликты

- `core/clock/device_clock_offset.dart` + `write_clock.dart` + `DeviceClockCubit` — корректировка времени устройства.
- Строки: «Время ожидания соединения с сервером превышено. Ваши действия локально сохранены и будут синхронизированы автоматически при успешном подключении», «Все изменения будут синхронизированы автоматически при подключении к сети».
- «Запрос отменён из-за конфликта. Попробуйте снова» — конфликт обрабатывается отменой и повтором.

## 6. Миграции

| Файл | Роль |
|---|---|
| `migration/migration_service.dart` | общий запуск |
| `profile_migration_decision/resolver.dart` | решение о миграции профиля |
| `remaining_orders_migration_service.dart` | перенос оставшихся заказов |
| `transformers/{ceiling,order,user}_transformer.dart` | преобразование старых моделей |
| `local_store/local_store_migrator.dart` | миграция prefs/локальных ключей |
| `local_cache_recovery.dart` | восстановление кэша |

**Вывод:** приложение пережило не одну смену схемы данных; миграции выделены в отдельный слой с трансформерами.

## 7. Ограничения

- Полная схема `synced_documents` (payload-колонки) не извлечена: в строках видны только запросы.
- Неизвестны правила разрешения конфликтов (last-write-wins? merge по полям?).
- Firestore security rules недоступны.
- Реальная устойчивость к обрывам не проверялась.
