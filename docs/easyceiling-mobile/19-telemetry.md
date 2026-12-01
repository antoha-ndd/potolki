# 19. Телеметрия, диагностика, версии и качество

**Файлы:** `core/telemetry/*` (4), `core/services/{app_version_service,boot_diagnostics_session,boot_diagnostics_uploader,device_identity,device_info_service,server_reachability,device_export_service}.dart`, debug-сервисы (`*_debug_service.dart`), `utils/logging/*`, `core/models/{app_version_info,device_info_model,user_device_model}.dart`.

## 1. Наблюдаемость

| Система | Наблюдение |
|---|---|
| Firebase Crashlytics | `firebase_crashlytics`, `libcrashlytics*.so`, `CrashlyticsNdkRegistrar`; `crash_report_policy.dart` |
| Firebase Performance | `firebase_performance`, `firebase_performance_interceptor.dart` — Dio-интерсептор с URL-нормализацией (`performance_http_url.dart`) |
| Firebase Analytics | **не подтверждён**: пакета `firebase_analytics` нет в пуле; есть Crashlytics/Performance и собственные события |
| Firebase Remote Config | нативные регистраторы в манифесте есть, но Dart-пакета `firebase_remote_config` в пуле нет — использование из приложения **не подтверждено** |
| ~~Amplitude~~ | **не подтверждён**: строки `Amplitude`/`_AmplitudeMixin@...` относятся к `package:record` (амплитуда аудио), а не к продуктовой аналитике |
| Boot diagnostics | `boot_diagnostics_session.dart` + `uploader` — сбор и отправка лога холодного старта |
| Device identity | `device_identity.dart`, `device_info_service.dart`, `user_device_model` — идентификация устройства для push/лимитов |

## 2. Версии и обновления

| Файл | Роль |
|---|---|
| `core/services/app_version_service.dart` | проверка минимальной версии |
| `core/repositories/app_version_repository.dart` | источник данных |
| `core/models/app_version_info.dart` | модель |
| `core/blocs/app_version/app_version_cubit.dart` | состояние |
| `features/update/update_required_screen.dart` | блокирующий экран |

Строки: «Версии, инструкции и контакты», «Обновите приложение», «Проверьте соединение». **Вывод:** сервер может принудительно блокировать устаревшие версии — важно для миграций схемы.

## 3. Диагностика и debug-инструменты

В коде есть целый набор служебных сервисов (доступны, вероятно, в debug/по флагу):

| Сервис | Назначение (по имени) |
|---|---|
| `boot_diagnostics_session/uploader` | лог загрузки |
| `server_reachability` | доступность API/Firestore |
| `user_data_integrity_debug_service` | проверка целостности данных пользователя |
| `user_orders_preview_debug_service` | предпросмотр заказов |
| `new_users_stats_debug_service` | статистика новых пользователей |
| `chat_messages_stats_debug_service` | статистика сообщений |
| `account_profile_integrity_debug_service` | целостность профиля |
| `debug_company_wipe_service` | очистка компании (debug) |
| `debug_hide_manufacturer_batch_service` | скрытие производителей (debug) |
| `debug_broadcast_contract_template_service` | рассылка шаблона договора (debug) |
| `device_export_service` | экспорт данных устройства |

Наличие таких сервисов — признак зрелой поддержки: разработчики могут чинить данные конкретного пользователя, не имея доступа к его планшету.

## 4. Логи и трассировка

- `utils/logging/app_boot_trace.dart` — этапы старта.
- `utils/logging/auth_id_token_trace.dart` — трассировка ID-токена (без секретов).
- `deepceiling_http_log.dart`, `laser_ble_log.dart` — предметные логи.
- `core/services/network_retry.dart` — единая политика ретраев.

## 5. Приватность

- Есть отдельные PDF-согласия: политика конфиденциальности, пользовательское соглашение, согласие на обработку ПДн, согласие на рекламу.
- Crashlytics/Performance — два подтверждённых канала; политика `crash_report_policy` может ограничивать отправку.
- Токены — в `flutter_secure_storage`.
- Точный состав отправляемых данных не восстановлен.

## 6. Ограничения

- Какие именно события уходят в телеметрию — не извлечено.
- Неизвестно, включён ли сбор в релизе и какие флаги (если есть) управляют телеметрией.
- Debug-сервисы могут быть недоступны в релизной сборке (R8 мог их удалить/скрыть).
