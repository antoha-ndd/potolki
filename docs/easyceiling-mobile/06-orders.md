# 06. Заказы: список, карточка, статусы, календарь, платежи

**Файлы:** `features/orders/*` (35 + 6 `core/orders`), `core/models/{order_model,order_status,order_status_history_entry,order_payment_item,order_payment_method,order_ownership_transfer_tree}.dart`, `core/repositories/order_repository.dart`, `core/services/{order_copy_service,order_numbering_service,order_numbering_resolver,order_numbering_ui,ceiling_order_status_sync,ceiling_order_status_memory,auto_estimate_service,lead_source_templates_service,ceiling_name_templates_service}.dart`.

## 1. Экраны

| Файл | Роль |
|---|---|
| `orders_screen.dart` | список заказов (активные) |
| `order_detail_screen.dart` | карточка заказа: клиент, адрес, потолки, смета, платежи, чаты, задачи, фото |
| `order_calendar_screen.dart` + `widgets/order_schedule_calendar.dart` | календарь замеров/монтажей |
| `orders_archive_screen.dart` | архив |
| `order_search_screen.dart` + `order_search_settings_screen.dart` | поиск и настройки профиля поиска |
| `order_status_picker_screen.dart` | смена статуса |
| `order_client_extra_info_screen.dart` | доп. информация о клиенте |
| `order_event_reminders_screen.dart` + `reminders_settings_screen.dart` | напоминания по заказу |
| `payment_receipt_preview_screen.dart` | предпросмотр квитанции/чека |
| `order_copy_flow.dart` | копирование заказа |
| `ceiling_product_search_screen.dart` | подбор товара в смету заказа |
| `widgets/order_estimate_page.dart` | смета внутри заказа |
| `widgets/order_estimate_finance_dashboard.dart` | финансы: себестоимость/розница/прибыль |
| `widgets/order_payment_ledger_section.dart` | журнал платежей |
| `widgets/order_chats_tasks_page.dart` | чаты и задачи заказа |

## 2. Статусы и нумерация

- Наблюдаемые статусы/метки: **«Замер»**, **«Завершён»**, **«Без статуса»**, **«Архивные заказы»**, «Архив заказов».
- `OrderStatus` + `OrderStatusHistoryEntry` — история переходов; `ceiling_order_status_sync` синхронизирует статус заказа и потолков.
- Автонумерация: строки «Автонумерация включена. Следующий номер: `{preview}`. Управление префиксом и счётчиком — в профиле», диалог `order_numbering_dialog.dart`, `order_numbering_resolver/service`.
- Номер заказа печатается как «№ заказа: `{id}`».

**Вывод:** номер заказа — настраиваемый (префикс + счётчик + ручной ввод), с разрешением конфликтов через снапшот (`OrderNumberingSnapshot`).

## 3. Календарь и планирование

- `OrderScheduleIndex` — индекс событий по датам; `order_schedule_date_picker.dart`.
- События: замер, монтаж, «Замер и монтаж», «Замер выполнен», «Назначен замер».
- Строки: «Дата и время замера», «Тип замера», «Замер от угла», «Сначала ранний замер» / «Сначала поздний замер» — сортировка расписания.
- Напоминания привязаны к событиям (`order_event_reminder_editor.dart`), детали — в [18-reminders.md](18-reminders.md).

## 4. Платежи и финансы

| Модель/файл | Роль |
|---|---|
| `order_payment_item.dart` | платёж: сумма, метод, дата, комментарий |
| `order_payment_method.dart` | способ оплаты |
| `order_payment_list_kind.dart` | тип списка (по заказу/по потолку/сводный) |
| `order_payment_summary.dart` | итоги |
| `payment_receipt_pdf_service.dart` | PDF-чек/квитанция |
| `order_estimate_finance_dashboard.dart` | дашборд: себестоимость, розница, маржа |

Строки: «Закупочная стоимость», «Себестоимость», «Себестоимость = розница», «Итоговая стоимость», «До скидки», «Смета заказа», «Смета от Easy Ceiling», «Смета пуста».

## 5. Смета заказа и потолки

- Заказ содержит N потолков (`CeilingModel`), у каждого — чертёж, фактура, смета, фото, AI-визуализации.
- `OrderEstimateCeilingTile` — плитка потолка в смете; `EstimateQuantityHint`, `EstimateProductSheetHeader` — подсказки количества.
- `auto_estimate_service.dart` — авто-расчёт сметы (по площади/периметру/товарам).
- `ceiling_estimate_totals.dart`, `ceiling_estimate_price_writer.dart` — итоги и запись цен.
- Печать смет/PDF — [08-estimates-print.md](08-estimates-print.md).

## 6. Копирование и передача владения

- `order_copy_flow.dart` + `order_copy_service.dart` — копия заказа (потолки, смета, клиент).
- `order_ownership_transfer_tree.dart` + `order_ownership_transfer_media_service.dart` — перенос заказа другому владельцу/компании вместе с медиа.
- Строка: «Пренеси власништво» (серб.) — подтверждение переноса.

## 7. Поиск и архив

- `order_search_screen.dart`, `OrderListQuery`, `OrderSearchProfileSettings`, `directory_search_history`-паттерн.
- Архив: `orders_archive_screen.dart`, строки «Архив пуст», «Архивден издөө» (поиск из архива), «Вернуть из архива?».
- Фильтры/сортировки: `order_list_query.dart`, `order_payment_list_kind.dart`.

## 8. Клиент и источники лидов

- `lead_source_templates_service.dart` + `lead_source_templates_screen.dart` — шаблоны источников (сайт, рекомендация, соцсети).
- `ceiling_name_templates_service.dart` + `ceiling_name_templates_screen.dart` — шаблоны названий потолков.
- `order_client_extra_info_screen.dart` — дополнительная информация о клиенте.

## 9. Ограничения

- Полный enum статусов не восстановлен: в строках видны «Замер», «Завершён», «Без статуса», архив; остальные значения могут быть в enum без отображения.
- Схема полей `OrderModel` не извлечена (только имена файлов/строк).
- Бизнес-правила авто-сметы и порядок статусов не наблюдались.
