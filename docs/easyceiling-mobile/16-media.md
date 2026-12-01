# 16. Медиа: фото, кэши, Storage, восстановление

**Файлы:** `core/services/photo/*` (11), `core/services/image_cache/*` (2), `core/services/storage_cache/*` (4), `core/models/ceiling_photo_model.dart`, `core/widgets/photo_viewer/*`, `core/widgets/photo_source_sheet.dart`, `core/widgets/photo_carousel_*`, `core/services/documents/document_storage_service.dart`.

## 1. Путь фото

```
Камера / галерея (image_picker, camera)
  → кроп (UCrop / image_cropper, photo_gesture_crop)
  → сжатие (flutter_image_compress, catalog_photo_compressor)
  → локальное сохранение (photo_storage_service, ceiling_photo_persistence_service)
  → привязка к потолку/заказу (CeilingPhotoModel)
  → фоновая загрузка в Firebase Storage (storage_outbox)
```

| Сервис | Роль |
|---|---|
| `photo/photo_picker_service.dart` | выбор источника (камера/галерея) |
| `photo/camera_capture_session.dart` | сессия съёмки |
| `photo/photo_gesture_crop.dart` | кроп жестами |
| `photo/catalog_photo_compressor.dart` | сжатие для каталогов |
| `photo/source_image_fit_processor.dart` | вписывание/поворот |
| `photo/ceiling_photo_persistence_service.dart` | сохранение фото потолка |
| `photo/photo_storage_service.dart` | локальное хранилище/пути |
| `photo/deferred_photo_upload_service.dart` | отложенная загрузка |
| `photo/lost_photo_recovery_service.dart` | восстановление «потерянных» фото |
| `photo/pending_ceiling_photo_pick.dart` | незавершённый выбор фото |
| `photo/catalog_photo_orphans.dart` | поиск осиротевших файлов |

## 2. Восстановление и очередь

- `deferred_photo_upload_service` — если сеть пропала, фото остаётся локально и уходит позже.
- `lost_photo_recovery_service` + `core/widgets/lost_photo_recovery_binder.dart` — при старте ищет файлы, которые не попали в модель, и предлагает восстановить.
- `pending_ceiling_photo_pick` — сценарий «вернулся из камеры, а экран пересоздался».
- `catalog_photo_orphans` — очистка файлов без ссылок.

**Вывод:** медиа — самый частый источник потери данных на замере; здесь три уровня защиты: локальное сохранение, отложенная загрузка и восстановление осиротевших файлов.

## 3. Кэши

| Файл | Роль |
|---|---|
| `image_cache/app_image_cache_manager.dart` | кэш сетевых изображений |
| `image_cache/cover_resize_image.dart` | ресайз обложек |
| `storage_cache/app_storage_file_cache.dart` | кэш файлов Storage |
| `storage_cache/bounded_storage_file_service.dart` | ограничение размера кэша |
| `storage_cache/storage_cache_gate.dart` | гейт доступа |
| `storage_cache/storage_cache_guard.dart` | защита от переполнения |
| `core/widgets/app_storage_network_image.dart` | изображение из Storage с кэшем |

Библиотеки: `cached_network_image`, `octo_image`, `flutter_cache_manager`.

## 4. Просмотр

- `core/widgets/photo_viewer/app_photo_viewer.dart`, `app_fullscreen_photo.dart`, `chrome.dart`.
- `photo_carousel_dots`, `photo_carousel_thumbnail`, `editable_photo_tile`, `editable_catalog_photo_carousel`.
- `photo_source_sheet.dart` — выбор «камера/галерея».
- `photo_notice.dart` — подсказки/предупреждения.
- `storage_upload_progress_overlay.dart` — прогресс загрузки.

## 5. Связь с другими модулями

- **Заказы:** фото потолков и клиента, галерея (`ceiling_photo_gallery_section.dart`).
- **Чаты:** вложения (`chat_image_send_compress`, `ChatMediaRepository`).
- **AI:** фото комнаты (`ai_imagine_source_image_processor`, `ai_imagine_room_photo_cache`), результат генерации.
- **Документы:** изображения для PDF (`pdf_safe_image_bytes`).
- **Каталоги:** фото товаров/фактур, обложки.

## 6. Ограничения

- Точные лимиты кэша и политики eviction не восстановлены.
- Неизвестно, используется ли шифрование файлов на диске.
- Пути Firebase Storage известны частично (`easyceiling/device_export`, `easyceiling_broadcasts`); полная схема — нет.
- Восстановление фото не проверялось в runtime.
