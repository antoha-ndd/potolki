# 12. Magic Eraser: удаление объектов на фото (MIGAN)

**Файлы:** `features/magic_eraser/*` — 11 файлов: `data` (4), `presentation` (7). Ресурс: `assets/models/migan_pipeline_v2.onnx` (**28 МБ**).

## 1. Что делает

«Волшебный ластик»: пользователь закрашивает кистью объект на фото (трубу, провод, мебель), приложение **локально** достраивает фон нейросетью MIGAN и сохраняет результат.

Наблюдаемые строки: «Волшебный ластик недоступен на этом устройстве», «Выберите "Кисть" и обведите область. "Перемещение" — для масштаба», «Сохранить результат».

## 2. Состав

| Файл | Роль |
|---|---|
| `data/migan_inpaint_service.dart` | инференс ONNX (вход: фото + маска) |
| `data/migan_model_store.dart` | подготовка/хранение модели (из asset), проверка версии |
| `data/migan_native_crash_guard.dart` | защита от падения нативного ONNX |
| `data/migan_working_image.dart` | рабочее изображение/маска |
| `presentation/magic_eraser_screen.dart` | экран |
| `presentation/widgets/magic_eraser_brush_canvas.dart` | кисть/маска |
| `presentation/widgets/magic_eraser_controls.dart` | размер кисти, отмена, запуск |
| `presentation/widgets/magic_eraser_free_viewport.dart` | пан/зум |
| `presentation/magic_eraser_save_result.dart` | сохранение в галерею/заказ |
| `presentation/magic_eraser_save_choice_sheet.dart` | выбор «куда сохранить» |
| `presentation/magic_eraser_navigation.dart` | навигация |

## 3. Модель

- Файл: `migan_pipeline_v2.onnx` (28 079 181 Б).
- Происхождение (строка в snapshot): `https://huggingface.co/andraniksargsyan/migan/resolve/1538c135034b8cfe7a8472f34d09c8a5a45b17a7/migan_pipeline_v2.onnx`.
- MIGAN — inpainting-модель (генеративное заполнение маски).
- Исполнение: ONNX Runtime (`libonnxruntime.so` 32 МБ + JNI-мост), т.е. **на устройстве**, без отправки фото на сервер.

## 4. Почему crash guard

Нативный ONNX может падать на отдельных устройствах/моделях. `migan_native_crash_guard.dart` — обёртка, которая:
- проверяет доступность/поддержку;
- изолирует вызов, чтобы не уронить UI;
- показывает «недоступен на этом устройстве», если инициализация не удалась.

**Вывод:** функция сознательно сделана «best-effort»: на слабых планшетах она отключается, а не ломает приложение.

## 5. Связь с другими модулями

- Источник фото — камера/галерея или фото потолка из заказа (`CeilingPhotoModel`).
- Результат можно сохранить в заказ (через медиа-сервисы) или в устройство (экспорт).
- Не путать с **DeepCeiling** (серверное распознавание чертежа) и **AI Imagine** (серверная визуализация): здесь — только локальный inpainting.

## 6. Ограничения

- Размер входа/выхода, тайлы и параметры инференса не восстановлены.
- Неизвестно, используется ли GPU/NNAPI или CPU.
- Качество и скорость не измерялись.
- `migan_model_store` может как распаковывать asset, так и догружать модель — точный механизм не доказан.
