# 10. AI-визуализация (`ai_imagine`)

**Файлы:** `features/ai_imagine/*` — **118** файлов: `presentation` (67), `data` (42), `bloc` (3), `config`, `platform`, `utils`. Плюс `core/models/{ceiling_ai_generation_model,ai_ceiling_transform_prompt}.dart`.

Это отдельный продукт внутри приложения: генерация визуализаций натяжного потолка по фото комнаты, со своим аккаунтом, балансом, рефералами и командой.

## 1. Внешняя система

| Параметр | Наблюдение |
|---|---|
| API | `https://imagine.deepceiling.ru` |
| Авторизация | отдельный JWT-слой (`ai_imagine_jwt_util`, `ai_imagine_token_holder`, `ai_imagine_token_storage`); использование Firebase ID-token не подтверждено |
| Аккаунт | отдельный AI-аккаунт (форма входа/код — вывод по экранам); `AiImagineAuthRepository`, `ai_imagine_session_cleaner` |
| Биллинг | `ai_imagine_billing_context`, `billing_models`, `AiBalanceScreen`, `ai_wallet_mode_switch` |
| История | локальное хранилище + удалённая (`AiImagineHistoryStore`, `ai_remote_history_mapper/importer`) |
| Конфиг UI | `ai_imagine_ui_config_models` + `..._v2_models`, репозиторий конфига |
| Команда | `ai_team_screen`, `ai_team_invites_screen`, `ai_team_report_screen`, `AiImagineTeamRepository` |
| Рефералы | `ai_referral_screen`, `AiImagineReferralRepository`, поле кода при входе |

Строки подтверждают отдельность: «AI аккаунт», «Ваш профиль AI», «Мы синхронизируем визуализации из вашего AI-аккаунта», «Выбор запоминается на всех устройствах. Генерации между счетами не переносятся».

## 2. Экраны и потоки

| Экран | Роль |
|---|---|
| `ai_mode_tab_screen.dart` / `ai_hub_mode.dart` | хаб AI-режима |
| `ai_create_home_view.dart` | точка входа «создать визуализацию» |
| `ai_generate_flow_screen.dart` | генерация по фото |
| `ai_prompt_flow_screen.dart` | генерация по текстовому промпту |
| `ai_constructor_flow_screen.dart` + `constructor/*` | пошаговый конструктор (ветки/уровни/цвета) |
| `ai_room_photo_markup_screen.dart` | разметка области потолка на фото |
| `ai_generation_session_screen.dart` | сессия генерации (очередь/прогресс) |
| `ai_generation_result_screen.dart` | результат: сохранить/поделиться/привязать |
| `ai_history_screen.dart` | история |
| `ai_catalog_pick_screen.dart` | выбор стиля/каталога |
| `ai_balance_screen.dart` | баланс/пополнение |
| `ai_team_*`, `ai_referral_screen.dart` | команда и рефералы |

Наблюдаемые строки: «AI-визуализация потолка», «Визуализация готова», «Визуализация жасаңыз» (создайте визуализацию), «Бот для визуализации потолка по фотографии комнаты», «Для входа в AI-режим примите условия использования сервиса визуализации потолка».

## 3. Генерация: данные и задания

| Файл | Роль |
|---|---|
| `ai_generation_job.dart` | задание генерации |
| `ai_generation_job_runner.dart` | запуск/опрос задания |
| `ai_generation_request_record.dart` | запрос |
| `ai_generation_models.dart` | модели результата |
| `ai_imagine_generation_repository.dart` | API-обёртка |
| `ai_imagine_network_retry.dart` | ретраи |
| `ai_imagine_dio_errors.dart` | ошибки |
| `ai_imagine_source_image_processor.dart` | подготовка фото |
| `ai_imagine_room_photo_cache.dart` | кэш фото комнаты |

**Вывод:** генерация асинхронная: приложение создаёт job, опрашивает статус, кладёт результат в историю; при обрыве сети — ретраи и «незавершённые задания» (`ai_pending_jobs_section`).

## 4. Разметка комнаты

- `ai_room_photo_markup_screen.dart`, `ai_photo_markup_canvas.dart`, `ai_markup_stroke_painter.dart`, `ai_room_markup_strokes.dart`, `ai_room_markup_overlay_exporter.dart`.
- Пользователь обводит потолок/стены кистью; штрихи экспортируются как оверлей и уходят в запрос.
- Строки: «Выберите "Кисть" и обведите область. "Перемещение" — для масштаба», «Сначала добавьте фото комнаты».

## 5. Конструктор

`ai_constructor_engine.dart`, `ai_constructor_payload_builder.dart`, `ai_constructor_session.dart`, `ai_constructor_local_models.dart`, `AiConstructorSession`, `AiConstructorBranchState`, `AiConstructorLevelState`.

- Пошаговый выбор: тип потолка, цвет, фактура, освещение, стиль.
- Собирает payload для API и локальную сессию (можно вернуться/переиграть).
- UI: `ai_constructor_segment_control`, `..._step_carousel`, `..._value_grid`, `..._color_picker_sheet`, `..._custom_inputs`.

## 6. Биллинг и ограничения

- Баланс: `AiBalanceScreen`, `AiWalletModeSwitch`, `ai_billing_chrome`.
- Строки: «AI аккаунт», «Баланс», «Пополнить», «Генерации», «Реферальная программа».
- «Генерации между счетами не переносятся» — баланс привязан к AI-аккаунту, не к Firebase-пользователю.
- Ошибки лимитов: «Для распознавания не хватает генераций» (общий пул с DeepCeiling?), «На сегодня распознавания закончились».

## 7. Результат и связь с потолком

| Файл | Роль |
|---|---|
| `ai_generation_result_view.dart` | показ результата |
| `ai_generation_result_image_resolver.dart` | загрузка изображения |
| `ai_generation_result_capabilities.dart` | доступные действия |
| `ai_share_image_dialog.dart` | «поделиться» |
| `ai_ceiling_bind_dialogs.dart` | привязать к потолку заказа |
| `ai_ceiling_persistence_service.dart` | сохранение в заказ/Storage |
| `ai_ceiling_studio_panel.dart`, `ai_ceiling_visualization_section.dart` | секция визуализаций в карточке потолка |
| `ai_order_ceiling_photo_picker_screen.dart` | выбор фото потолка из заказа |

Строки: «Все AI-визуализации привязаны к этому потолку», «`{title}` — результат генерации будет отвязан от этого потолка. Локальная запись истории сохранится».

## 8. Команда и рефералы

- Приглашения в команду: «Человек получает приглашение и входит сам. Автоматически в команду не добавляется».
- Отчёт команды: `ai_team_report_screen.dart` (расход генераций/активность).
- Реферальный код вводится при регистрации AI-аккаунта (`ai_auth_referral_code_field.dart`), бонусы — на баланс.
- `ai_messenger_launcher.dart` — переход в мессенджер (Telegram/MAX) для поддержки AI.

## 9. Ограничения

- Контракты API (эндпоинты, поля, статусы job) не восстановлены — известен только базовый хост.
- Модель генерации (какая нейросеть) не наблюдается; на устройстве MIGAN используется только для ластика.
- Тарифы/цены генераций не извлечены.
- Отдельный JWT-аккаунт и его связь с Firebase-пользователем (по email?) не доказана.
