# Việt Hành Backend

Backend chính của ứng dụng Việt Hành nằm tại `app/backend` và dùng Java 21, Maven, Spring Boot, Spring JDBC và H2 dạng file. Máy chủ phục vụ danh mục địa điểm, tài khoản, sao lưu cá nhân và AI Agent. Dữ liệu địa điểm mẫu được nạp từ `src/main/resources/data.sql`.

Xem thêm [cấu trúc project](../../README.md), [hướng dẫn chức năng](../../docs/FEATURES_COMPLETION.md) và [đặc tả AI Agent](../../docs/AI_AGENT.md).

## Bản sửa lỗi ngày 29/11/2026

Android dùng Room với cơ sở dữ liệu `dulich_db.db` trên thiết bị để lưu tài khoản, địa điểm, lịch trình, yêu thích và đánh giá. Schema hiện tại là phiên bản 8, có migration từ các phiên bản 1–7.

Đã nối lại màn hình chat và bản nháp AI với DAO/Repository/ViewModel, thêm các Activity vào manifest và khôi phục nút trợ lý. Chat gợi ý đủ từng ngày trước nút Tạo; chọn ngày khởi hành dùng lại đúng gợi ý. Lưu bản nháp chạy trên luồng nền, theo tài khoản hiện tại và không tạo trùng khi gửi lại. Chuyến thủ công vẫn lưu khi tắt AI.

Đăng nhập đọc bảng NguoiDung, báo lỗi bằng hộp thông báo và dòng lỗi; đăng ký kiểm tra email trùng trong giao dịch. Đăng xuất xóa phiên cùng lịch sử màn hình tài khoản; khách dùng ID 0. Đánh giá dùng tài khoản thực. Nút tim và danh sách Yêu thích đã nối Room, không thêm trùng; bộ lọc địa điểm giữ lựa chọn và hỗ trợ tiếng Việt không dấu. Ảnh cũ được ánh xạ sang các tài nguyên mới mà không sửa dữ liệu của người dùng.

Gradle daemon dùng JDK 21 đầy đủ. Gemini key được backend đọc từ `secrets.properties` cùng key Maps, bị loại khỏi BuildConfig Android. Backend dùng mô hình `gemini-3.5-flash-lite`; không gửi key Gemini trong ứng dụng.

Kết quả xác minh: 33 kiểm thử backend đạt; 29 tình huống Android đạt sau khi sửa và chạy lại các phần liên quan; unit test và build debug thành công, Lint không có lỗi chặn build (còn cảnh báo giao diện). Đã gọi Gemini thật với dữ liệu Room: lịch trình Ninh Bình trả Tràng An, source ROOM. Đối chiếu sáu bảng trước/sau migration 3→5 xác nhận toàn bộ bản ghi cũ không thay đổi: 5 người dùng gồm khách, 4 danh mục, 8 địa điểm và 2 đánh giá. Báo cáo tổng hợp nằm tại `app/build/inspection/project-validation.json`. APK mặc định được cài lại sau bản dành riêng cho kiểm thử cổng 18081.

## Chạy backend

Từ thư mục gốc dự án, chạy `start-backend.bat` để xem log trong cửa sổ hiện tại hoặc `RUN_AI.cmd` để chạy nền. Cả hai dùng cùng project Maven, database và mặc định lắng nghe cổng `8080`. Danh mục, tài khoản và sao lưu chạy được khi chưa có khóa Gemini. Để dùng chat AI, điền `GEMINI_API_KEY` vào `secrets.properties` ở gốc dự án.

Máy ảo Android 17/API 37 cần cấp quyền mạng cục bộ khi ứng dụng hỏi để kết nối `10.0.2.2:8080`. Bản debug khai báo `ACCESS_LOCAL_NETWORK`; app kiểm tra và xin quyền trước khi gửi chat. Quyền này chỉ khai báo trong bản debug; bản release cần cấu hình backend HTTPS công khai. Tài liệu: https://developer.android.com/privacy-and-security/local-network-permission.

Backend mặc định lắng nghe trên `127.0.0.1`. Khi đưa lên máy chủ, cấu hình HTTPS và đặt `VIET_HANH_AI_REQUIRE_AUTH=true` cho Spring Boot. Người dùng đăng nhập tài khoản máy chủ trong **Đồng bộ & Sao lưu** trước khi dùng chat. Chat giới hạn 12 yêu cầu mỗi phút theo tài khoản hoặc địa chỉ kết nối và tối đa 60 yêu cầu mỗi phút trên mỗi tiến trình backend.

Chat phân biệt backend không truy cập được với Gemini phản hồi chậm. Câu chào chỉ gọi Gemini một lần; câu cần dữ liệu chạy một batch công cụ đọc rồi tạo câu trả lời có kiểm tra, tối đa hai lượt gọi. Tổng thời hạn backend là 35 giây, Android chờ tối đa 45 giây để nhận cả phản hồi lỗi. Không có lượt gọi Gemini trung gian bị bỏ kết quả. Lỗi `AI_TIMEOUT` cần kiểm tra thời gian trả lời của Gemini, không mặc định coi là mất kết nối backend.

## Build Android release

Để bật các tính năng Spring Boot trên bản release, truyền `-PVIET_HANH_RELEASE_API_URL=https://ten-may-chu` khi build. Để ký APK, đặt bốn biến môi trường `VIET_HANH_RELEASE_STORE_FILE`, `VIET_HANH_RELEASE_STORE_PASSWORD`, `VIET_HANH_RELEASE_KEY_ALIAS` và `VIET_HANH_RELEASE_KEY_PASSWORD` trong phiên build. Từ thư mục gốc chạy `./gradlew.bat :app:assembleRelease`.

Mở thư mục `app/backend` dưới dạng project Maven trong IntelliJ IDEA và chạy lớp `VietHanhApplication`. Nếu Maven có trên PATH, chạy lệnh sau trong thư mục này.

```powershell
mvn spring-boot:run
```

Hoặc đóng gói và chạy JAR bằng Java 21.

```powershell
mvn verify
java -jar target/viethanh-backend-0.0.1-SNAPSHOT-boot.jar
```

## Demo trên Android

1. Mở **Cá nhân → Cài đặt → Đồng bộ & Sao lưu → Tải danh mục địa điểm từ máy chủ**. Địa điểm mới xuất hiện trong Trang chủ và Tìm kiếm. Địa điểm có tọa độ cũng xuất hiện trên Bản đồ.
2. Đăng nhập tài khoản trên thiết bị rồi chọn **Đăng ký máy chủ** trong màn hình đồng bộ. Tạo một lịch trình, thêm yêu thích hoặc viết đánh giá có ảnh, rồi bấm **Tải dữ liệu lên**.
3. Trên thiết bị khác, nhập thông tin vừa đăng ký và chọn **Đăng nhập tài khoản máy chủ**. Vào **Đồng bộ & Sao lưu → Tải dữ liệu xuống → Khôi phục**. Xác nhận hồ sơ và dữ liệu chuyến đi đã xuất hiện.
4. Mở Trợ lý AI từ Lịch trình, hỏi về một điểm đến rồi nhấn **Tạo lịch trình**. Chọn ngày nếu gợi ý chưa có ngày. Kiểm tra chuyến đã lưu và các điểm dừng.

## Thử API

| Yêu cầu | Kết quả |
| --- | --- |
| `GET /api/health` | Kiểm tra backend chính và kết nối H2 |
| `GET /api/dia-diem` | Tất cả địa điểm mẫu |
| `GET /api/dia-diem?tinhId=2&loaiId=1` | Địa điểm loại Thiên nhiên ở Lâm Đồng |
| `GET /api/dia-diem?tuKhoa=Hội%20An` | Tìm theo tên hoặc địa chỉ |
| `GET /api/dia-diem/1` | Chi tiết địa điểm số 1 |
| `GET /api/dia-diem/bo-loc` | Danh sách tỉnh và loại kèm ID dùng cho bộ lọc |
| `POST /api/account/register` và `POST /api/account/login` | Đăng ký, đăng nhập và cấp Bearer token |
| `GET /api/account/backup/status` | Đọc revision hiện tại của bản sao |
| `GET /api/account/backup` và `PUT /api/account/backup` | Tải bản sao về hoặc lưu phiên bản mới theo tài khoản |
| `POST /api/ai/chat` | Hỏi đáp và tạo bản nháp lịch trình qua Gemini |

Các bộ lọc có thể dùng cùng nhau. Từ khóa hỗ trợ cả tiếng Việt có dấu và không dấu. Bỏ tham số `tinhId` hoặc `loaiId`, hoặc gửi `0`, để chọn **Tất cả** trong nhóm đó. API trả `404` nếu ID chi tiết không tồn tại. Tải bản sao lên cần Bearer token và body gồm `revision` cùng `payload` (chuỗi JSON định dạng Việt Hành). Máy chủ trả `409` nếu revision đã thay đổi.

```powershell
curl.exe "http://localhost:8080/api/dia-diem?tinhId=2&loaiId=1"
```

Backend chạy độc lập với app Android. Database mặc định nằm tại `data/viethanh.mv.db` trong thư mục backend; tài khoản và bản sao đồng bộ được giữ sau khi khởi động lại.
