# 03. Каркас приложения: запуск, DI, роутер, тема, локализация

**Файлы:** `lib/main.dart`, `lib/service_locator.dart`, `core/router/*`, `core/blocs/*`, `core/theme/*`, `core/layout/*`, `core/widgets/*` (62), `features/home/*`, `features/splash`, `features/onboarding`, `features/update`, `features/error`, `utils/localization/*`.

## 1. Точка входа и DI

| Файл | Роль |
|---|---|
| `main.dart` | `WidgetsFlutterBinding`, Firebase, Crashlytics/Performance, локализация, `service_locator`, `runApp` |
| `service_locator.dart` | get_it: синглтоны Firebase, БД, репозиториев, сервисов, фабрики блоков |
| `core/blocs/data_preloader` | прогрев справочников/компании/заказов до показа домашнего экрана |
| `core/blocs/app_version` | проверка минимальной версии, экран `update_required_screen` |
| `core/blocs/device_clock` | смещение часов устройства для корректных `updated_at` |
| `core/blocs/trial_access` | пробный доступ и ограничения |

**Вывод:** приложение стартует не с «формы», а с прогрева данных и восстановления сессии; холст/список открывается уже с данными. Это соответствует продуктовому сценарию «планшет, офлайн, сразу к делу».

## 2. Роутер

`core/router/app_router.dart` + `core/router/auth_startup_redirect.dart`:

- GoRouter, вложенные ветки `home` → `orders`/`ai`;
- редирект по `AuthState`: `initial/loading` → сплэш; `unauthenticated` → `/login` или `/onboarding`; `profileCompletionRequired` → `/complete-profile`;
- deep links из push ведут на `/orders/:id`, `/chats`, `/tasks`, `/notifications`;
- `navigator_resizable`, `lazy_load_indexed_stack` — сохранение состояния вкладок.

**Наблюдаемые маршруты:**

```
/login  /register  /forgot-password  /complete-profile  /onboarding
/home  /home/orders  /home/ai
/orders  /orders/:id  /orders-archive
/chats  /tasks  /tasks/new
/companies  /companies/:id  /companies/create  /companies/:id/edit  /companies/:id/invite
/invitations  /products  /textures  /trash
/profile  /profile/edit  /settings  /settings/language
/support  /notifications  /reminders
```

## 3. Домашний каркас

| Файл | Роль |
|---|---|
| `features/home/home_shell_screen.dart` | контейнер вкладок/веток |
| `features/home/home_navigation.dart` | нижняя навигация/rail |
| `features/home/side_menu.dart` | боковое меню на планшете |
| `features/home/home_shell_header.dart` | шапка, аватар, компания |
| `features/home/invitation_count_badge.dart` | счётчик приглашений |
| `features/home/home_shell_scope.dart` | доступ к состоянию каркаса из вкладок |

Адаптивность: `core/widgets/adaptive_navigation_rail_column.dart`, `core/layout/breakpoints.dart`, `app_layout_adaptive_thresholds.dart` — переключение «телефон/планшет», масштаб интерфейса (`app_layout_scale`), крупные зоны нажатия.

## 4. Тема и визуальный язык

- `core/theme/app_theme.dart` — светлая/тёмная темы, `adaptive_theme` (system/light/dark).
- `drawing_canvas_theme.dart` — отдельная палитра холста (линии, точки, подсветка, слои).
- `theme_extensions.dart`, `typography_extensions.dart` — семантические цвета/шрифты.
- `core/widgets/animated_blueprint_background.dart` — «чертёжный» фон сплэша/онбординга.
- Брендовая иконка `assets/images/app_icon.png`, шрифт только `MaterialIcons-Regular.otf` (кастомного шрифта нет).

## 5. Сплэш, онбординг, соглашения

| Файл | Роль |
|---|---|
| `features/splash/splash_screen_new.dart` | заставка, ожидание auth/preload |
| `features/onboarding/onboarding_screen_new.dart` | знакомство, выбор языка/страны |
| `features/onboarding/widgets/legal_agreements_dialog.dart` | принятие пользовательского соглашения, политики, согласия на рекламу |
| `features/update/update_required_screen.dart` | блокирующее обновление |
| `features/error/initialization_error_screen.dart` | ошибка инициализации с retry |

Ссылки на юридические документы (наблюдаемые строки):
`https://easyceiling.ru/files/LS/EasyCeiling_Mobile_Политика_конфиденциальности.pdf`,
`...Пользовательское_соглашение.pdf`, `...Согласие_на_обработку_персональных_данных.pdf`, `...Согласие_на_получение_рекламы.pdf`,
`https://easyceiling.ru/files/LS/AI_Визуализация_потолка_условия.pdf`.

## 6. Локализация

- Строки **встроены в Dart**, а не в ARB/JSON: в `libapp.so` найдено **16 689** уникальных кириллических строк и десятки тысяч латинских.
- Каталог языков: `utils/localization/app_language_catalog.dart`; выбор — `features/settings/language_selection_screen.dart`; форматирование — `locale.dart`, `locale_format.dart`.
- Наблюдаемые языки (по переводам строк): русский, украинский, казахский, киргизский, узбекский, сербский, хорватский, болгарский, румынский, испанский, португальский, французский, немецкий, итальянский, турецкий; встречаются арабские/китайские фрагменты (возможно, из справочника стран, а не UI).
- Форматы: `phone_format_utils`, `number_format_utils`, `currency_utils`, `country_currency_utils`, `email_format_utils`.
- Ошибки Firebase переводятся `utils/firebase_error_translator.dart`.

**Вывод:** локализация сделана «в коде» — быстро для продукта, но дорого в поддержке; новый язык = правки Dart, а не файл перевода.

## 7. Наблюдаемые имена классов

`AuthBloc`, `DataPreloaderBloc`, `DeviceClockCubit`, `TrialAccessCubit`, `AppVersionCubit`, `HomeShellScope`, `SideMenu`, `OnboardingScreen`, `LegalAgreementsDialog`, `UpdateRequiredScreen`, `LanguageSelectionScreen`, `AdaptiveThemeManager`, `AppLayoutConfig`, `AppLayoutScale`.

## 8. Ограничения

- Точный порядок инициализации и дерево зависимостей get_it не восстановлены (нет тел функций).
- Список языков — по наличию переводов, не по каталогу; часть строк может быть из справочников стран.
- Роуты собраны из строковых литералов; фактическая вложенность GoRouter может отличаться.
