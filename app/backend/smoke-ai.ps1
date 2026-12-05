param([string]$BaseUrl = 'http://127.0.0.1:8080')

$ErrorActionPreference = 'Stop'
$start = (Get-Date).Date.AddDays(3)
$startDate = $start.ToString('yyyy-MM-dd')
$endDate = $start.AddDays(2).ToString('yyyy-MM-dd')
$catalogue = @(
    @{id=1; tenDiaDiem='Đồi chè Cầu Đất'; diaChi='Đà Lạt, Lâm Đồng'; tinhId=2; tenTinh='Lâm Đồng'
      loaiId=1; tenLoai='Thiên nhiên'; moTa='Đồi chè và cảnh quan cao nguyên'; giaVe=$null},
    @{id=3; tenDiaDiem='Thác Datanla'; diaChi='Đà Lạt, Lâm Đồng'; tinhId=2; tenTinh='Lâm Đồng'
      loaiId=1; tenLoai='Thiên nhiên'; moTa='Thác nước trong rừng thông'; giaVe=$null}
)
$headers = @{}
if ($env:VIET_HANH_AI_TOKEN) { $headers.Authorization = "Bearer $env:VIET_HANH_AI_TOKEN" }
$cases = @(
    @{ Name='AC01/06: Đà Lạt không dấu'; Message='Da Lat co dia diem nao ngam canh thien nhien?'; Status='ANSWER'; Ids=@(1,3) },
    @{ Name='AC02: Gợi ý ngay khi chưa chọn điểm đến'; Message='Gợi ý cho mình nơi đi chơi'; Status='ANSWER'; Ids=@(1,3) },
    @{ Name='AC03: Danh mục trống'; Message='Gợi ý địa điểm ở Ninh Bình'; Catalogue=@(); Status='NO_MATCH' },
    @{ Name='AC04: Giá vé chưa có'; Message='Giá vé ở đó bao nhiêu?'; Context=@{selectedPlaceId=1}; Status='ANSWER'; ExpectedText='Chưa có dữ liệu giá vé' },
    @{ Name='AC05: Hỏi tiếp mơ hồ'; Message='Ở đó có gì?'; History=@(
        @{role='user';content='Gợi ý địa điểm Đà Lạt'},
        @{role='assistant';content='Bạn có thể ghé Đồi chè Cầu Đất và Thác Datanla.'}
    ); Status='NEEDS_INPUT' },
    @{ Name='AC11: Lịch trình một ngày'; Message='Gợi ý lịch trình một ngày ở Đà Lạt, ghé Đồi chè Cầu Đất và Thác Datanla';
        Context=@{destination='Đà Lạt';startDate=$startDate;endDate=$startDate}; Status='ANSWER'; Plan=$true; Ids=@(1,3) },
    @{ Name='AC12: Thiếu ngày'; Message='Gợi ý lịch trình du lịch Đà Lạt'; Status='NEEDS_INPUT' },
    @{ Name='AC12: Dữ liệu quá ít'; Message='Gợi ý lịch trình Đà Lạt';
        Context=@{destination='Đà Lạt';startDate=$startDate;endDate=$endDate}; Status='NEEDS_INPUT' }
)
$results = foreach ($caseItem in $cases) {
    try {
        $payload = @{message=$caseItem.Message;history=@();context=@{};catalogue=$catalogue}
        if ($caseItem.ContainsKey('Catalogue')) { $payload.catalogue = $caseItem.Catalogue }
        if ($caseItem.History) { $payload.history = $caseItem.History }
        if ($caseItem.Context) { $payload.context = $caseItem.Context }
        $body = $payload | ConvertTo-Json -Depth 10
        $reply = Invoke-RestMethod -Uri "$($BaseUrl.TrimEnd('/'))/api/ai/chat" -Method Post -Headers $headers -ContentType 'application/json; charset=utf-8' -Body $body -TimeoutSec 45
        if ($reply.status -ne $caseItem.Status) { throw "Trạng thái nhận được: $($reply.status), cần: $($caseItem.Status)" }
        if ($caseItem.ExpectedText -and -not $reply.reply.Contains($caseItem.ExpectedText)) { throw 'Câu trả lời thiếu thông tin cần kiểm tra.' }
        if ($reply.status -ne 'ANSWER' -and ($reply.places.Count -ne 0 -or $null -ne $reply.itinerary)) { throw 'Trạng thái thiếu dữ liệu phải có places rỗng và itinerary null.' }
        if ($caseItem.Ids) {
            if ($reply.places.Count -eq 0) { throw 'Chưa có địa điểm trong phản hồi.' }
            foreach ($place in $reply.places) {
                if ($place.id -notin $caseItem.Ids) { throw 'ID ngoài tập địa điểm mong đợi.' }
                if ($null -ne $place.giaVe) { throw 'Giá vé mẫu phải giữ trạng thái chưa có dữ liệu.' }
            }
        }
        if ($caseItem.Plan) {
            if ($null -eq $reply.itinerary -or $reply.itinerary.days.Count -ne 1 -or
                $reply.itinerary.startDate -ne $startDate -or $reply.itinerary.endDate -ne $startDate) { throw 'Ngày lịch trình chưa khớp.' }
            $stopIds = @($reply.itinerary.days[0].stops | ForEach-Object { $_.placeId })
            if ($stopIds.Count -ne 2 -or 1 -notin $stopIds -or 3 -notin $stopIds) { throw 'Lịch trình cần hai địa điểm đã yêu cầu.' }
        }
        Write-Host "PASS $($caseItem.Name)"
        @{case=$caseItem.Name;passed=$true;status=$reply.status}
    } catch {
        Write-Host "FAIL $($caseItem.Name): $($_.Exception.Message)"
        @{case=$caseItem.Name;passed=$false;reason=$_.Exception.Message}
    }
}
$targetDir = Join-Path $PSScriptRoot 'target'
New-Item -ItemType Directory -Path $targetDir -Force | Out-Null
@{runAt=(Get-Date).ToString('o');results=@($results)} | ConvertTo-Json -Depth 8 |
    Set-Content -LiteralPath (Join-Path $targetDir 'phase5-smoke.json') -Encoding utf8
if (@($results | Where-Object { -not $_.passed }).Count -gt 0) { throw 'Có tình huống chưa đạt. Xem target/phase5-smoke.json.' }
Write-Host 'Đạt cả 8 tình huống kiểm tra AI.'
