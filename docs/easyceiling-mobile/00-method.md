# 00. Методика: как извлекали и что это доказывает

## 1. Постановка

Цель — «вытащить исходные коды EasyCeiling и описать каждый модуль». EasyCeiling Mobile — **Flutter-приложение**, поэтому задача распадается на три разных слоя:

1. **Java/Kotlin-оболочка** (Android entry points, плагины, защита) — восстанавливается декомпилятором в читаемый Java.
2. **Dart-код** — в release-сборке скомпилирован AOT в `libapp.so`; текста исходников там нет, но сохраняются имена, пути файлов, строки и структура.
3. **Ресурсы и конфигурация** — APK/ассеты, манифест, нативные библиотеки, модели.

Отчёт честно разделяет **наблюдения**, **выводы** и **неизвестное**.

## 2. Снятие артефактов

```bash
# планшет подключён по USB, adb из ~/platform-tools
adb devices -l
# 2DKNU19516100432  device  product:BAH2-W19RU model:BAH2_W19

adb shell pm path com.easyceiling.mobile.client
# base.apk + split_config.arm64_v8a.apk + split_config.ru.apk + split_config.xhdpi.apk

adb pull .../base.apk
adb pull .../split_config.arm64_v8a.apk
```

Пакет: `com.easyceiling.mobile.client`, версия **3.4.0 (44)**, установлен из Google Play 2026-11-28. Split-APK обязательны: код приложения лежит в `split_config.arm64_v8a.apk` (`lib/arm64-v8a/libapp.so`), а манифест и ресурсы — в `base.apk`.

Хэши и размеры зафиксированы в [`README.md`](README.md#1-паспорт-артефакта).

## 3. Инструменты REA (6.10.1)

| Шаг | Команда | Что дала |
|---|---|---|
| Идентификация Flutter | `rea identify-flutter-build apk/split_config.arm64_v8a.apk --format json` | `flutter_detected: true`, snapshot hash `0451907c2eaa8467e848c0067bfe8ed4`, build id движка, версия тулчейна |
| AOT-снимок | `rea inspect-dart-aot apk/split_config.arm64_v8a.apk --abi arm64-v8a --format json` | секции `_kDartSnapshotData` / `_kDartSnapshotText`, string pool: 500 package-URI (лимит), 2000 class-like токенов (лимит) |
| Манифест и пакет | `rea inspect-android-package apk/base.apk` | package/version/SDK, 21 permission, компоненты, 8 970 классов, 6 390 ресурсов |
| Инвентарь классов | `rea search-android-classes apk/base.apk ""` | полный список DEX-классов (R8-имена `defpackage.*`) |
| Декомпиляция | `rea inspect-android-class` / `inspect-android-method` | исходный Java для `MainActivity` и PairIP `Application` |

Зафиксированные Evidence ID (REA, локальный ledger):

| Операция | Evidence ID |
|---|---|
| `identify_flutter_build` (split APK) | `ev_a8fc555a753d9464d6b9650b7ed5193ffa27826b9d515cfe053cda3590027219` |
| `inspect_dart_aot` | `ev_ac56b0691cbeda5adaac37197eb16da9f33fae2ec06434ffb0d470531995e367` |
| `inspect_android_package` | `ev_4ea2c64c6ed37b3ab46315541dabd0808536a0fefbe7e9e860577c60d0874867` |
| `inspect_android_class` (MainActivity) | `ev_f9ee88024141b1fbbbe98cb9fabac3a55ebe101e609e6939f5579f8664e7b77a` |

**Важная деталь:** установленный REA 6.7.0 не понимал новый формат символов (`_kDartSnapshotText` вместо `_kDartSnapshotVmData`) и падал с `unsupported_target`. После `rea update` до **6.10.1** `inspect-dart-aot` отработал успешно. Это зафиксировано как ограничение инструмента, а не приложения.

REA отдаёт string pool **с лимитами** (500 URI, 2000 токенов). Чтобы не потерять данные, полный пул строк дополнительно извлечён из `libapp.so` (`strings -n 4`), а кириллица — сканированием UTF-16LE (Dart хранит двухбайтовые строки в LE). Поэтому в отчёте цифры больше, чем в ответе REA: **1001** Dart-файл, **15 402** mangled-символа, **166 491** ASCII-строка, **16 689** кириллических UI-строк.

## 4. Почему нельзя получить дословные `.dart`

- В APK нет `kernel_blob.bin` (это признак debug/JIT-сборки); есть только AOT `libapp.so`.
- Dart AOT не хранит тела функций в виде исходника: только машинный код, таблицы объектов и строки.
- Имена **не обфусцированы** (видны `package:easyceiling_draw_client/...`, `DrawingBloc`, `_SeamCarouselState@...`), но это именно имена, а не код.
- Java-слой обфусцирован R8: 8 970 классов, почти все — `defpackage.a*`; читаемые entry points — только те, что держит Android/Flutter (манифест).

Следующий возможный шаг для получения псевдокода Dart — внешний декомпилятор AOT (например, blutter) с подобранной версией Dart SDK; в этой работе он **не применялся** (нет локального SDK, ограничение диска, риск несовпадения версии). Это честно вынесено в «неизвестное».

### Если нужен псевдокод Dart (не входит в эту работу)

Теоретический путь — внешний декомпилятор Dart AOT (например, blutter): он парсит snapshot, восстанавливает классы/функции и печатает ассемблер/псевдокод. Для этого нужен Dart SDK, точно совпадающий с движком (здесь Flutter 3.13.5), и 1–2 ГБ диска. В текущей работе шаг **не выполнялся**: на машине не было Dart/Flutter SDK, диск был заполнен на 100 %, а несовпадение версии SDK даёт невалидный разбор. Поэтому отчёт ограничен именами, структурой, строками и Java-оболочкой.

## 5. Уровни доказательности

| Уровень | Примеры в отчёте |
|---|---|
| **Наблюдение** (артефакт) | пути 1001 `.dart`-файла; строки `easyceiling/device_export`, `Download/EasyCeiling`; SQL `CREATE TABLE pending_firestore_writes...`; эндпоинты `https://api.deepceiling.ru`; 36 иконок инструментов; `minSdk 26`, `targetSdk 37` |
| **Вывод** (интерпретация) | «модуль `new_drawing` — редактор чертежа»; «`synced_documents` — локальное зеркало Firestore»; «DeepCeiling — распознавание эскиза по фото» |
| **Неизвестное** | тела Dart-функций; точные бизнес-правила статусов; содержимое Firestore-коллекций; поведение при сбоях; криптография/токены |

В каждом модульном документе есть раздел «Ограничения», где перечислено, что именно не доказано.

## 6. Воспроизведение

```bash
export PATH=$PATH:$HOME/platform-tools
cd re/easyceiling

# 1) снять APK
adb pull /data/app/com.easyceiling.mobile.client-*/base.apk apk/base.apk
adb pull /data/app/com.easyceiling.mobile.client-*/split_config.arm64_v8a.apk apk/split.apk

# 2) идентификация и AOT
rea identify-flutter-build apk/split.apk --format json
rea inspect-dart-aot apk/split.apk --abi arm64-v8a --format json

# 3) манифест и Java
rea inspect-android-package apk/base.apk --format json
rea search-android-classes apk/base.apk "" --format json
rea inspect-android-class apk/base.apk "com.example.ec_draw_client.MainActivity" --format json

# 4) строки (полный пул, без лимитов REA)
unzip -p apk/split.apk lib/arm64-v8a/libapp.so > libapp.so
strings -n 4 libapp.so > strings-ascii.txt
```

Артефакты и их происхождение: [`re/easyceiling/README.md`](../../re/easyceiling/README.md).

## 7. Ограничения отчёта

1. **Нет runtime-наблюдения.** Приложение не запускалось, трафик не перехватывался, поведение не проверялось на устройстве.
2. **Нет проверки подписи APK** (`signature_verification: not_performed`).
3. **Split-APK** анализировались по отдельности; слияние ресурсов не выполнялось.
4. **Java-слой обфусцирован**: имена `defpackage.*` не восстанавливались.
5. **Строки могут быть обрезаны** сканером (`strings`) на непечатных байтах; цифры — нижняя оценка.
6. **Даты и версии** — из манифеста/движка; дата сборки Flutter (29.09.2026) выглядит будущей относительно момента анализа — это наблюдение артефакта, не ошибка.
