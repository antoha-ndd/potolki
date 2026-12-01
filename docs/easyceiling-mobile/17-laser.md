# 17. Лазерные рулетки по Bluetooth LE

**Файлы:** `core/services/laser_ruler/*` — 13 файлов; UI: `features/new_drawing/blocs/laser_ruler_bloc.dart`, `ui/widgets/laser_device_select_sheet.dart`, `ui/widgets/common/laser_measurement_listener.dart`; библиотека `flutter_blue_plus`.

## 1. Состав

| Файл | Роль |
|---|---|
| `laser_ruler_service.dart` | фасад: скан, подключение, измерения |
| `laser_ruler_adapter.dart` | интерфейс адаптера бренда |
| `bosch_adapter.dart` | протокол Bosch |
| `leica_adapter.dart` | протокол Leica |
| `condtrol_adapter.dart` | протокол Condtrol |
| `generic_uart_adapter.dart` + `generic_uart_profile.dart` | универсальный UART-профиль (UUID сервисов/характеристик, парсинг) |
| `composite_adapter.dart` | композит: пробует несколько адаптеров |
| `laser_ble_gatt.dart` | GATT-операции |
| `laser_ble_op_queue.dart` | последовательная очередь BLE-операций |
| `laser_ble_device_registry.dart` | реестр известных устройств |
| `laser_ble_permissions.dart` | разрешения Bluetooth |
| `laser_ble_log.dart` | лог обмена |

## 2. Сценарий

```
1. Пользователь открывает выбор устройства (laser_device_select_sheet)
2. Скан BLE → реестр (имя/бренд/профиль)
3. Подключение → GATT discovery
4. CompositeAdapter выбирает Bosch/Leica/Condtrol/Generic UART
5. Измерение приходит в LaserRulerBloc
6. laser_measurement_listener подставляет число в активное поле ввода
```

Наблюдаемые строки: «Лазерная рулетка», «Лазерные устройства», «Bluetooth выключен. Включите его в настройках», «Разрешения Bluetooth не предоставлены», «Bluetooth недоступен на этом устройстве».

## 3. Почему адаптеры

У брендов разные BLE-профили и форматы кадров. `LaserRulerAdapter` — общий контракт; `CompositeAdapter` перебирает реализации, пока одна не начнёт отдавать валидные измерения. `GenericUartProfile` описывает UUID/команды для «безымянных» UART-дальномеров.

**Вывод:** поддержка заявлена не «на словах»: в коде есть три брендовых адаптера + generic-профиль, очередь операций и лог — типичный продакшн-уровень для BLE.

## 4. Разрешения и ограничения Android

- `BLUETOOTH_SCAN` (`neverForLocation`) и `BLUETOOTH_CONNECT` для API 31+.
- Классические `BLUETOOTH`/`BLUETOOTH_ADMIN` + `ACCESS_FINE_LOCATION` с `maxSdkVersion=30` — для старых Android.
- `laser_ble_permissions.dart` обрабатывает отказ/блокировку.

## 5. Интеграция с чертежом

- `LaserRulerBloc` хранит состояние подключения/последнее измерение.
- `laser_measurement_listener.dart` — «слушатель» на экране: пойманное значение вставляется в поле (сторона, диагональ, отступ).
- Строка «Применить это расстояние между всеми светильниками на линии» — измерение можно размножить по линии.

## 6. Ограничения

- Конкретные UUID/команды и парсинг кадров не извлечены (только имена).
- Неизвестно, какие модели Bosch/Leica/Condtrol поддерживаются.
- Точность/задержки не измерялись; устройства в runtime не подключались.
- Возможен fallback на ручной ввод — подтверждается наличием клавиатуры, но не логикой.
