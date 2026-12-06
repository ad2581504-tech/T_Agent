<# 
T_Agent Launcher - TÜBİTAK Bilgisayar Kullanıcısı Ajanı
Bu script uygulamayı doğru ortam değişkenleriyle başlatır.
#>

# Script'in bulunduğu dizine git
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Definition
Set-Location $scriptDir

# .env dosyasını yükle (varsa)
if (Test-Path ".env") {
    Write-Host "📄 .env dosyası yükleniyor..." -ForegroundColor Green
    Get-Content ".env" | ForEach-Object {
        if ($_ -match '^([^#=]+)=(.*)$') {
            $name = $matches[1].Trim()
            $value = $matches[2].Trim()
            [Environment]::SetEnvironmentVariable($name, $value, "Process")
        }
    }
}

# NIM_API_KEY kontrolü
if (-not $env:NIM_API_KEY -or $env:NIM_API_KEY -eq "nvapi-SIZIN_API_ANAHTARINIZ") {
    Write-Host "⚠️  NIM_API_KEY ayarlanmamış!" -ForegroundColor Yellow
    Write-Host "   1. .env.example dosyasını .env olarak kopyalayın" -ForegroundColor Gray
    Write-Host "   2. İçine NVIDIA NIM API anahtarınızı yazın" -ForegroundColor Gray
    Write-Host "   3. https://build.nvidia.com adresinden alabilirsiniz" -ForegroundColor Gray
    Read-Host "Devam etmek için Enter'a basın..."
}

# Tauri exe'sini bul
$exePath = ".\target\release\tubitak-bilgisayar-kullanicisi.exe"
if (-not (Test-Path $exePath)) {
    $exePath = ".\tubitak-bilgisayar-kullanicisi.exe"
}

if (-not (Test-Path $exePath)) {
    Write-Host "❌ Uygulama bulunamadı! Önce 'cd frontend; npm ci; npm run build; cd ..; cargo build --release' çalıştırın." -ForegroundColor Red
    Read-Host "Çıkmak için Enter'a basın..."
    exit 1
}

Write-Host "🚀 T_Agent başlatılıyor..." -ForegroundColor Green
Write-Host "   Kill Switch: Ctrl+Alt+Shift+K" -ForegroundColor Cyan

# Uygulamayı başlat
& $exePath

# Hata kontrolu
if ($LASTEXITCODE -ne 0) {
    Write-Host "❌ Uygulama hata verdi (Exit code: $LASTEXITCODE)" -ForegroundColor Red
    Read-Host "Çıkmak için Enter'a basın..."
}