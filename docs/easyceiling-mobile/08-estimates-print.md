# 08. Смета, печатные формы и PDF для цеха

**Файлы:** `features/new_drawing/blocs/{estimate_bloc,estimate_state,estimate_event}.dart`, `blocs/estimate_pdf/*`, `blocs/ceiling_print_form/*`, `data/estimate_*_composer.dart`, `data/ceiling_print_form_composer.dart`, `models/estimate_pdf/*`, `models/ceiling_print_form/*`, `services/estimate_pdf/*`, `services/ceiling_print_form/*`, `services/pdf/*`, `ui/estimate_pdf/*`, `ui/ceiling_print_form/*`; плюс `core/services/ceiling_estimate_totals.dart`, `ceiling_estimate_price_writer.dart`, `global_texture_shrinkage_batch_service.dart`.

## 1. Смета

| Компонент | Роль |
|---|---|
| `EstimateBloc` / `EstimateEvent` / `EstimateState` | состояние сметы в редакторе |
| `EstimateTab`, `EstimateEditSheets` | вкладка и листы редактирования |
| `EstimateProductSheetHeader`, `EstimateQuantityHint` | выбор товара, подсказки количества |
| `EstimateFixtureLinkCard` | связь светильника со сметой |
| `auto_estimate_service.dart` | авто-расчёт |
| `ceiling_estimate_totals.dart` | итоги (площадь, периметр, стоимость) |
| `ceiling_estimate_price_writer.dart` | запись цен |
| `fixture_estimate_reconciler.dart` | сверка при изменении светильников |
| `estimate_stream_merge.dart` | слияние потоков обновлений |

Наблюдаемые строки: «Смета», «Смета пуста», «Смета заказа», «Смета от Easy Ceiling», «Итоговая стоимость», «До скидки», «Себестоимость», «Закупочная стоимость».

**Вывод:** смета живёт внутри чертежа (а не отдельным модулем): изменения геометрии/светильников пересчитывают количество и суммы.

## 2. Печатная форма потолка

| Файл | Роль |
|---|---|
| `CeilingPrintFormCubit` | состояние формы |
| `ceiling_print_form_data.dart` | данные формы |
| `ceiling_print_form_settings.dart` | настройки блоков |
| `ceiling_print_form_template.dart` | шаблон |
| `ceiling_print_form_labels.dart` | подписи |
| `ceiling_print_form_composer.dart` | сборка документа |
| `ceiling_drawing_png_resolver.dart` | рендер чертежа в PNG |
| `ceiling_print_form_drawing_capture.dart` | захват холста |
| `ceiling_print_form_pdf_service.dart` | сборка PDF |
| `ceiling_print_form_templates_store.dart` | сохранённые шаблоны |
| `ui/ceiling_print_form/widgets/*` | настройки, превью, выбор медиа |

Наблюдаемые строки:

- «Печатная форма», «Печатная форма потолка», «Сформировать печатную форму», «Данные для печатной формы ещё не готовы»;
- «PDF печатной формы потолка с чертежом и визуализацией»;
- «Комментарий для клиента», «Комментарий для монтажников», «Примечание для производства», «Примечание для монтажника».

**Вывод:** печатная форма — конструктор: блоки включаются/выключаются, добавляются фото и визуализации AI, отдельные примечания для клиента/монтажника/производства.

## 3. PDF сметы заказа

| Файл | Роль |
|---|---|
| `order_estimate_pdf_cubit.dart` | PDF по всему заказу |
| `order_estimate_pdf_state.dart` | состояние |
| `estimate_order_pdf_composer.dart` | сборка документа |
| `order_estimate_pdf_data.dart` | данные заказа |
| `order_pdf_order_settings.dart` | настройки заказа |
| `order_pdf_ceilings_section.dart` | секция потолков |
| `order_pdf_order_totals_section.dart` | итоги |
| `order_pdf_footer_note_field.dart` | примечание в футере |
| `order_estimate_pdf_screen.dart` | экран предпросмотра |

Строки: «PDF сметы заказа», «PDF сметы с настройками состава, цен и блоков документа», «PDF с печатными формами всех построенных потолков заказа в одном документе», «Выберите потолки для PDF. Нажмите, чтобы настроить состав».

## 4. PDF для производства

Наблюдаемая строка: **«PDF для производства: чертёж, швы, формы и визуализация»** (и переводы). Это отдельный сценарий от «сметы для клиента»: цех получает чертёж, раскладку швов, формы (вырезы/узлы) и визуализацию.

Смежные сервисы:

- `ceiling_print_form_pdf_service.dart` — печатная форма;
- `pdf_ceiling_media_row.dart`, `pdf_media_aspect_grid.dart`, `pdf_media_aspect_packer.dart`, `pdf_page_break_rules.dart`, `pdf_styled_media_section.dart` — вёрстка медиа/страниц;
- `pdf_document_theme.dart` — тема PDF;
- `core/services/pdf/pdf_safe_image_bytes.dart` — безопасная подготовка изображений.

## 5. Оплата монтажникам

В смете/печати есть отдельный блок вознаграждения монтажников. Наблюдаемые строки:

- «Оплата монтажникам», «Оплата монтажнику», «Итого монтажнику»;
- «Оплата монтажникам как % от розницы», «…как % от себестоимости»;
- «исходной цене оплаты монтажникам», «итоговая цена оплаты монтажникам», «Также обновить оплату монтажникам».

**Вывод:** модель оплаты — процент от розницы или себестоимости, с возможностью обновления при пересчёте сметы.

## 6. Шаблоны и файлы

- Шаблоны печатных форм и смет хранятся отдельно (`*_templates_store.dart`), выбираются в UI (`*_template_selector.dart`).
- Имя файла формируется `print_form_filename.dart`.
- Сохранение — через нативный канал `easyceiling/device_export` в `Download/EasyCeiling` (см. [02-platform.md](02-platform.md#5-нативный-мост-экспорт-файлов)).
- Предпросмотр — `PrintFormPreviewTab`, `PdfPreviewTab`, `ZoomablePdfPreview`.

## 7. Ограничения

- Точный состав блоков и порядок страниц не восстановлены (только имена настроек).
- Формулы итогов и налогов не извлечены.
- «Единый раскрой», «Раскрой по полотнам», «Таблица координат» из документации EasyCeiling в строках приложения явно не найдены — возможно, эти формы генерируются на стороне десктопа/облака, а не мобильного клиента.
- PDF-рендеринг не запускался.
