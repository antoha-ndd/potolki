# 05. Компании, приглашения, профиль, реквизиты

**Файлы:** `features/companies/*` (8), `features/invitations/*`, `features/requisites/*`, `features/profile/*`, `features/settings/*`, `features/support/*`, `features/trash/*`, `core/models/{company,company_membership,invitation,requisites,user}_model.dart`, `core/services/company_access_probe.dart`, `company_scope_janitor.dart`, `core/repositories/{company,invitation}_repository.dart`.

## 1. Компании

| Экран | Роль |
|---|---|
| `companies_screen.dart` | список компаний, переключение |
| `company_detail_screen.dart` | карточка, участники, роли, действия |
| `create_company_screen.dart` | создание (создатель = владелец) |
| `edit_company_screen.dart` | название, страна, данные |
| `invite_user_screen.dart` | приглашение по email с ролью |
| `widgets/company_card.dart`, `company_benefits_carousel.dart` | карточки/онбординг преимуществ |

Наблюдаемые строки:

- «После создания компании вы станете её владельцем. Вы сможете приглашать участников, управлять доступом и редактировать информацию».
- «`{user}` приглашает вас в компанию как `{role}`».
- «Владелец компании с полным доступом», «Роль в компании», «Добавить участника», «Исключить участника?», «Нет других участников компании».
- «Чтобы открыть это уведомление, перейдите в режим компании `{company}`» — **режим компании** переключает область данных.

**Модель доступа (вывод):** личные данные и данные компании разделены `scope_key`; переключение компании меняет активный scope, а `company_scope_janitor` подчищает «осиротевшие» записи. Роли как минимум: владелец + приглашаемые роли (точный enum не восстановлен).

## 2. Приглашения

- `InvitationModel`, `InvitationRepository`, `InvitationsScreen`.
- Приглашение по email, с ролью, со счётчиком в шапке (`invitation_count_badge.dart`).
- События: `UserInvitationsUpdatedEvent`, `CompanyInvitationsUpdatedEvent`, `CompanyMembersUpdatedEvent`, `ActiveCompanyDocumentUpdatedEvent` — реактивная синхронизация через Firestore-снапшоты.

## 3. Профиль и настройки

| Файл | Роль |
|---|---|
| `features/profile/profile_screen.dart` | профиль, AI-аккаунт, компания, подписка |
| `features/profile/edit_profile_screen.dart` | имя, телефон, email, аватар |
| `features/settings/settings_screen.dart` | уведомления, тема, язык, данные |
| `features/settings/language_selection_screen.dart` | выбор языка |
| `features/directory_settings/*` | страна/город, фильтры справочников |
| `features/trash/trash_screen.dart` | корзина потолков |

Строки: «В аккаунте нет почты. Добавьте её в профиле», «Сначала добавьте email — без него вход невозможен» — email обязателен для входа и AI-функций.

## 4. Реквизиты

`features/requisites/requisites_screen.dart` + `RequisitesModel` + `RequisitesScope`.

- Реквизиты компании/ИП используются в шаблонах документов (подстановка в DOCX/XLSX/PDF) и в печатных формах.
- Область действия (`scope`) — личные или компании.

## 5. Поддержка и внешние каналы

`features/support/support_screen.dart`, `support_messenger.dart`, `core/services/contact_launcher.dart`.

Наблюдаемые контакты:

- Telegram: `https://t.me/easyceiling_official`, бот `EasyCeiling_Official_Bot`;
- MAX: `https://max.ru/id720504508532_biz`, бот `..._bot`;
- VK: `https://vk.com/easyceiling`;
- Rutube: `https://rutube.ru/channel/42302528/`;
- Google Play: `...?id=com.easyceiling.mobile.client`.

## 6. Копирование справочников в компанию

`product_directory_copy_to_company_service.dart`, `texture_directory_copy_to_company_service.dart` + диалоги `product_copy_to_company_dialog.dart`, `texture_copy_to_company_dialog.dart`.

Сценарий: личный/глобальный товар или фактура копируется в компанию, чтобы цены/состав были общими для сотрудников. Строки: «Компанияға көшіру керек пе?» / «Скопировать в компанию?».

## 7. Ограничения

- Точная матрица ролей и прав не восстановлена (только владелец + «роль»).
- Неизвестно, как именно `scope_key` кодирует компанию/пользователя.
- Серверные правила Firestore (security rules) недоступны.
