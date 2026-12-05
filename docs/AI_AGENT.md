# Kế hoạch và đặc tả AI Agent Việt Hành

Cập nhật ngày 29/11/2026. Phần AI đã được nối lại với bản Android dùng Room và UserSession. Trang chủ/Lịch trình mở chat, tùy chọn AI ở Tạo chuyến đi tạo bản nháp Gemini, xác nhận lưu theo tài khoản hiện tại. Android gửi danh sách địa điểm từ Room trong catalogue, backend kiểm tra và trả source ROOM; không trộn ID thiết bị với danh mục demo backend. Room nâng lên phiên bản 3 với migration giữ dữ liệu cũ. Hướng dẫn hiện tại nằm ở đầu README; các mốc kiểm thử 25/11 bên dưới là lịch sử trước lần tích hợp này.

MVP hỗ trợ hội thoại tiếng Việt, gợi ý địa điểm từ dữ liệu Việt Hành và mở chi tiết địa điểm. Chat gợi ý đầy đủ từng ngày khi người dùng đã nêu thời lượng, sau đó có nút Tạo lịch trình. Người dùng chọn ngày khởi hành trên biểu mẫu; bản nháp dùng lại đúng gợi ý đã xem. Các giới hạn bên dưới là lựa chọn ban đầu cho MVP.

## Kế hoạch triển khai với Gemini API

| Giai đoạn | Công việc | Đầu ra và tiêu chí hoàn thành | Ước tính cho một người |
| --- | --- | --- | --- |
| 1. Chốt phạm vi và hợp đồng | Xác định các luồng hội thoại, cấu trúc API, nguồn dữ liệu, quy tắc thiếu thông tin và tiêu chí nghiệm thu. Chốt dùng Gemini API. | Có hợp đồng bên dưới, mẫu JSON và danh sách tình huống để Android và backend cùng triển khai. Đã hoàn thành phần đặc tả. | Đã thực hiện |
| 2. Xây dựng luồng chat Android và backend | Thêm màn hình chat cùng lối vào từ Lịch trình, ViewModel, trạng thái đang gửi, lỗi và thử lại. Xây dựng `POST /api/ai/chat` trả phản hồi mẫu. Chuẩn bị bộ địa điểm demo để thử mở chi tiết. | Android gọi được backend, hiển thị đúng ba trạng thái `ANSWER`, `NEEDS_INPUT`, `NO_MATCH`, giữ đoạn chat khi xoay màn hình và mở đúng địa điểm. | 2–3 ngày |
| 3. Kết nối Gemini và dữ liệu Việt Hành | Tạo API key trong Google AI Studio, cấu hình `GEMINI_API_KEY` cùng tên mô hình ở backend và kiểm tra một lời gọi thật. Kết nối tìm kiếm địa điểm, gửi dữ liệu cùng lịch sử và hướng dẫn trả lời tiếng Việt. Kiểm tra JSON và mọi ID trả về, xử lý lỗi Gemini. | Chat dùng phản hồi Gemini thật, hỏi tiếp đúng ngữ cảnh, tìm được tiếng Việt có dấu và không dấu, xử lý rõ trường hợp thiếu giá vé hoặc không có địa điểm. | 2–3 ngày |
| 4. Tạo và lưu lịch trình nháp | Nối tùy chọn gợi ý AI ở Tạo chuyến đi với API. Dùng điểm đến và khoảng ngày để tạo lịch trình, hiển thị bản nháp có thể chỉnh sửa. Bổ sung lưu ngày và điểm dừng với migration Room. | Tạo được bản nháp Đà Lạt một ngày, xác nhận lưu một lần, mở lại được đầy đủ lịch trình và giữ dữ liệu chuyến đã có. | 2–3 ngày |
| 5. Kiểm thử và hoàn thiện demo | Chạy các tình huống nghiệm thu, kiểm tra dữ liệu thiếu, mạng lỗi, Gemini giới hạn yêu cầu, phản hồi chậm, xoay màn hình và thao tác lưu lặp. Chuẩn bị cấu hình chạy backend và kịch bản demo. | Demo trọn luồng hỏi đáp → xem địa điểm → tạo bản nháp → chỉnh sửa → xác nhận → mở lại lịch trình. Các lỗi có thông báo và cách tiếp tục. | 1–2 ngày |

Từ giai đoạn 2 đến 5, thời gian dự kiến là 7–11 ngày làm việc cho một người. Ước tính giả định có quyền truy cập Gemini API và môi trường Android cùng backend chạy được. Nhà cung cấp là Google Gemini, tên mô hình cụ thể được chọn từ các mô hình khả dụng cho tài khoản khi bắt đầu giai đoạn 3.

Mốc đầu tiên là màn hình chat gọi được backend sau giai đoạn 2. Chatbot có phản hồi AI thật sau giai đoạn 3. Luồng gợi ý và lưu lịch trình hoàn chỉnh được nghiệm thu ở giai đoạn 5.

Giai đoạn 3 đã vượt qua 13 kiểm thử backend và 7 tình huống Gemini thật gồm thiếu điểm đến, thiếu dữ liệu địa điểm, tiếng Việt không dấu, câu hỏi nối tiếp mơ hồ, giá vé của địa điểm đã chọn, thay đổi điểm đến và câu hỏi thời tiết chưa có dữ liệu. Android đã build debug và chạy Lint thành công. Giá vé vẫn dùng dữ liệu cơ sở dữ liệu, với giá trị thiếu được giữ riêng với miễn phí.

Giai đoạn 4 đã vượt qua 17 kiểm thử backend và 3 kiểm thử Android trên máy ảo, bao gồm migration giữ cả sáu bảng dữ liệu cũ, lưu đồng thời không tạo trùng và kiểm tra bản nháp sai. API Gemini thật tạo được lịch trình Đà Lạt một ngày; giao diện đã thử tạo, sửa ghi chú, xác nhận lưu liên tiếp và mở lại chuyến khi ngắt kết nối backend.

Giai đoạn 5 đạt 24 kiểm thử backend, 14 kiểm thử Android (11 UI và 3 lưu trữ) cùng 8 tình huống Gemini thật. Đã kiểm tra timeout backend 25 giây và Android 40 giây, mất kết nối, HTTP 429/Retry-After, 504, cấu hình lỗi, JSON sai, địa điểm 404, xoay màn hình, phản hồi cũ sau Chat mới, lưu lặp, mở lại ngoại tuyến và tắt AI. Build debug và Lint thành công, Lint còn cảnh báo của dự án. Các kiểm thử lỗi dùng máy chủ HTTP cục bộ, tách khỏi lời gọi Gemini thật.

Các lỗi đã sửa trong nghiệm thu: từ chối ID điểm dừng dạng thập phân trước khi ánh xạ JSON; hỏi lại khi “Ở đó” có thể chỉ nhiều địa điểm; thông báo riêng cho phản hồi JSON không hợp lệ; chi tiết địa điểm hiển thị rõ giá vé thiếu hoặc miễn phí. `run-backend.ps1` dùng cấu hình key đã lưu để khởi động backend; `smoke-ai.ps1` chạy lại 8 tình huống thật và ghi báo cáo trong target. Phạm vi hoàn tất là demo MVP, với các giới hạn dữ liệu và tài khoản được nêu bên dưới.

## Phạm vi chức năng

| Luồng | Đầu vào cần có | Hành vi mong đợi | Giai đoạn triển khai |
| --- | --- | --- | --- |
| Hỏi về địa điểm | Tên địa điểm hoặc địa điểm đang chọn | Trả lời bằng thông tin trong cơ sở dữ liệu, có thẻ mở chi tiết | 2–3 |
| Gợi ý địa điểm | Điểm đến, sở thích nếu có | Tìm địa điểm phù hợp, giải thích ngắn gọn bằng mô tả có sẵn | 2–3 |
| Hỏi tiếp | Các lượt chat trước và địa điểm đang chọn nếu có | Hiểu câu như “Giá vé ở đó bao nhiêu?”, hỏi lại khi có nhiều địa điểm có thể được nhắc tới | 3 |
| Tạo lịch trình nháp | Điểm đến, ngày bắt đầu và ngày kết thúc | Gợi ý hoạt động theo ngày, cho người dùng chỉnh sửa và xác nhận lưu | 4 |

Lối vào chat nằm ở robot góc phải trang chủ và trên màn hình Lịch trình. Màn hình Tạo chuyến đi truyền điểm đến cùng ngày đã chọn khi người dùng bật gợi ý AI. Android giữ cuộc trò chuyện đang mở trong ViewModel; bản nháp lịch trình dùng ViewModel cùng SavedStateHandle.

Lịch sử chat lâu dài, cá nhân hóa từ tài khoản và địa điểm yêu thích thuộc đợt mở rộng sau MVP.

## Sử dụng mô hình có sẵn qua API

Việt Hành sử dụng mô hình Gemini có sẵn của Google qua API. Mô hình mặc định là `gemini-3.5-flash-lite`, cấu hình qua `GEMINI_MODEL`. Khóa được lưu ở thuộc tính `GEMINI_API_KEY` trong `secrets.properties` cùng key Maps tại gốc dự án, hoặc được cung cấp bằng biến môi trường ưu tiên cao hơn. File được bỏ qua bởi Git và Gradle bỏ qua các thuộc tính Gemini khi sinh mã Android. Hướng dẫn khởi chạy nằm trong [README backend](../app/backend/README.md).

Luồng xử lý là Android → Backend Spring Boot → Gemini API → Backend Spring Boot → Android. Android gửi tin nhắn, lịch sử và ngữ cảnh theo hợp đồng bên dưới. Backend tra cứu dữ liệu Việt Hành, đưa thông tin cần thiết vào yêu cầu tới Gemini, kiểm tra phản hồi rồi trả kết quả cho ứng dụng.

API key và cấu hình tên mô hình được đặt ở backend. Địa điểm và chi tiết trong cơ sở dữ liệu Việt Hành là nguồn để tạo câu trả lời. Với bộ dữ liệu MVP hiện có, backend lấy danh sách địa điểm qua `DiaDiemRepository` và gửi làm ngữ cảnh hệ thống. Gemini chọn ID và soạn lời trả lời, backend đối chiếu ID cùng bản ghi hiện tại. Các câu hỏi giá vé sử dụng thông tin do backend lấy từ cơ sở dữ liệu.

## Dữ liệu và quy tắc trả lời

Backend hiện có các API `GET /api/dia-diem`, `GET /api/dia-diem/{id}` và `GET /api/dia-diem/bo-loc`. Khi triển khai AI, dịch vụ chat tái sử dụng `DiaDiemRepository` để tra cứu dữ liệu.

Giai đoạn 2 đã bổ sung bộ địa điểm demo bên dưới vào `src/main/resources/data.sql`. Các ID và JSON mẫu trong đặc tả sử dụng bộ dữ liệu demo này.

| ID backend | Địa điểm | Điểm đến | Loại |
| --- | --- | --- | --- |
| 1 | Đồi chè Cầu Đất | Đà Lạt | Thiên nhiên |
| 3 | Thác Datanla | Đà Lạt | Thiên nhiên |
| 4 | Phố cổ Hội An | Hội An | Di tích văn hóa |
| 5 | Cù Lao Chàm | Hội An | Nghỉ dưỡng biển |
| 6 | Bãi Sao | Phú Quốc | Nghỉ dưỡng biển |

Bộ dữ liệu demo nằm trong `src/main/resources/data.sql`. Tên tỉnh và địa chỉ hiển thị theo bản ghi tương ứng. Demo đầu tiên sử dụng Đà Lạt một ngày với hai địa điểm ID 1 và 3.

- Tên, địa chỉ, loại, mô tả và giá vé lấy từ bản ghi backend. Backend kiểm tra lại mọi ID mô hình đề xuất trước khi trả về Android.
- Giá vé, tọa độ và ảnh chưa được cung cấp trong bộ demo giữ giá trị `null`. Giá vé thiếu được hiển thị là “Chưa có dữ liệu giá vé”. Khi có giá trị 0 thật trong dữ liệu, hiển thị miễn phí.
- Các câu hỏi về thời tiết, giờ mở cửa, thời gian di chuyển và tổng chi phí cần được trả lời rõ rằng dữ liệu Việt Hành hiện chưa có thông tin tương ứng.
- Với yêu cầu gợi ý địa điểm chưa có tỉnh/thành phố, chatbot đưa ngay các nơi phù hợp với sở thích như biển, núi, thiên nhiên hoặc ăn uống. Nếu chưa có sở thích, đưa vài nơi đa dạng trong dữ liệu rồi có thể hỏi thu hẹp lựa chọn. Với lịch trình đã nêu số ngày, gợi ý theo Ngày 1, Ngày 2, ... trước khi chọn ngày lịch. Với câu hỏi tiếp theo có nhiều địa điểm có thể được nhắc tới, chatbot hỏi chọn địa điểm.
- Khi đã xác định điểm đến nhưng dữ liệu chưa có địa điểm phù hợp, chatbot báo thiếu dữ liệu và đề nghị đổi điểm đến hoặc tiêu chí.
- Tìm kiếm hỗ trợ chữ hoa, chữ thường, có dấu và không dấu. Ví dụ `Da Lat` được hiểu là Đà Lạt.
- Nội dung lịch sử chat là ngữ cảnh hội thoại. Mọi thông tin địa điểm dùng trong câu trả lời đều được đối chiếu với cơ sở dữ liệu.

## Hợp đồng API chat

Endpoint là `POST /api/ai/chat`, dùng `Content-Type: application/json` và phản hồi JSON UTF-8. Giai đoạn 3 giữ hợp đồng yêu cầu và phản hồi của giai đoạn 2 khi kết nối Gemini thật.

Mỗi yêu cầu chứa tin nhắn mới và lịch sử cần thiết. Backend xử lý độc lập từng yêu cầu, Android gửi tối đa 10 tin trước đó theo thứ tự cũ đến mới. Nút bắt đầu cuộc trò chuyện mới xóa lịch sử và địa điểm đang chọn.

| Trường yêu cầu | Kiểu | Quy tắc |
| --- | --- | --- |
| `message` | string | Bắt buộc, sau khi bỏ khoảng trắng đầu cuối dài 1–2000 ký tự Unicode |
| `catalogue` | array hoặc null | Danh sách địa điểm Room theo cấu trúc DiaDiem, tối đa 200 bản ghi. Null/bỏ qua dùng cơ sở dữ liệu backend; mảng rỗng nhận NO_MATCH, không tự chuyển nguồn |
| `history` | array | Có thể bỏ qua, mặc định `[]`, tối đa 10 phần tử |
| `history[].role` | string | `user` hoặc `assistant` |
| `history[].content` | string | Dài 1–2000 ký tự Unicode sau khi bỏ khoảng trắng đầu cuối |
| `context` | object | Có thể bỏ qua, mặc định `{}` |
| `context.selectedPlaceId` | integer | ID backend dương của địa điểm người dùng chọn, có thể bỏ qua hoặc là `null` |
| `context.destination` | string | Điểm đến người dùng đã chọn, dài 1–200 ký tự, có thể bỏ qua hoặc là `null` |
| `context.startDate` | string | Ngày `YYYY-MM-DD`, có thể bỏ qua hoặc là `null` |
| `context.endDate` | string | Ngày `YYYY-MM-DD`, có thể bỏ qua hoặc là `null` |

Ngày là ngày lịch tại Việt Nam. Nếu có cả hai ngày thì ngày kết thúc phải từ ngày bắt đầu trở đi. Lịch trình MVP hỗ trợ tối đa 7 ngày tính cả ngày đầu và ngày cuối. Khi thông tin được cung cấp trong câu chat, backend trích xuất và kiểm tra theo các quy tắc tương tự. Thông tin người dùng vừa sửa trong tin nhắn mới được ưu tiên hơn ngữ cảnh cũ.

Yêu cầu gợi ý lịch trình đã nêu số ngày được trả theo Ngày 1, Ngày 2, ... ngay cả khi chưa chọn ngày khởi hành. Nếu chưa nêu nơi đi, AI đề xuất cung đường dựa trên dữ liệu. Các trường ngày lịch giữ null cho tới khi người dùng chọn ngày lúc tạo. Thiếu số ngày hoặc dữ liệu địa điểm không đủ có thể nhận NEEDS_INPUT. Ngày sai định dạng trong context, khoảng ngày đảo ngược/vượt giới hạn và selectedPlaceId chưa tồn tại nhận HTTP 400.

| Trường phản hồi HTTP 200 | Kiểu | Ý nghĩa |
| --- | --- | --- |
| `status` | string | `ANSWER`, `NEEDS_INPUT` hoặc `NO_MATCH` |
| `source` | string | ROOM khi dùng catalogue thiết bị; BACKEND khi dùng dữ liệu máy chủ. Các ID chỉ có ý nghĩa trong nguồn tương ứng |
| `tripSetup` | object hoặc null | Thông tin để mở nút Tạo lịch trình: destination, durationDays (1–7 nếu người dùng đã nêu), startDate và endDate có thể null. Trả khi người dùng yêu cầu lập lịch nhưng chưa có bản nháp hoàn chỉnh |
| `reply` | string | Câu trả lời hoặc câu hỏi bổ sung bằng tiếng Việt, tối đa 2000 ký tự Unicode |
| `places` | array | Tối đa 5 đối tượng theo cấu trúc `DiaDiem` backend hiện có, thứ tự dùng để hiển thị thẻ |
| `itinerary` | object hoặc null | Bản nháp lịch trình khi triển khai giai đoạn 4, các câu trả lời khác dùng `null` |

`ANSWER` nghĩa là đã trả lời dựa trên dữ liệu, kể cả trường hợp xác định được địa điểm nhưng thiếu một thuộc tính như giá vé. `NEEDS_INPUT` nghĩa là cần người dùng bổ sung thông tin. `NO_MATCH` nghĩa là đã hiểu tiêu chí nhưng chưa có địa điểm phù hợp. Hai trạng thái sau luôn trả `places: []` và `itinerary: null`.

Android hiển thị thẻ từ `places`. Khi người dùng chọn thẻ, ứng dụng lấy chi tiết bằng `GET /api/dia-diem/{id}`, rồi truyền dữ liệu qua các Intent extra hiện có của `DetailActivity`. Lượt hỏi tiếp gửi ID đó trong `context.selectedPlaceId`. Nếu địa điểm đã bị xóa, hiển thị thông báo và cho người dùng chọn lại.

ID backend và khóa tự tăng `DiaDiem.idDiadiem` trong Room có không gian định danh riêng. Mở chi tiết dùng ID backend. Lịch trình lưu ảnh chụp dữ liệu nguồn trong `ChuyenDi.lichTrinhJson`; `placeId` tham chiếu danh sách `places` bên trong JSON này, không dùng làm khóa ngoại của bảng DiaDiem cục bộ. Giá vé và tọa độ thiếu được giữ là JSON null.

## Mẫu tìm thấy địa điểm

Yêu cầu dùng sở thích ngắm cảnh tại Đà Lạt.

```json
{
  "message": "Ở Đà Lạt có nơi nào ngắm cảnh thiên nhiên?",
  "history": [],
  "context": {}
}
```

Phản hồi mẫu HTTP 200 có một thẻ địa điểm.

```json
{
  "status": "ANSWER",
  "reply": "Bạn có thể tham khảo Đồi chè Cầu Đất với những đồi chè và cảnh quan cao nguyên.",
  "places": [
    {
      "id": 1,
      "tenDiaDiem": "Đồi chè Cầu Đất",
      "diaChi": "Đà Lạt, Lâm Đồng",
      "tinhId": 2,
      "tenTinh": "Lâm Đồng",
      "loaiId": 1,
      "tenLoai": "Thiên nhiên",
      "moTa": "Điểm tham quan với những đồi chè và cảnh quan cao nguyên.",
      "viDo": null,
      "kinhDo": null,
      "hinhAnh": null,
      "giaVe": null
    }
  ],
  "itinerary": null
}
```

## Mẫu câu hỏi thiếu thông tin

```json
{
  "message": "Lập lịch trình du lịch chi tiết cho mình",
  "history": [],
  "context": {}
}
```

Phản hồi mẫu HTTP 200 hỏi điểm đến và ngày để lập lịch trình chi tiết.

```json
{
  "status": "NEEDS_INPUT",
  "reply": "Bạn muốn lập lịch trình ở đâu, từ ngày nào đến ngày nào?",
  "places": [],
  "itinerary": null
}
```

## Mẫu chưa có dữ liệu phù hợp

```json
{
  "message": "Gợi ý địa điểm du lịch ở Ninh Bình",
  "history": [],
  "context": {}
}
```

Phản hồi mẫu HTTP 200 dựa trên tập dữ liệu hiện có.

```json
{
  "status": "NO_MATCH",
  "reply": "Dữ liệu Việt Hành hiện chưa có địa điểm ở Ninh Bình. Bạn muốn tham khảo Đà Lạt, Hội An hay Phú Quốc?",
  "places": [],
  "itinerary": null
}
```

## Cấu trúc lịch trình cho giai đoạn 4

`itinerary` có `destination`, `startDate`, `endDate` và `days`. Mỗi phần tử ngày có `date` cùng danh sách `stops`. Mỗi điểm dừng có `placeId`, `period` thuộc `MORNING`, `AFTERNOON`, `EVENING` và `note` dài tối đa 500 ký tự Unicode. Với lịch đã chọn ngày, các ngày phải liên tiếp và khớp khoảng ngày yêu cầu. Với bản gợi ý chưa chọn ngày, startDate, endDate và toàn bộ days[].date đều null; số phần tử days phải đúng thời lượng yêu cầu. Mỗi ngày 1–3 điểm dừng. Các ID phải xuất hiện trong places, tối đa 5 địa điểm duy nhất. Chat hiển thị từng ngày trước nút tạo; khi chọn ngày khởi hành, Android chuyển bản gợi ý này sang ngày lịch và giữ nguyên điểm dừng/ghi chú trước khi lưu.

Mẫu yêu cầu dùng cho kịch bản demo một ngày.

```json
{
  "message": "Gợi ý lịch trình một ngày ở Đà Lạt",
  "history": [],
  "context": {
    "destination": "Đà Lạt",
    "startDate": "2026-12-05",
    "endDate": "2026-12-05"
  }
}
```

Phần `itinerary` trong phản hồi `ANSWER` có thể như sau. Trường `places` đi kèm chứa đầy đủ bản ghi ID 1 và 3 theo cấu trúc ở trên.

```json
{
  "destination": "Đà Lạt",
  "startDate": "2026-12-05",
  "endDate": "2026-12-05",
  "days": [
    {
      "date": "2026-12-05",
      "stops": [
        {
          "placeId": 1,
          "period": "MORNING",
          "note": "Gợi ý tham quan đồi chè và cảnh quan cao nguyên."
        },
        {
          "placeId": 3,
          "period": "AFTERNOON",
          "note": "Gợi ý tham quan thác nước trong khu vực rừng thông."
        }
      ]
    }
  ]
}
```

Buổi tham quan là gợi ý sắp xếp. Câu trả lời kèm thông báo giờ mở cửa và thời gian di chuyển cần được kiểm tra thêm. Khi dữ liệu quá ít cho số ngày yêu cầu, chatbot hỏi người dùng rút ngắn hoặc đổi điểm đến qua `NEEDS_INPUT`. Người dùng xem, sửa và xác nhận lưu bản nháp trên Android.

Room phiên bản 3 có `ChuyenDi.maBanNhap`, `ChuyenDi.lichTrinhJson` và `ghiChu`. JSON chứa các ngày, điểm dừng, dữ liệu địa điểm cùng cờ nguồn, ghi chú và ngân sách người dùng nhập. Migration 1→2→3 bổ sung các cột còn thiếu và giữ các bảng/chuyến cũ; chỉ mục mã bản nháp của bản AI cũ được gỡ để đồng nhất với entity hiện tại. Lưu dùng một giao dịch tra mã bản nháp cố định rồi ghi: thử lại hoặc lưu đồng thời trả về cùng chuyến đã tạo. Chuyến cũ chưa có JSON vẫn mở được phần thông tin chung.

Màn hình bản nháp cho sửa tên, ngân sách, ghi chú chuyến, ghi chú điểm dừng, buổi và ngày tham quan; có thể xóa rồi thêm lại địa điểm trong danh sách nguồn. Chỉ nút **Xác nhận lưu chuyến đi** mới ghi Room. Chuyến đã lưu mở ở chế độ xem. Khi tắt gợi ý AI, người dùng vẫn lưu được thông tin chuyến đi và các ngày trống mà không gọi Gemini.

Bản Android hiện tại dùng UserSession: chuyến AI mới lưu theo ID tài khoản hiện tại và xuất hiện trong cùng danh sách với chuyến tạo thủ công. Chưa có đồng bộ chuyến lên máy chủ. Các bản ghi người dùng và chuyến cũ được giữ nguyên qua migration 1→2→3. Nguồn địa điểm của app là Room; khi cơ sở dữ liệu trống, ứng dụng hiện nạp danh sách khởi tạo từ AppDatabase. Backend chỉ dùng bộ năm địa điểm demo nếu yêu cầu không gửi catalogue. Không lặp địa điểm để lấp ngày còn thiếu, mỗi ngày AI phải có ít nhất một điểm dừng.

## Lỗi kỹ thuật và thử lại

Các phản hồi lỗi có dạng chung sau.

```json
{
  "code": "INVALID_REQUEST",
  "message": "Tin nhắn phải có từ 1 đến 2000 ký tự.",
  "retryable": false
}
```

| HTTP | `code` | `retryable` | Android xử lý |
| --- | --- | --- | --- |
| 400 | `INVALID_REQUEST` | false | Hiển thị lý do để người dùng sửa thông tin |
| 429 | `AI_RATE_LIMITED` | true | Hiển thị thời gian chờ theo header `Retry-After` tính bằng giây, cho gửi lại sau đó |
| 502 | `AI_UNAVAILABLE` | true | Hiển thị lỗi dịch vụ, cho thử lại |
| 502 | `AI_INVALID_RESPONSE` | true | Hiển thị lỗi phản hồi AI, cho thử lại |
| 503 | `AI_NOT_CONFIGURED` | false | Quản trị cấu hình khóa ở backend |
| 503 | `AI_CONFIGURATION_ERROR` | false | Quản trị kiểm tra khóa và mô hình ở backend |
| 504 | `AI_TIMEOUT` | true | Hiển thị quá thời gian chờ, cho thử lại |
| 500 | `INTERNAL_ERROR` | false | Hiển thị lỗi xử lý, giữ tin nhắn để người dùng có thể quay lại sau |

Lời gọi Gemini ở backend có timeout yêu cầu 25 giây và timeout kết nối 5 giây. Android đặt timeout kết nối 10 giây và timeout đọc phản hồi 40 giây. Khi mất mạng hoặc hết thời gian chờ ở Android, giữ tin nhắn và hiển thị nút thử lại. Mỗi cuộc trò chuyện có một yêu cầu đang chờ tại một thời điểm, thử lại cùng tin nhắn cập nhật trạng thái của tin đó. Phản hồi đến sau khi người dùng đã tạo cuộc trò chuyện mới được bỏ qua.

API key mô hình đặt trong biến môi trường backend. Backend chuyển lỗi nhà cung cấp thành lỗi chung bên trên, thông báo cho Android chỉ chứa nội dung cần để người dùng xử lý.

## Kết quả nghiệm thu

Các tiêu chí dưới đây đã được kiểm chứng bằng các bộ kiểm thử và demo. Nội dung câu trả lời có thể thay đổi, trạng thái và dữ liệu phải đáp ứng hợp đồng. `GeminiChatTest` kiểm tra hợp đồng backend; `AiFlowTest` kiểm tra HTTP và UI Android; `TripStorageTest` kiểm tra migration/giao dịch; `smoke-ai.ps1` kiểm tra Gemini thật. Lệnh chạy từng bộ nằm trong README.

| Mã | Tình huống | Kết quả cần đạt | Giai đoạn |
| --- | --- | --- | --- |
| AC01 | Hỏi nơi ngắm cảnh ở Đà Lạt | `ANSWER`, ID gợi ý thuộc tập 1 và 3, mở đúng chi tiết backend | 2–3 |
| AC02 | Gợi ý nơi đi chơi hoặc du lịch biển mà chưa nêu tỉnh/thành phố | `ANSWER`, có địa điểm phù hợp ngay; không yêu cầu bổ sung điểm đến trước | 2–3 |
| AC03 | Hỏi địa điểm ở Ninh Bình với dữ liệu mẫu hiện tại | `NO_MATCH`, danh sách thẻ rỗng | 2–3 |
| AC04 | Chọn ID 1 rồi hỏi “Giá vé ở đó bao nhiêu?” | `ANSWER`, báo chưa có dữ liệu giá vé | 3 |
| AC05 | Chat trước có hai địa điểm, hỏi “Ở đó có gì?” và chưa chọn thẻ | `NEEDS_INPUT`, hỏi người dùng chọn địa điểm | 3 |
| AC06 | Nhập `Da Lat` hoặc `ĐÀ LẠT` | Nhận diện cùng điểm đến Đà Lạt | 3 |
| AC07 | Nhập tin rỗng, role không hợp lệ hoặc ID đã mất | HTTP 400 đúng cấu trúc lỗi | 2–3 |
| AC08 | Mô hình trả ID chưa tồn tại hoặc tự đưa giá vé | Backend loại dữ liệu sai và trả câu trả lời đã đối chiếu hoặc lỗi chung nếu không xử lý được | 3 |
| AC09 | Mất mạng, phản hồi chậm, bấm gửi liên tiếp hoặc thử lại | Hiển thị đúng trạng thái, giữ nội dung đã nhập, mỗi tin người dùng xuất hiện một lần | 2–3 |
| AC10 | Xoay màn hình khi đang chờ | Giữ hội thoại và trạng thái chờ, nhận phản hồi một lần | 2 |
| AC11 | Tạo lịch trình Đà Lạt một ngày bằng mẫu trên | Đúng ngày, ID 1 và 3, hiển thị bản nháp có thể sửa | 4 |
| AC12 | Yêu cầu lịch trình còn thiếu ngày hoặc dữ liệu quá ít | `NEEDS_INPUT`, hỏi thêm thông tin hoặc đề nghị điều chỉnh chuyến | 4 |
| AC13 | Ngày kết thúc trước ngày bắt đầu hoặc khoảng ngày vượt 7 ngày trong context | HTTP 400 với lý do cụ thể | 4 |
| AC14 | Thoát bản nháp rồi quay lại, sau đó thử lưu liên tiếp | Chỉ tạo chuyến khi xác nhận, lưu đủ các điểm dừng và tạo một chuyến cho một lần xác nhận | 4 |
| AC15 | Tạo cuộc trò chuyện mới khi yêu cầu cũ đang chạy | Hội thoại mới có lịch sử rỗng và bỏ qua phản hồi cũ | 2 |

Giai đoạn 1 hoàn tất khi phạm vi ba luồng chính, hợp đồng yêu cầu và phản hồi, dữ liệu demo, quy tắc thiếu dữ liệu và tiêu chí nghiệm thu đã được xác định. Giai đoạn 2 sử dụng ba cặp JSON mẫu để xây dựng API phản hồi mẫu và màn hình chat.

### Bằng chứng nghiệm thu ngày 25/11/2026

| Tiêu chí | Kiểm chứng |
| --- | --- |
| AC01, AC04, AC06 | Gemini thật trả địa điểm đúng nguồn; UI mở chi tiết và gửi selectedPlaceId cho câu hỏi tiếp theo; giá vé thiếu giữ null |
| AC02, AC03, AC05 | Smoke test đạt NEEDS_INPUT/NO_MATCH; câu hỏi nối tiếp mơ hồ được chặn trước khi gọi Gemini |
| AC07, AC08, AC13 | Backend từ chối yêu cầu/ngày sai, ID ngoài nguồn, ID thập phân, điểm dừng lặp và chi phí tự tạo |
| AC09, AC10 | UI kiểm tra mất kết nối, timeout, retry không lặp tin, chờ Retry-After và recreate màn hình khi đang chờ |
| AC11, AC12 | Gemini thật tạo lịch trình đúng ngày và hai ID yêu cầu; dữ liệu ít/thiếu ngày nhận NEEDS_INPUT |
| AC14 | UI chỉnh sửa nháp, thoát không lưu, xác nhận lặp chỉ tạo một chuyến, mở lại ngoại tuyến; migration giữ sáu bảng |
| AC15 | UI gửi Chat mới khi yêu cầu cũ đang chờ; lịch sử mới rỗng, phản hồi cũ bị bỏ qua |
