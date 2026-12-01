# 11. DeepCeiling: распознавание эскиза по фото

**Файлы:** `features/deepceiling/*` — **49** файлов: `bloc` (11), `data` (17), `domain` (7), `presentation` (11), `mapping` (2), `config`. Плюс `core/models/ceiling_measurement_type.dart`.

Модуль превращает **фотографию листа с рукописным чертежом** в контур потолка: находит линии/прямоугольники, распознаёт подписи размеров, классифицирует углы и импортирует результат в редактор или заказ.

## 1. Внешний сервис

| Параметр | Наблюдение |
|---|---|
| API | `https://api.deepceiling.ru` |
| Эндпоинты | `/detect/bboxes`, `/detect/polygon-ocr` |
| Клиент | `DeepCeilingApiClient`, `deepceiling_api_contract.dart` |
| Ошибки/логи | `deepceiling_errors.dart`, `deepceiling_http_log.dart` |
| Сессия | `deepceiling_session_rules.dart`, `deepceiling_session_storage.dart`, `deepceiling_session_cleaner.dart` |
| Идентичность | `deepceiling_firebase_identity.dart` (связка с Firebase), `deepceiling_account_email.dart` |
| Аккаунт | `DeepCeilingAuthRepository`, экран `sheet_scan_account_card.dart`, `sheet_scan_auth_sheet.dart` |

Наблюдаемые строки: «Кабинет распознавания», «AI-распознавание», «Распознавание недоступно для этого аккаунта. Нужна подписка», «Для распознавания не хватает генераций», «На сегодня распознавания закончились», «Новые аккаунты распознавания сейчас не создаются».

**Вывод:** DeepCeiling — отдельный платный/лимитированный сервис с собственным «кабинетом», а не локальная нейросеть.

## 2. Поток сканирования

```
1. Камера: фото листа сверху (sheet_scan_camera.dart)
2. Загрузка/сжатие (deepceiling_compress_plan.dart, deepceiling_image_codec.dart)
3. POST /detect/bboxes        → рамки/линии
4. POST /detect/polygon-ocr   → контуры + OCR размеров
5. domain: bbox_padding → bbox_reading_order → ocr_contour
        → angle_classifier → fast_path_merge → sheet_ceiling
6. UI: подтверждение сторон и длин (sheet_scan_length_panel.dart)
7. mapping: deepceiling_drawing_importer / sheet_scan_order_importer
8. Импорт в чертёж или новый заказ
```

| Шаг | Файл |
|---|---|
| Камера | `presentation/sheet_scan_camera.dart` |
| Экран/шаги | `sheet_scan_screen.dart`, `sheet_scan_steps.dart`, `sheet_scan_intro.dart` |
| Ввод длин | `sheet_scan_length_panel.dart` |
| Вьюпорт/отрисовка | `sheet_scan_viewport.dart`, `sheet_scan_painters.dart`, `sheet_scan_chrome.dart` |
| Навигация | `sheet_scan_navigation.dart` |
| Отмена/назад | `bloc/sheet_scan_cancel_plan.dart`, `sheet_scan_back_plan.dart` |
| Undo | `bloc/sheet_scan_undo_stack.dart` |
| Импорт | `bloc/sheet_scan_import_plan.dart`, `mapping/*` |

## 3. Домен распознавания

| Файл | Роль |
|---|---|
| `domain/bbox_padding.dart` | расширение/нормализация рамок |
| `domain/bbox_reading_order.dart` | порядок обхода рамок (чтение слева-направо/сверху-вниз) |
| `domain/ocr_contour.dart` | контур из OCR-точек |
| `domain/angle_classifier.dart` | классификация углов (прямой/внутренний/внешний) |
| `domain/fast_path_merge.dart` | слияние близких линий/точек |
| `domain/sheet_ceiling.dart` | модель распознанного потолка |
| `domain/size_units.dart` | единицы (мм/см/м) и парсинг |

Строки: «Все стороны будут подтверждены сразу: введённые вами размеры, распознанные значения или пропуск, если числа нет», «Дата заказа/создания чертежа (7 Марта 2012)» — распознавание вытаскивает и дату с листа.

## 4. Черновики и кэш

- `deepceiling_draft_store.dart` — черновик распознавания (можно прервать и вернуться).
- `sheet_scan_photo_cache.dart` — кэш фото листа.
- `DeepCeilingDraftStore`, `SheetScanPhotoLayer`.

## 5. Импорт в чертёж/заказ

- `mapping/deepceiling_drawing_importer.dart` — перенос контура в редактор.
- `mapping/sheet_scan_order_importer.dart` — создание заказа/потолка из распознанного листа.
- Строки: «Импортировать», «Создать заказ», «Продолжить в редакторе».

**Вывод:** распознавание не заменяет редактор, а является быстрым вводом: дальше замерщик правит контур обычными инструментами.

## 6. Ограничения

- Точные форматы запросов/ответов `/detect/*` не восстановлены.
- Неизвестно, какая модель используется на сервере (OCR + CV), и как считается лимит «генераций».
- Связь DeepCeiling-аккаунта с Firebase-пользователем (по email/токену) не доказана.
- Качество распознавания не проверялось (нет runtime).
