# Приложение C. Ресурсы приложения

## 1. Инструменты черчения (`assets/fast_operations/`, 36 PNG × 3 плотности)

| Иконка | Инструмент |
|---|---|
| `btnAdditionalFormAddPoint` | добавить точку |
| `btnAdditionalFormDeletePoint` | удалить точку |
| `btnAdditionalFormMove` | переместить |
| `btnAdditionalFormRect` | прямоугольник |
| `btnAdditionalFormPolygon` | многоугольник |
| `btnAdditionalFormArc` | дуга |
| `btnAdditionalFormAPlusB` | размер A+B |
| `btnAdditionalFormAntiLinza` | антилинза |
| `btnAdditionalFormEuroKraab` | еврокраб |
| `btnAdditionalFormRazrez` | разрез |
| `btnAdditionalFormSetUroven` | уровень/полка |
| `btnAdditionalFormRoundPoint` | скругление |
| `btnAdditionalFormCutCircle` / `CutEllipse` / `CutPoint` / `CutRect` | вырезы |
| `btnDrawingAngle90` | прямой угол |

Плюс `info*.png` — подсказки к каждому инструменту (включая `infoArcInLineByLength`, `infoCircleCutTypeMarginFirst/Second`).

## 2. Изображения (`assets/images/`, 64 файла)

- `app_icon.png` — иконка приложения.
- `ai_auth_examples/example_01…` — примеры визуализаций на экране входа AI (маркиза).
- `max-messenger-sign-logo.png` — логотип MAX (поддержка/мессенджер).
- `free-icon-round-16166102.png` — служебная иконка.
- `btnAdditionalForm*` / `info*` — дубли инструментов в 2x/3x.

## 3. Модели и 3D

| Файл | Размер | Назначение |
|---|---|---|
| `assets/models/migan_pipeline_v2.onnx` | 28 079 181 B | MIGAN inpainting для «волшебного ластика» |
| `assets/room3d/day_sky_2k.hdr` | 2 787 516 B | дневное HDR-небо для 3D-превью |
| `assets/room3d/evening_sky_2k.hdr` | 2 823 532 B | вечернее HDR-небо |
| `assets/debug/dogovor_podryada.docx` | 32 406 B | отладочный шаблон договора подряда |

## 4. Шрифты и шейдеры

- `fonts/MaterialIcons-Regular.otf` — единственный шрифт (иконки); кастомного текстового шрифта нет.
- `shaders/ink_sparkle.frag` — эффект Material.
- `shaders/stretch_effect.frag` — кастомный эффект (вероятно, «натяжение» полотна).
- `packages/material_ui/shaders/ink_sparkle.frag` — копия.

## 5. Пакеты ассетов

| Пакет | Содержимое |
|---|---|
| `packages/flutter_scene/` | шейдеры и материалы для 3D (`material.physical`, `smaa`, `dfg`, `ltc`) |
| `packages/countrify/` | гео-данные стран/регионов и флаги (выбор страны) |
| `packages/material_ui/` | шейдер Material |
| `AssetManifest.bin` | 630 981 B — манифест всех ассетов |
| `NOTICES.Z` | 135 267 B — лицензии 164 pub-пакетов |
| `FontManifest.json`, `NativeAssetsManifest.json` | манифесты шрифтов и нативных ассетов (SQLite FFI) |

## 6. Нативные библиотеки

См. таблицу в [02-platform.md](../02-platform.md#3-нативные-библиотеки).

## 7. Чего нет

- Нет `kernel_blob.bin` (значит, сборка release AOT, не debug).
- Нет `.dart`-исходников и `.arb`-файлов локализации — строки вкомпилированы.
- Нет пользовательских шрифтов бренда.
- Нет конфигурационных JSON/ENV: адреса API зашиты в код.
