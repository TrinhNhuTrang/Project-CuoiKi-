param(
    [switch]$SkipBuild,
    [switch]$Background,
    [ValidateRange(10, 300)][int]$StartupTimeoutSeconds = 120,
    [ValidateRange(1, 65535)][int]$Port = 8080,
    [string]$MavenPath,
    [string]$JavaPath
)

$ErrorActionPreference = 'Stop'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$secretFile = Join-Path $repoRoot 'secrets.properties'
$hasSavedKey = (Test-Path -LiteralPath $secretFile) -and
    [bool](Select-String -LiteralPath $secretFile -Pattern '^\s*GEMINI_API_KEY\s*=\s*\S+' -Quiet)

if (-not $JavaPath) {
    $javaFromHome = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' }
    if ($javaFromHome -and (Test-Path -LiteralPath $javaFromHome)) { $JavaPath = $javaFromHome }
    else {
        $installedJava = Get-ChildItem "$env:ProgramFiles/Java/jdk-21*/bin/java.exe" -ErrorAction SilentlyContinue |
            Sort-Object FullName -Descending | Select-Object -First 1
        if ($installedJava) { $JavaPath = $installedJava.FullName }
        else { $JavaPath = (Get-Command java -ErrorAction Stop).Source }
    }
}

Push-Location $PSScriptRoot
try {
    if ($Background) {
        try {
            $existing = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/health" -TimeoutSec 2
        } catch { $existing = $null }
        if ($existing.service -eq 'viethanh-backend' -and $existing.status -eq 'UP') {
            Write-Host "Backend đã sẵn sàng tại http://localhost:$Port. Quay lại ứng dụng và nhấn Thử lại."
            return
        }
        if (Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue) {
            throw "Cổng $Port đang được sử dụng nhưng API Việt Hành chưa phản hồi. Kiểm tra tiến trình đang chạy trước khi khởi động lại."
        }
    }
    if (-not $hasSavedKey -and -not $env:GEMINI_API_KEY) {
        Write-Host 'Chưa cấu hình GEMINI_API_KEY. Danh mục, tài khoản và đồng bộ vẫn sử dụng được.'
    }
    if (-not $SkipBuild) {
        $env:JAVA_HOME = Split-Path (Split-Path $JavaPath -Parent) -Parent
        if (-not $MavenPath) {
            $mavenCommand = Get-Command mvn -ErrorAction SilentlyContinue
            if ($mavenCommand) { $MavenPath = $mavenCommand.Source }
            else {
                $bundledMaven = Get-ChildItem "$env:ProgramFiles/JetBrains/*/plugins/maven/lib/maven3/bin/mvn.cmd" -ErrorAction SilentlyContinue |
                    Sort-Object FullName -Descending | Select-Object -First 1
                if ($bundledMaven) { $MavenPath = $bundledMaven.FullName }
            }
        }
        if (-not $MavenPath) { throw 'Chưa tìm thấy Maven. Truyền -MavenPath tới mvn.cmd hoặc thêm Maven vào PATH.' }
        & $MavenPath -q -DskipTests package
        if ($LASTEXITCODE -ne 0) { throw 'Đóng gói backend thất bại. Dừng bản backend cũ nếu file JAR đang được sử dụng.' }
    }
    $jar = 'target/viethanh-backend-0.0.1-SNAPSHOT-boot.jar'
    if (-not (Test-Path -LiteralPath $jar)) { throw 'Chưa có JAR. Chạy lại không có -SkipBuild.' }
    if ($Background) {
        $logPrefix = if ($Port -eq 8080) { 'backend' } else { "backend-$Port" }
        $stdout = Join-Path $PSScriptRoot "target/$logPrefix.stdout.log"
        $stderr = Join-Path $PSScriptRoot "target/$logPrefix.stderr.log"
        $backend = Start-Process -FilePath $JavaPath -ArgumentList @('-jar', $jar, "--server.port=$Port") `
            -WorkingDirectory $PSScriptRoot -WindowStyle Hidden -PassThru `
            -RedirectStandardOutput $stdout -RedirectStandardError $stderr
        $deadline = (Get-Date).AddSeconds($StartupTimeoutSeconds)
        do {
            $backend.Refresh()
            if ($backend.HasExited) { throw "Backend chưa khởi động được. Xem log: $stdout và $stderr" }
            try { $ready = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/health" -TimeoutSec 2 }
            catch { $ready = $null }
            if ($ready.service -eq 'viethanh-backend' -and $ready.status -eq 'UP') {
                Write-Host "Backend đã sẵn sàng tại http://localhost:$Port. Quay lại ứng dụng và nhấn Thử lại."
                return
            }
            Start-Sleep -Milliseconds 500
        } while ((Get-Date) -lt $deadline)
        throw "Backend đang khởi động lâu. Kiểm tra log trước khi chạy lại: $stdout"
    }
    Write-Host "Khởi động Việt Hành tại http://localhost:$Port. Nhấn Ctrl+C để dừng."
    & $JavaPath -jar $jar "--server.port=$Port"
    if ($LASTEXITCODE -ne 0) { throw 'Backend đã dừng với lỗi. Kiểm tra Java 21 và cổng đang sử dụng.' }
} finally {
    Pop-Location
}
