# Launcher Nhẹ (LiteLauncher)

Launcher Android thuần Java, không dùng thư viện ngoài (không AndroidX), minSdk 16 (Android 4.1) → targetSdk 34 (Android 14+).

## Build
1. Cài Android Studio (JDK 17), chọn *Open* thư mục này, đợi Gradle sync.
2. Chạy thử: nút Run, hoặc `gradlew assembleDebug`.
3. Bản release nhỏ gọn (đã bật R8 + shrinkResources): ký APK rồi `gradlew assembleRelease`.
4. Cài xong, bấm nút Home → chọn "Launcher Nhẹ" → "Luôn dùng".

## Cấu trúc
- `LauncherActivity` – giao diện Home (đồng hồ, điều khiển nhạc, dock, App drawer, hộp chọn thư mục)
- `DockView` – dock 1 hàng, lướt ngang, giữ lâu + kéo thả để sắp xếp (lưu vào SharedPreferences)
- `Player` / `Keeper` – trình phát nhạc (MediaPlayer) + service foreground để phát nền
- `Ico` – icon tự vẽ bằng Canvas (không cần file ảnh)
- `Apps` – đọc danh sách ứng dụng đã cài
