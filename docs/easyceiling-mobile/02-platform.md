# 02. Платформа Android: сборка, оболочка, защита, экспорт

## 1. Состав APK

Приложение распространяется как **App Bundle со split-ами**:

| Файл | Размер | Содержимое |
|---|---|---|
| `base.apk` | 44 МБ | манифест, `classes.dex` (7,4 МБ), ресурсы `res/`, Flutter-assets, Firebase-регистраторы |
| `split_config.arm64_v8a.apk` | 82 МБ | `lib/arm64-v8a/*.so`: `libapp.so` (32 МБ), `libflutter.so` (12 МБ), ONNX, SQLite, ML Kit, Crashlytics |
| `split_config.ru.apk` | 25 КБ | локализованные ресурсы (ru) |
| `split_config.xhdpi.apk` | 170 КБ | плотности xhdpi |

`requiredSplitTypes="base__abi,base__density"` — без ABI- и density-split приложение не установится.

**Манифест:** `package=com.easyceiling.mobile.client`, `versionCode=44`, `versionName=3.4.0`, `minSdk=26`, `targetSdk=37`, `compileSdk=37`.

**Legacy-имя activity:** `com.example.ec_draw_client.MainActivity` — исторический пакет `ec_draw_client` (чертилка), сохранён ради совместимости.

## 2. Flutter-встраивание

- `flutterEmbedding = 2`, `EnableFlutterGPU = true` (метаданные манифеста).
- Движок: **Flutter 3.13.5 (stable)**, сборка `android_arm64`.
- Dart snapshot: unified profile, `_kDartSnapshotData` + `_kDartSnapshotText`, hash `0451907c2eaa8467e848c0067bfe8ed4`.
- Плагины регистрируются через `GeneratedPluginRegistrant` (в snapshot виден путь `.../dart_plugin_registrant.dart`).
- `MainActivity` — тонкая: edge-to-edge + один нативный метод экспорта (см. §5).

## 3. Нативные библиотеки

| Библиотека | Размер | Назначение (по имени/строкам) |
|---|---|---|
| `libapp.so` | 32 МБ | скомпилированный Dart-код приложения |
| `libflutter.so` | 12 МБ | движок Flutter |
| `libonnxruntime.so` | 32 МБ | ONNX Runtime для MIGAN (inpainting) |
| `libonnxruntime4j_jni.so` | 82 КБ | JNI-мост ONNX |
| `libsqlite3.so` | 1,7 МБ | SQLite для Drift |
| `libbarhopper_v3.so` | 4,8 МБ | ML Kit Barcode (QR) |
| `libimage_processing_util_jni.so` | 32 КБ | ML Kit image utils |
| `libcrashlytics*.so` | ~1 МБ | Firebase Crashlytics NDK |
| `libdartjni.so` | 129 КБ | Dart JNI (интеграция с Java/Kotlin) |
| `libdatastore_shared_counter.so` | 7 КБ | DataStore (служебное) |

Наличие ONNX и ML Kit подтверждает: «волшебный ластик» считается **на устройстве**, а QR-коды (производство, приглашения) сканируются локально.

## 4. Разрешения и компоненты

**Разрешения (22):** интернет, сеть, Bluetooth (классический + `BLUETOOTH_SCAN/CONNECT`), геолокация (fine/coarse, maxSdk 30 для BT), микрофон, уведомления, `RECEIVE_BOOT_COMPLETED`, вибрация, точные будильники, wake lock, камера, запись внешнего хранилища (maxSdk 29), биометрия (разрешение; сценарий не подтверждён), FCM, Play licensing.

За этим стоят: BLE-рулетки, голосовые сообщения в чатах, фото/камера, напоминания по расписанию, биометрическая разблокировка (строка `USE_BIOMETRIC`).

**Ключевые компоненты манифеста:**

| Компонент | Роль |
|---|---|
| `com.pairip.application.Application` | обёртка Google Play PairIP; в `attachBaseContext` вызывает `LicenseClient.checkLicense()` |
| `com.example.ec_draw_client.MainActivity` | FlutterActivity; edge-to-edge + экспорт файлов |
| `com.pairip.licensecheck.LicenseActivity` | экран проверки лицензии |
| `FlutterFirebaseMessagingService` + `...BackgroundService` | push, канал по умолчанию `order_reminders` |
| `ScheduledNotificationReceiver` / `...BootReceiver` | локальные напоминания и их восстановление после перезагрузки |
| `UCropActivity`, `CmUCropActivity` | кроп фото (UCrop и image_cropper) |
| `FlutterFirebaseMessagingInitProvider`, `FirebaseInitProvider` | автоинициализация Firebase |
| `ImagePickerFileProvider`, `PrintFileProvider`, `ShareFileProvider`, `FileProvider` (open_filex) | раздача файлов другим приложениям |
| `WebViewActivity` (url_launcher) | открытие внешних ссылок |
| `androidx.credentials` / `SignInHubActivity` | Google Sign-In / Credential Manager |
| `MlKitInitProvider`, `MetadataHolderService` | ML Kit |
| `ai.onnxruntime.TelemetryInitializer` | телеметрия ONNX Runtime |

## 5. Нативный мост: экспорт файлов

В `classes.dex` найдена строка канала **`easyceiling/device_export`** и путь **`Download/EasyCeiling`**. Декомпилированный `MainActivity.l(String path, String displayName, String mime)`:

- проверяет, что файл существует;
- sanitize имени (`\\` и `/` → `_`);
- **API ≥ 29**: `MediaStore.Downloads` + `relative_path=Download/EasyCeiling`, `is_pending=1 → 0`;
- **API < 29**: прямая запись в `Environment.DIRECTORY_DOWNLOADS/EasyCeiling`, при коллизии — суффикс `_2`, `_3`…;
- возвращает `boolean` в Dart.

Это объясняет пользовательский сценарий «сохранить PDF/DXF/фото в Загрузки» без SAF-диалога.

```java
// фактический декомпилированный фрагмент (см. src/android/MainActivity.java)
values.put("relative_path", "Download/EasyCeiling");
values.put("is_pending", 1);
Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
```

## 6. Защита и обфускация

| Механизм | Наблюдение |
|---|---|
| Google Play PairIP | `com.pairip.application.Application`, `LicenseActivity`, `LicenseClient.checkLicense` в `attachBaseContext` |
| R8/ProGuard | 8 970 классов, почти все имена — `defpackage.a`, `defpackage.m71`; читаемых entry points мало |
| R8 для Flutter-плагинов | Java-классы плагинов также переименованы, но их `ComponentRegistrar`-имена в манифесте сохранены |
| Dart | **не обфусцирован**: сохранены `package:easyceiling_draw_client/...`, имена классов и приватных методов с `@libraryId` |
| Подпись | не проверялась; `com.android.vending.CHECK_LICENSE` присутствует |

Важно: PairIP — это лицензионная проверка Google Play, а **не** шифрование Dart-кода. Имена и строки Dart доступны статически.

## 7. Ограничения

- Java-декомпиляция показывает только reachable-классы; R8-имена не восстановлены.
- `signature_verification` в отчёте REA — `not_performed`.
- Нативное поведение (лицензия, ML Kit, ONNX) не наблюдалось в runtime.
- Плотности/локали анализировались только по наличию split-ов, не по содержимому.
