# 09. Каталоги (фактуры, товары, производители) и цены

**Файлы:** `features/texture_directory/*` (14), `features/product_directory/*` (10), `features/directory_pricing/*` (2), `features/directory_settings/*` (2), `core/models/{texture,texture_catalog,texture_color,product,product_category,manufacturer,directory_favorite}_model.dart`, `core/repositories/{texture,texture_catalog,texture_color,product,product_category,manufacturer,directory_favorite}_repository.dart`, `core/services/catalog_sync/*` (7), `core/directory/*` (15), `core/pricing/*` (8).

## 1. Фактуры (полотна)

| Файл | Роль |
|---|---|
| `textures_screen.dart` | список фактур |
| `texture_detail_screen.dart` | карточка фактуры |
| `texture_color_detail_screen.dart` | цвет/оттенок |
| `texture_catalogs_screen.dart` | каталоги производителя |
| `manufacturers_screen.dart` | производители |
| `texture_search_screen_new.dart` | поиск |
| `texture_bind_to_ceiling_screen.dart` | привязка к потолку |
| `texture_size_range_sheet.dart` | диапазон ширины рулона |
| `texture_directory_max_width.dart` | ограничения ширины |
| `widgets/texture_copy_to_company_dialog.dart` | копирование в компанию |

Строки: «Ширина полотна», «Усадка X/Y», «Введите название, код цвета или ширину фактуры», «У фактуры нет цветов. Добавьте их на вкладке "Цвета"», «Привязка `{name} — {color}` будет удалена, а усадки сброшены к значениям по умолчанию».

**Вывод:** фактура — это каталог → цвета → ширина/усадки; привязка к потолку переносит усадки в чертёж.

## 2. Товары и производители

| Файл | Роль |
|---|---|
| `product_search_screen_new.dart` | поиск товаров |
| `bundle_product_search_screen.dart` | поиск комплектов |
| `universal_products_screen.dart` | универсальные позиции |
| `product_detail_screen.dart` | карточка |
| `product_manufacturers_screen.dart` | производители товара |
| `dialogs/category_dialog.dart` | категории |
| `widgets/product_type_badge.dart` | тип товара |
| `widgets/product_category_list_card.dart` | категория списком |

Строки: «Без производителя», «Без производа», «Введите название фактуры, цвета или производителя», «Порядок фактур у каталогах і списках».

## 3. Области видимости и копирование

- `core/directory/catalog_scope.dart`, `directory_catalog_context.dart`, `directory_data_settings.dart` — глобальный/личный/компанийный каталог, страна, город, фильтры.
- `core/services/product_directory_copy_to_company_service.dart`, `texture_directory_copy_to_company_service.dart` — копия позиции в компанию.
- `core/services/catalog_sync/*` — отдельный синк каталогов: `catalog_sync_plan`, `collection_snapshot_sync`, `firestore_catalog_remote`, `linked_document_delta_sync`, `owner_scope_keys`.
- `core/services/local_catalog_rebuild_service.dart` + `local_catalog_rebuild_plan.dart` — пересборка локального каталога (например, при смене страны).
- `directory_search_history`, `directory_search_recommendations`, `directory_favorite_*` — история, рекомендации, избранное.

Строки: «На основе указанных стран в справочниках будут указываться производители и их каталоги… После сохранения данные автоматически…».

## 4. Цены и наценки

| Файл | Роль |
|---|---|
| `core/pricing/pricing_batch_service.dart` | массовое применение цен |
| `pricing_batch_models.dart` | модель батча |
| `pricing_field_calculator.dart` | расчёт поля |
| `pricing_override_merger.dart` | слияние переопределений |
| `pricing_percent_math.dart` | проценты/округление |
| `pricing_scope_resolver.dart` | область применения |
| `pricing_wizard_models.dart` | мастер |
| `features/directory_pricing/global_pricing_batch_screen.dart` | экран глобального батча |
| `core/services/general_discount_service.dart`, `general_discount_policy.dart` | общие скидки |

Наблюдаемые строки:

- «Коэффициент наценки», «наценка (1,5 = +50%)»;
- «Максимальная скидка (%)», «Максимальная скидка не ограничена», «Включить/выключить скидки и задать максимум %»;
- «Внимание: вы устанавливаете очень большую скидку (`{value}`)»;
- «Общая скидка заказа», «Общая скидка потолка», «На заказ уже задана общая скидка. Сначала уберите её…»;
- «Цены применяются один раз к позициям в выбранной области. Комплекты не изменяются. Добавление и удаление позиций в каталоге не отслеживается — при необходимости запустите снова»;
- «Заокруглення кута» / «Округление угла».

**Вывод:** две оси ценообразования — **наценка** (коэффициент) и **скидка** (общая/на потолок/на позицию, с лимитом). Массовое применение цен — разовая операция по выбранной области, без автоматического трекинга новых позиций.

## 5. Синхронизация каталогов

```
Firestore (глобальные каталоги + компанийные оверрайды)
        │  catalog_sync_plan / collection_snapshot_sync
        ▼
Локальный каталог (SQLite/Drift + кэш изображений)
        │  owner_scope_keys / scope_key
        ▼
UI: списки, поиск, избранное, карточки
```

- Батчи не смешивают глобальные и компанийные цены: `PricingScopeResolver` + `pricing_override_merger`.
- Удаление/переименование обрабатывается `linked_document_delta_sync` и `directory_country_prune_plan` (при смене страны).
- `global_texture_shrinkage_batch_service` — массовое обновление усадок фактур.

## 6. Ограничения

- Точная структура документа «товар/фактура» не восстановлена.
- Неизвестно, где хранятся глобальные каталоги (общий Firestore или отдельный сервис); в строках есть только имена коллекций-репозиториев.
- Формулы округления и порядок применения наценка→скидка не доказаны.
