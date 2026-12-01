# 07. Редактор чертежа (`new_drawing`)

**Файлы:** `features/new_drawing/*` — **180** файлов: `ui` (92), `services` (36), `models` (32), `blocs` (12), `data` (3), `room3d` (5). Плюс `core/services/ceiling_*`, `core/models/ceiling_model.dart`, `geometry`-сервисы.

Это ядро продукта: построение контура потолка по размерам, расстановка светильников и узлов, швы/раскрой, слои, 3D-превью и передача в смету/печать.

## 1. Состояние и рендеринг

| Файл | Роль |
|---|---|
| `blocs/drawing_bloc.dart` / `drawing_event.dart` / `drawing_state.dart` | состояние чертежа (точки, стороны, инструмент, выделение) |
| `blocs/live_view_transform.dart` | пан/зум «живого» вида |
| `ui/widgets/drawing_workspace.dart` | рабочая область: холст + панели |
| `ui/widgets/drawing_canvas.dart` | холст |
| `ui/widgets/drawing_gesture_layer.dart` | жесты: 1 палец — рисование, 2 — масштаб/сдвиг |
| `ui/styles/drawing_renderer.dart` | отрисовка контура, размеров, точек |
| `ui/styles/drawing_paint_styles.dart`, `drawing_text_styles.dart`, `dashed_path_helper.dart` | стили линий/текста, пунктир |
| `ui/widgets/drawing_magnifier.dart` | лупа для точного попадания |
| `ui/widgets/drawing_overlay_*` | оверлеи (слои, размеры) |
| `ui/widgets/drawing_route_overlay.dart` | подсветка маршрута/обхода |
| `ui/widgets/virtual_keyboard.dart` + `core/widgets/keyboard/app_keyboard.dart` | цифровая клавиатура ввода размеров |

Наблюдаемая строка: «1 палец — рисование, 2 — масштаб» (и переводы). Жесты и лупа — ключ к работе на планшете «в перчатках».

## 2. Модель чертежа

| Модель | Смысл |
|---|---|
| `drawing_data.dart` | корень: точки, стороны, углы, диагонали, настройки |
| `drawing_point.dart`, `float_point.dart` | вершина контура |
| `drawing_line.dart` | сторона/диагональ/размерная линия |
| `drawing_polygon.dart` | контур/полигон |
| `drawing_enums.dart` | типы инструментов/режимов |
| `drawing_fixture.dart`, `drawing_fixture_type.dart`, `drawing_fixture_style.dart` | светильники/узлы: тип, стиль, привязка |
| `drawing_layer_visibility.dart`, `drawing_layer_interaction.dart` | слои: видимость и интерактивность |
| `seam_settings.dart` | швы: направление, отступы, привязки |
| `additional_form.dart`, `additional_form_catalog.dart` | дополнительные формы (арки, вырезы, уровень) |
| `ceiling_measurement_type.dart` | тип замера (по полу/по потолку и т.п.) |

## 3. Ввод геометрии: 5 режимов

Панели ввода (`ui/widgets/`):

| Панель | Что вводит |
|---|---|
| `enter_sides_panel.dart` | только стороны |
| `enter_angles_panel.dart` | только углы |
| `enter_diagonals_panel.dart` | диагонали |
| `enter_sides_and_angles_panel.dart` | стороны + углы |
| `enter_sides_and_diagonals_panel.dart` | стороны + диагонали |

Плюс `step_by_step_panel.dart` (пошаговый мастер) и `build_assistant_panel.dart` (подсказки, чего не хватает).

Наблюдаемые строки:

- «Введите минимум 3 стороны (сейчас: `{n}`)»;
- «Введено сторон: `{n}`»;
- «Введите угол (1-359)», «Выбрать угол», «Внутренний прямой угол»;
- «Введите диагональ», «`{name}` — диагональ угла»;
- «Вдоль стороны от точки», «Вдоль стороны (0 — от самой точки)»;
- «Выбранная точка или сторона не найдена на контуре».

**Вывод:** это не «свободное рисование», а параметрический ввод: замерщик вводит то, что реально снял (стороны/углы/диагонали), а приложение достраивает контур и подсвечивает противоречия. Прямое попадание в боль из исследования проекта.

## 4. Геометрия

| Сервис | Роль |
|---|---|
| `services/geometry_service.dart` | расчёты: длины, углы, пересечения, площади |
| `services/polygon_build_service.dart` | сборка полигона по введённым размерам |
| `services/algo_build_service.dart` | алгоритм достройки/замыкания контура |
| `services/drawing_coordinate_service.dart` | координаты, привязки, преобразования |
| `services/math_utils.dart` | математика |
| `services/drawing_layout_lerp.dart` | интерполяция раскладки |
| `services/drawing_overlay_compact.dart` | компактные оверлеи |

Смежные: `core/services/ceiling_drawing_seam_patch.dart` (патч швов), `ceiling_drawing_preserve_plan.dart` (сохранение чертежа при синке).

## 5. Инструменты («дополнительные формы»)

36 PNG-иконок в `assets/fast_operations/` + `assets/images/`: `btnAdditionalForm*`, `btnDrawingAngle90`, `info*`. Наблюдаемые инструменты:

| Инструмент | Назначение (по имени/строке) |
|---|---|
| `AddPoint` / `DeletePoint` / `Move` | добавить/удалить/переместить точку |
| `Rect`, `RectIn` | прямоугольник / прямоугольник по углу |
| `Polygon` | многоугольник |
| `Arc`, `ArcInLine`, `ArcInLineByLength` | дуга, дуга в линии, дуга по длине |
| `CutCircle`, `CutEllipse`, `CutPoint`, `CutRect` | вырезы: круг, эллипс, точка, прямоугольник |
| `AntiLinza` | «антилинза» (внутренняя кривая/линза) |
| `APlusB` | размер A+B |
| `EuroKraab` | еврокраб (узел крепления) |
| `Razrez` | разрез |
| `SetUroven` | уровень/полка |
| `RoundPoint` | скругление точки/угла |
| `Angle90` | прямой угол |

Строки подтверждают: «Вырез круг», «Вырез эллипс», «Вырез прям-к», «Вырез в точке», «Скругление угла», «Дуга», «Многоугольник», «Прямоугольник по углу», «Разрез без объекта», «Тип разреза», «Периметр вырезов», «Площадь вырезов для производителя».

## 6. Светильники и узлы (fixtures)

| Сервис/модель | Роль |
|---|---|
| `drawing_fixture_catalog_panel.dart` | каталог светильников |
| `fixture_placement_service.dart` | постановка на план |
| `fixture_dimension_service.dart`, `fixture_dimension_input_sheet.dart` | размеры/привязки |
| `fixture_host_edge_map.dart`, `fixture_host_rebind_service.dart` | привязка к стороне/точке, перепривязка |
| `fixture_bound_quantity_resolver.dart` | количество, привязанное к объекту |
| `fixture_estimate_reconciler.dart` | сверка сметы при изменении светильников |
| `fixture_product_templates_service.dart` | шаблоны товаров |
| `fixture_trim_layout_service.dart`, `fixture_trim_*_sheet.dart` | раскладка/вставка/вырез под светильник |
| `track_light_layout_service.dart` | раскладка трековых светильников |
| `fixture_wall_placement_scope_sheet.dart` | область установки у стены |

Строки: «Светильники и их расположение», «Применить это расстояние между всеми светильниками на линии», «`{name}` привязан к `{count}` объектам (`{fixtureQty}` `{unit}`)…».

## 7. Швы и раскрой

| Файл | Роль |
|---|---|
| `services/seam_service.dart` | расчёт швов |
| `models/seam_settings.dart` | настройки шва |
| `ui/widgets/seam_bottom_panel.dart` | нижняя панель швов |
| `ui/widgets/common/drawing_carousel_slider_sync.dart` | карусели сторон/диагоналей |
| `SeamPerimeterSideCarousel`, `SeamDiagonalCarousel` | выбор стороны/диагонали для шва |

Строки: «Усадка X», «Усадка Y», «Усадка X (%)», «Ширина полотна», «Привязка `{name} — {color}` будет удалена, а усадки сброшены…», «Площадь полотна для производителя».

**Вывод:** шов задаётся относительно стороны/диагонали/точки с отступами; усадка — раздельно по X/Y. Это соответствует данным исследования о раскрое EasyCeiling.

## 8. Слои и подсказки

- Слои: `drawing_layer_visibility_panel.dart`, `drawing_layer_visibility_toolbar.dart`, `drawing_layer_dimming.dart` — включение/затемнение слоёв (контур, размеры, светильники, швы).
- Подсказки: `hint_badge_*` — бейджи с фото/текстом на плане; `hint_badge_layout_service`, `hint_badge_photo_service`, `hint_badge_image_cache`, `hint_badge_photo_grid`.
- «Подсказка» — это объект чертежа с фотографией (например, «труба за карнизом»), что закрывает боль «забыл сфотографировать узел».

## 9. 3D-превью комнаты

| Файл | Роль |
|---|---|
| `room3d/room_plan.dart` | план комнаты |
| `room3d/room_build.dart` | сборка сцены |
| `room3d/room_finish.dart` | отделка/материалы |
| `room3d/room_preview_screen.dart` | экран 3D |
| `room3d/room_preview_notice.dart` | подсказки/ограничения |

Ресурсы: `assets/room3d/day_sky_2k.hdr`, `evening_sky_2k.hdr`, пакет `flutter_scene`, `EnableFlutterGPU=true`. Строки: «Выберите стиль потолка — нейросеть применит его к вашей комнате» (связка с AI).

## 10. Связка со сметой и печатью

- `blocs/estimate_bloc.dart`, `estimate_event.dart`, `estimate_state.dart` — смета прямо в редакторе.
- `ui/widgets/estimate_tab.dart`, `estimate_edit_sheets.dart`, `estimate_tab` — вкладка сметы.
- `blocs/ceiling_print_form/ceiling_print_form_cubit.dart` + `services/ceiling_print_form/*` — печатная форма потолка.
- `services/estimate_pdf/*`, `ui/estimate_pdf/*` — PDF сметы.
- Детали — [08-estimates-print.md](08-estimates-print.md).

## 11. Лазерная рулетка в черчении

- `ui/widgets/common/laser_measurement_listener.dart` — приём измерения в поле ввода.
- `blocs/laser_ruler_bloc.dart`, `ui/widgets/laser_device_select_sheet.dart`.
- Детали — [17-laser.md](17-laser.md).

## 12. Ключевые наблюдаемые имена

`DrawingBloc`, `DrawingState`, `DrawingEvent`, `DrawingRenderLayer`, `DrawingOverlayLayer`, `DrawingGestureLayer`, `GeometryService`, `PolygonBuildService`, `SeamService`, `FixturePlacementService`, `TrackLightLayoutService`, `DrawingCoordinateService`, `CeilingBuildScreen`, `DrawingWorkspace`, `BuildAssistantPanel`, `VirtualKeyboard`, `DrawingMagnifier`, `CeilingPrintFormCubit`.

## 13. Ограничения

- Алгоритмы достройки контура и проверки диагоналей не восстановлены (нет тел функций); известны только названия и UI-подсказки.
- Точный набор enum инструментов и их поведение не доказаны.
- 3D-сцена и шейдеры не запускались.
- Связь «инструмент → поле модели» предполагается по именам.
