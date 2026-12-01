# 20. Производство: связка с изготовителем и отправка заказа

**Файлы:** `features/production/*` (13), `core/services/production/*` (6), `core/models/{production_manufacturer_model,production_manufacturer_ids,production_status_notification_scope}.dart`, `core/repositories/production_manufacturer_repository.dart`, `features/notifications/production_status_notification_setting.dart`.

## 1. Назначение

Связка «дилер/салон ↔ производитель»: подключить производителя по QR/коду, отправлять заказ в цех вместе с PDF, получать статусы производства.

Наблюдаемые строки: «Заказ отправлен на производство», «Не удалось отправить заказ на производство», «Выбрать производителя и отправить», **«PDF для производства: чертёж, швы, формы и визуализация»**.

## 2. Экраны

| Файл | Роль |
|---|---|
| `send_to_production_screen.dart` | отправка заказа |
| `production_action_grid.dart` | плитка действий |
| `production_link_flow.dart` | сценарий привязки |
| `production_link_network.dart` | сеть/поиск производителя |
| `production_manufacturer_card.dart` | карточка производителя |
| `production_manufacturer_info_screen.dart` | информация |
| `production_manufacturer_identity.dart` | идентификация |
| `production_manufacturer_mark.dart` | маркировка/бренд |
| `production_manufacturer_rows.dart` | строки списка |
| `production_owner_qr_screen.dart` + `production_owner_qr_share.dart` | QR владельца |
| `production_qr_photo.dart` + `production_qr_photo_prepare.dart` | QR на фото |

## 3. Сервисы

| Файл | Роль |
|---|---|
| `production_manufacturer_qr.dart` | генерация/разбор QR |
| `production_owner_code.dart` | код владельца |
| `production_manufacturer_link_access.dart` | права на привязку |
| `production_manufacturer_local_store.dart` | локальное хранение |
| `production_manufacturer_sync_plan.dart` | синхронизация |
| `production_send_request.dart` | запрос отправки |

QR-коды сканируются локально (ML Kit / `mobile_scanner`); строки: «Наведите камеру на QR-код», «Не удалось распознать QR-код на фото», «Нужен QR-код производителя».

## 4. Данные, которые уходят в цех

Судя по строкам, заказ для производства включает:

- чертёж, швы, формы (вырезы/узлы) и визуализацию — в PDF;
- «Длина швов для производителя», «Количество точек для производителя», «Площадь/периметр для производителя»;
- «Комментарий для производителя»;
- цены/данные производителя (строки «Ваши цены совпадают с производителем», «Ваши правки данных производителя»).

**Вывод:** это не просто «поделиться файлом», а структурированный заказ с ролями (дилер/производитель) и сверкой данных.

## 5. Статусы и уведомления

- `ProductionStatusNotificationScope` + `production_status_notification_setting.dart` — подписка на статусы.
- Статусы приходят push/в уведомления; открытие — через deep link.
- Строки: «Вопросы по лицензии производителя», «Каталоги от производителя доступны только для просмотра» — есть режим «каталог производителя» только для чтения.

## 6. Ограничения

- Полный список статусов производства и переходы не восстановлены.
- Неизвестен протокол обмена с производителем (Firestore? отдельный API?).
- Лицензионная модель производителя (кто платит, какие ограничения) не извлечена.
- Отправка в runtime не проверялась.
