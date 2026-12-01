# 04. Аутентификация, аккаунт и trial

**Файлы:** `features/auth/*` (7), `core/blocs/auth/*` (8), `core/services/auth_account_lookup.dart`, `account_deletion_service.dart`, `oauth_service.dart`, `email_api_service.dart`, `trial_access_service.dart`, `registration_country_location_service.dart`, `core/models/user_model.dart`.

## 1. Экраны

| Файл | Роль |
|---|---|
| `login_screen_new.dart` | вход: email/пароль, Google, Apple |
| `register_screen_new.dart` | регистрация |
| `forgot_password_screen.dart` | сброс пароля по email |
| `complete_profile_screen_new.dart` | обязательное заполнение профиля (телефон, имя, страна) |
| `widgets/auth_language_picker.dart` | смена языка до входа |
| `widgets/auth_support_button.dart` | поддержка на экране входа |
| `auth_form_route_args.dart` | аргументы навигации между формами |

## 2. Состояния AuthBloc

В пуле строк присутствуют имена состояний — это фактически карта жизненного цикла:

```
AuthInitialState → AuthLoadingState → AuthResolvingState
   ├─ AuthAuthenticatedState
   ├─ AuthAnonymousUpgradeState        (аноним → привязка email/Google/Apple)
   ├─ AuthLinkCredentialsRequiredState (email уже занят — нужен пароль старого аккаунта)
   ├─ AuthProfileCompletionRequiredState
   ├─ AuthAgreementsRequiredState      (не приняты соглашения)
   ├─ AuthMigratingState               (миграция локальных данных)
   ├─ AuthSigningOutState
   └─ AuthErrorState / AuthLocalCleanupFailedState
```

Строки подтверждают сценарий: «`{email}` уже зарегистрирован. Введите пароль существующего аккаунта, чтобы связать с Google/Apple»; «Сначала добавьте email в профиль — без него вход невозможен»; «Введите 6 цифр, пришедших на `{email}`».

## 3. Провайдеры и API

| Канал | Наблюдение |
|---|---|
| Firebase Auth | `signInWithEmailAndPassword`, `createUserWithEmailAndPassword`, `linkWithCredential`, `sendEmailVerification`, `delete` |
| Google | `google_sign_in`, `SignInHubActivity`, `androidx.credentials` |
| Apple | `sign_in_with_apple_platform_interface` |
| Анонимный вход | `ANON_UPGRADE start/ok endpoint=FirebaseAuth.linkWithCredential action=migrate` |
| Свой API | `POST /api/v1/mobile/auth/password-reset/request`, `/api/v1/mobile/auth/verify-email` на `api.easyceiling-cloud.ru` |
| Письма | `email_api_service.dart` (серверная отправка/статусы) |
| OAuth-токены | `oauth_service.dart` |

## 4. Локальные данные и выход

| Файл | Роль |
|---|---|
| `auth_local_data_wiper.dart` | стирание локальной БД/кэшей при выходе |
| `auth_logout_wipe_plan.dart` | план: что удалить, что сохранить |
| `auth_logout_recovery.dart` | восстановление после неудачного wipe |
| `auth_local_snapshot_merge.dart` | слияние локального снапшота при входе/смене аккаунта |
| `auth_session_rules.dart` | правила валидности сессии |

**Вывод:** выход — это не просто `signOut()`, а транзакционный сценарий «план wipe → стирание → восстановление при сбое». Это защита от утечки данных между аккаунтами на общем планшете.

## 5. Аккаунт и удаление

- `account_deletion_service.dart` + `AccountDeletionService`.
- Наблюдаемая строка: «Предупреждение: эта операция безвозвратна. Все ваши личные данные, заказы, потолки и каталоги будут удалены навсегда… Если вы владелец компании, компания и её данные…».
- Удаление идёт через Firebase Auth (`ACCOUNT_DELETION: Firebase Auth delete…`) и серверную очистку.
- `registration_country_location_service.dart` — определение страны регистрации (влияет на справочники производителей/каталогов).

## 6. Trial и доступ

- `TrialAccessCubit` + `trial_access_service` — пробный режим.
- Строки: «В пробном режиме часть чертежей не добавлена», «Подписка до {date}», «Подписка не активна», «Распознавание недоступно для этого аккаунта. Нужна подписка».
- Trial, судя по строкам, ограничивает **AI-распознавание** и часть чертежей, а не базовый вход.

## 7. Ограничения

- Точные правила (когда именно требуется профиль, какие поля обязательны) не восстановлены.
- Серверные контракты `/api/v1/mobile/auth/*` известны только по путям; тела запросов/ответов неизвестны.
- Фактическая криптография токенов и сроки жизни сессии не наблюдались.
