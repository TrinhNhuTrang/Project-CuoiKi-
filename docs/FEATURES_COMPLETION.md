# Hoàn thiện các chức năng còn thiếu

Room là database chính trên Android. Backend dùng H2 dạng file trong
app/backend/data/viethanh.mv.db (khi chạy bằng run-backend.ps1).
Dữ liệu backend tồn tại sau khi khởi động lại. Firebase không bắt buộc trong phương án này.

## Các luồng trong ứng dụng
- Cá nhân → Hồ sơ: sửa tên, điện thoại, ảnh đại diện; đổi mật khẩu; tạo mã khôi phục riêng.
- Đăng nhập → Quên mật khẩu: dùng mã riêng đã tạo, hoặc email sau khi SMTP được cấu hình.
  Mã riêng dùng một lần. Không cho đặt lại mật khẩu chỉ bằng email.
- Cá nhân → Đánh giá & Ảnh: sửa/xóa đánh giá của tài khoản hiện tại.
- Đánh giá: tối đa 5 ảnh từ Photo Picker; bấm ảnh để xem/chia sẻ/lưu thư viện;
  giữ ảnh đã chọn để bỏ; điểm tổng thể và bốn tiêu chí không bắt buộc;
  lọc theo ảnh/số sao.
- Lịch trình: chọn ngày để lọc, các ngày có chuyến đi được đánh dấu; bấm nhãn để xem tất cả.
- Chi tiết địa điểm → Thêm vào lịch trình: điền sẵn nơi đến và tên địa điểm.
- Chi tiết địa điểm → Đánh dấu đã đến: dùng trong Bản đồ dấu chân và thống kê vùng đã đến.
- Bản đồ: cho phép vị trí hiện tại, bấm thông tin marker để mở chỉ đường.
- Lịch trình/địa điểm/ảnh: chia sẻ qua trình chọn ứng dụng Android.
- Cá nhân → Cài đặt: nhắc chuyến đi, cài đặt thông báo hệ thống, quản lý CRUD địa điểm/danh mục,
  xuất CSV bằng ContentProvider, đồng bộ.
- Ngôn ngữ & Tiền tệ: giao diện Việt/Anh; VND/USD theo tỷ giá do người dùng nhập.
  Nội dung địa điểm và câu trả lời AI giữ theo dữ liệu/ngôn ngữ gốc.
- Trợ giúp và điều khoản có nội dung truy cập được.

## Đồng bộ tùy chọn
1. Đăng nhập tài khoản Room.
2. Mở Cá nhân → Hồ sơ → Đồng bộ với máy chủ.
3. Đăng ký/đăng nhập máy chủ bằng cùng email. Mật khẩu máy chủ được quản lý riêng.
4. Tải lên để lưu một bản sao gồm hồ sơ, ảnh đại diện, danh mục, địa điểm,
   chuyến đi, yêu thích, đánh giá, điểm tiêu chí, ảnh đánh giá và dấu chân.
5. Tải xuống có xác nhận; chỉ thay dữ liệu cá nhân của người hiện tại.
   Danh mục và địa điểm được ghép theo tên/địa chỉ, không xóa dữ liệu chung.
   Lỗi khôi phục sẽ rollback database. Bản sao tối đa 8 MB.
6. Revision chống ghi đè khi một thiết bị khác vừa tải bản sao mới lên.
7. Token đồng bộ được mã hóa bằng Android Keystore trên thiết bị,
   backend chỉ lưu hash token với hạn dùng 7 ngày.
8. Trên thiết bị mới, dùng nút **Đăng nhập tài khoản máy chủ** rồi mở màn hình
   đồng bộ để khôi phục. Có thể tải riêng danh mục địa điểm công khai ở màn hình này.

## Firebase trên Android

1. Tạo hoặc mở project trong [Firebase Console](https://console.firebase.google.com/). Thêm app Android với package `com.example.projectcuoikiltdd`, rồi đặt tệp tải về tại `app/google-services.json`.
2. Trong **Authentication → Sign-in method**, bật **Email/Password**. Tạo **Cloud Firestore** và dùng nội dung `firestore.rules` trong tab **Rules** của project. Rules cho phép tài khoản truy cập hồ sơ `users/{uid}` của chính mình.
3. Đồng bộ Gradle và cài lại bản debug. Dùng email thử chưa có trên thiết bị rồi bấm **Đăng ký**. Kiểm tra tài khoản trong Authentication. Bấm **Đăng nhập**, đổi họ tên trong **Cá nhân → Hồ sơ cá nhân** và kiểm tra trường `fullName` trong Firestore.
4. Dùng **Gửi email đặt lại mật khẩu Firebase** ở màn hình Quên mật khẩu hoặc hồ sơ tài khoản Firebase để kiểm tra luồng khôi phục.

Firebase Auth xác thực và Firestore lưu họ tên, số điện thoại. Room cấp ID trên thiết bị theo Firebase UID để các chức năng lịch trình và yêu thích dùng được tài khoản này. Spring Boot tiếp tục phục vụ danh mục, bản sao và trợ lý AI. Khi thiếu `app/google-services.json`, module `app` build với các luồng đăng nhập hiện tại.

Nếu dùng project Firebase đã có dữ liệu, đối chiếu rules hiện tại trước khi thêm quy tắc cho `users/{uid}`.

## Google, Apple và email qua Spring Boot (chờ cấu hình)
Xem [tệp cấu hình mẫu](../app/backend/services.example.properties). Điền giá trị thật vào secrets.properties
ở gốc dự án (file bị gitignore), hoặc đặt biến môi trường. Không đưa secret vào mã Android.

- Google: tạo OAuth web client; đặt GOOGLE_CLIENT_ID và GOOGLE_CLIENT_SECRET;
  đăng ký callback HTTPS: AUTH_PUBLIC_BASE_URL/api/account/oauth/callback/google.
- Apple: tạo Services ID; đặt APPLE_CLIENT_ID và APPLE_CLIENT_SECRET
  (client secret là JWT ES256 do khóa Apple của bạn ký, phải gia hạn trước khi hết hạn);
  callback HTTPS: AUTH_PUBLIC_BASE_URL/api/account/oauth/callback/apple.
- AUTH_PUBLIC_BASE_URL là địa chỉ HTTPS mà trình duyệt và provider truy cập được,
  không phải 10.0.2.2 hoặc localhost trên máy ảo.
- SMTP_HOST, SMTP_PORT, SMTP_USERNAME, SMTP_PASSWORD, SMTP_FROM:
  cấu hình tài khoản gửi email thật, bật STARTTLS.
- Khởi động lại backend sau khi thay cấu hình.

OAuth kiểm tra state, nonce, issuer, audience, hạn dùng và chữ ký RS256 từ JWKS chính thức;
mã chuyển về app chỉ dùng một lần trong 60 giây và được ràng buộc PKCE.
Không tự gộp OAuth vào tài khoản mật khẩu có cùng email. Hai màn hình Đăng nhập và Đăng ký hiện dùng email và mật khẩu. Các điểm cuối OAuth ở backend vẫn dành cho tích hợp tùy chọn.

Email chứa mã khôi phục có hạn 15 phút; dùng thành công sẽ hủy mã và mọi phiên máy chủ cũ.
Chức năng SMTP/Google/Apple chưa được kiểm thử với tài khoản thật vì chưa có cấu hình của chủ dự án.

## AI Agent
Gemini gọi công cụ đọc dữ liệu: searchPlaces, getPlaceDetail, sumTicketPrices.
Tối đa hai lượt công cụ, bốn lệnh/lượt; giữ nguyên thought signature.
Sau công cụ, Gemini tạo câu trả lời theo schema và backend kiểm tra ID, giá vé,
số ngày, điểm dừng trùng lặp và dữ liệu thiếu. Toàn bộ yêu cầu có deadline 25 giây.
Dữ liệu Room được gửi như snapshot địa điểm cho backend; Gemini không được ghi database.
Với gợi ý chưa có ngày, chọn ngày trên biểu mẫu rồi nhấn **Tạo lịch trình**. Với gợi ý đã có ngày, nhấn **Tạo lịch trình** ngay trong Chat. App tự lưu và mở chuyến đã tạo.
Một địa điểm có thể xuất hiện ở nhiều ngày. Khi tạo chuyến dài trên biểu mẫu, app yêu cầu AI gợi ý từng phần tối đa 7 ngày rồi lưu chung thành một chuyến.
Khi tắt AI và nhập đúng tên một địa điểm có trong dữ liệu, app thêm địa điểm đó vào từng ngày của chuyến đi. Buổi tham quan mặc định là buổi sáng và có thể sửa trong chi tiết lịch trình.

## API mới
POST /api/account/register
POST /api/account/login
POST /api/account/logout
POST /api/account/forgot
POST /api/account/reset
GET  /api/account/backup/status
GET  /api/account/backup
PUT  /api/account/backup
GET  /api/account/oauth/start
GET/POST /api/account/oauth/callback/{provider}
POST /api/account/oauth/exchange

Các API backup/logout cần Authorization: Bearer <token>.
Các chức năng tài khoản được giới hạn tần suất theo địa chỉ kết nối.
Chạy debug emulator dùng http://10.0.2.2:8080; bản phát hành cần backend HTTPS.

## Nguồn tài liệu kỹ thuật
- Android Photo Picker: https://developer.android.com/training/data-storage/shared/photo-picker
- Android chia sẻ file: https://developer.android.com/training/secure-file-sharing
- Gemini function calling: https://ai.google.dev/gemini-api/docs/function-calling
- Google OpenID Connect: https://developers.google.com/identity/openid-connect/openid-connect
- Apple Sign in: https://developer.apple.com/documentation/signinwithapplerestapi
