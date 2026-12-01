# 13. Документы: DOCX, XLSX, PDF, шаблоны и хаб

**Файлы:** `core/documents/docx/*` (8), `core/documents/fidelity/*` (6), `core/documents/xlsx/*` (18), `features/document_templates/*` (25), `features/document_hub/*` (12), `core/services/documents/*` (13), `core/models/{document_format,document_template_model,document_template_scope}.dart`, `core/repositories/document_template_repository.dart`.

Самый «тяжёлый» после черчения блок: полноценное редактирование офисных документов и шаблонов прямо на планшете.

## 1. Форматы и библиотеки

| Формат | Библиотека/слой | Назначение |
|---|---|---|
| DOCX | `docx_creator` + `core/documents/docx` | чтение/запись Word, конвертация в rich text |
| DOCX-редактор | `flutter_quill` + `quill_native_bridge` | WYSIWYG-редактирование |
| XLSX | `excel_plus` + `worksheet` + `core/documents/xlsx` | чтение/запись Excel, стили, формулы |
| PDF | `pdf` + `printing` | генерация и печать |
| OOXML | `archive`, `xml`, `petitparser` | низкоуровневые патчи ZIP/XML |

## 2. DOCX-слой

| Файл | Роль |
|---|---|
| `docx/document_quill_converter.dart` | DOCX ↔ Quill Delta |
| `docx/document_quill_line_metadata.dart` | метаданные строк/абзацев |
| `docx/document_line_edit.dart` | правка строки |
| `docx/docx_ast_repair.dart` | починка битого AST |
| `docx/docx_export.dart` | сборка DOCX |
| `docx/docx_layout_patch.dart` | патч разметки |
| `docx/docx_theme_color_codec.dart` | цвета темы |
| `docx/empty_docx_factory.dart` | пустой документ |

**Вывод:** документ не пересобирается с нуля — он правится точечно, чтобы сохранить исходное оформление. Это критично для договоров/актов с логотипами и таблицами.

## 3. Слой fidelity (сохранение оформления)

| Файл | Роль |
|---|---|
| `document_block_style.dart` + `_codec` | стили блоков (отступы, выравнивание) |
| `document_run_style.dart` + `_codec` | стили фрагментов (шрифт, размер, цвет) |
| `document_display_font.dart` | подстановка шрифтов |
| `xlsx_preserved_cell_style.dart` | сохранённые стили ячеек Excel |

Слой нужен, потому что `flutter_quill` и `excel_plus` не умеют всё, что есть в Office; неподдерживаемое сохраняется «как было» и возвращается при экспорте.

## 4. XLSX-слой

| Файл | Роль |
|---|---|
| `xlsx/xlsx_workbook.dart`, `_snapshot.dart` | книга и снимок |
| `xlsx/xlsx_archive_context.dart` | ZIP-контекст OOXML |
| `xlsx/xlsx_baseline_patcher.dart` | патч поверх исходного файла |
| `xlsx/xlsx_cell_codec.dart` | ячейки |
| `xlsx/xlsx_dimension_codec.dart` | размеры/диапазоны |
| `xlsx/xlsx_excel_adapter.dart` | адаптер библиотеки |
| `xlsx/xlsx_formula_bar.dart` | строка формул |
| `xlsx/xlsx_merge_export.dart` | объединённые ячейки |
| `xlsx/xlsx_rich_text_codec.dart` | rich-text в ячейке |
| `xlsx/xlsx_sheet_cell_index.dart` | индекс ячеек |
| `xlsx/xlsx_sheet_data_clone.dart` | клонирование листа |
| `xlsx/xlsx_strike_font_patch.dart` | зачёркивание |
| `xlsx/xlsx_style_codec.dart`, `xlsx_styles_xml_codec.dart`, `xlsx_worksheet_style_index.dart` | стили |
| `xlsx/xlsx_worksheet_merge_patch.dart` | патч объединений |

Наблюдаемые строки: «В документе Excel нет листов», «Лист `{name}` будет удалён из шаблона», «`{name}` лист шаблона будет удалён».

## 5. Шаблоны документов

| Файл | Роль |
|---|---|
| `document_templates_screen.dart` | список шаблонов |
| `document_template_editor_screen.dart` | редактор |
| `document_template_placeholders.dart` | плейсхолдеры |
| `document_template_requisites_insert.dart` | вставка реквизитов |
| `editor/document_word_editor.dart` | Word-редактор |
| `editor/document_spreadsheet_editor.dart` | Excel-редактор |
| `editor/spreadsheet_*` | сетка, форматирование, коммит |
| `cubit/document_templates_cubit.dart` | состояние |
| `widgets/document_template_placeholder_picker.dart` | выбор плейсхолдера |

- Шаблон принадлежит области (`document_template_scope`): личный/компанийный.
- Плейсхолдеры подставляются из заказа, потолка, компании, реквизитов, клиента.
- Строки: «Владелец компании ещё не загрузил шаблоны документов», «Не удалось загрузить список шаблонов», «Обратиться к шаблонам».

## 6. Document Hub

`features/document_hub/*` — «хаб документов» заказа/компании:

| Файл | Роль |
|---|---|
| `document_hub_screen.dart` | список документов |
| `document_hub_cubit.dart` | состояние |
| `document_hub_opener.dart` | открытие по типу |
| `document_hub_ephemeral_editor_screen.dart` | временный редактор |
| `document_hub_route_args.dart`, `..._ephemeral_editor_route_args.dart` | аргументы |
| `models/document_hub_context.dart`, `document_hub_template_ref.dart` | контекст/ссылка на шаблон |
| `document_hub_actions_dialog.dart` | действия (создать, поделиться, удалить) |

Строки: «Документы», «Новый документ», «Схема контура потолка в документе» — в документ можно вставить чертёж.

## 7. Сервисы шаблонов и кэш

| Файл | Роль |
|---|---|
| `document_template_service.dart` | CRUD/жизненный цикл |
| `document_template_fill_service.dart` | подстановка данных |
| `document_template_content_resolver.dart` | выбор источника контента |
| `document_template_download_queue.dart` | очередь скачивания |
| `document_template_disk_cache.dart` | дисковый кэш |
| `app_document_template_cache_manager.dart` | кэш-менеджер |
| `document_template_session_cache.dart` | кэш сессии |
| `document_template_warmup_service.dart` | прогрев |
| `document_template_pdf_exporter.dart` / `..._pdf_isolate.dart` | PDF в изоляте |
| `document_template_isolate.dart` | тяжёлые операции в isolate |
| `document_storage_service.dart` | Storage (загрузка/скачивание) |
| `document_template_scope_key.dart` | ключ области |

PDF-экспорт вынесен в isolate, чтобы не блокировать UI на больших документах.

## 8. Ограничения

- Точный набор поддерживаемых OOXML-элементов не восстановлен.
- Неизвестно, где хранятся шаблоны (Firestore + Storage) и как устроены версии.
- Редакторы не запускались; поведение при сложных формулах/макросах не проверено.
- Строки «ИТОГОВЫЙ РАСЧЕТ» и «Смета от Easy Ceiling» указывают на генерацию финансовых документов, но их шаблоны не извлечены.
