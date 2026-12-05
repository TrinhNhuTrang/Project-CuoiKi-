# Việt Hành

Ứng dụng Android quản lý địa điểm du lịch, yêu thích, đánh giá và lịch trình. App lưu dữ liệu cục bộ bằng Room. Firebase xử lý tài khoản và hồ sơ. Spring Boot phục vụ danh mục, sao lưu và trợ lý AI.

## Tìm tệp trong project

| Cần tìm | Vị trí |
| --- | --- |
| Màn hình Android | [`app/src/main/java/com/example/projectcuoikiltdd/activity/`](app/src/main/java/com/example/projectcuoikiltdd/activity/) |
| Giao diện XML, chữ và hình ảnh | [`app/src/main/res/`](app/src/main/res/) |
| Room, DAO và các lớp dữ liệu | [`app/src/main/java/com/example/projectcuoikiltdd/data/`](app/src/main/java/com/example/projectcuoikiltdd/data/) |
| API Spring Boot | [`app/backend/`](app/backend/) |
| Firebase | `app/google-services.json` và [`firestore.rules`](firestore.rules) |
| Kiểm thử | [`app/src/androidTest/`](app/src/androidTest/), [`app/src/firebaseAndroidTest/`](app/src/firebaseAndroidTest/) và [`app/backend/src/test/`](app/backend/src/test/) |
| Tài liệu | [`docs/`](docs/) |

Trong Android Studio, mở hộp chọn **Project** đầu cột bên trái và chọn **Việt Hành** để xem mã nguồn, tài liệu và tệp cấu hình thường dùng. Chọn **Project** để xem cả các thư mục Gradle và tệp sinh ra khi build.

## Chạy và kiểm tra

- Android. Mở thư mục gốc trong Android Studio, chọn cấu hình `app` và bấm **Run**.
- Spring Boot. Chạy [`start-backend.bat`](start-backend.bat) và xem [hướng dẫn backend](app/backend/README.md). Máy ảo Android kết nối qua `10.0.2.2:8080`.
- Firebase. Xem mục [Firebase trên Android](docs/FEATURES_COMPLETION.md#firebase-trên-android) để thiết lập Authentication và Firestore.
- Database trên máy ảo. Trong Android Studio, mở **View → Tool Windows → App Inspection → Database Inspector**, chọn tiến trình `com.example.projectcuoikiltdd` rồi mở `dulich_db.db`.
- Trợ lý AI. Xem [đặc tả AI Agent](docs/AI_AGENT.md).
