<#
T-Agent konumlandırma verisi toplayıcı (Windows 11, Türkçe arayüz).

Ne yapar: Not Defteri, Dosya Gezgini, Hesap Makinesi, Paint ve Ayarlar'ın birkaç
sayfasını sırayla açar; her ekranın görüntüsünü alır ve UI Automation ağacındaki
görünür öğelerin adını, türünü ve kutusunu kaydeder. Hiçbir şeye tıklamaz, yazı
yazmaz, internete bir şey göndermez. Çıktı yalnızca bu bilgisayarda kalır:
  Masaüstü\T-Agent-Veri\<tarih>\  (images\*.png ve uia.jsonl)

Çalıştırma: bu dosyaya sağ tıkla > "PowerShell ile çalıştır". Toplama sırasında
fare ve klavyeye dokunmayın (yaklaşık 2-3 dakika). Kişisel dosya ya da mesaj
içeren pencereleri önceden kapatın; ekran görüntüleri tüm ekranı içerir.
#>
param([int]$Bekle = 2500)
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName UIAutomationClient, UIAutomationTypes, System.Windows.Forms, System.Drawing
Add-Type @"
using System; using System.Runtime.InteropServices;
public static class W {
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
  [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int c);
}
"@
[W]::SetProcessDPIAware() | Out-Null

$kok = Join-Path ([Environment]::GetFolderPath("Desktop")) ("T-Agent-Veri\" + (Get-Date -Format "yyyyMMdd_HHmmss"))
New-Item -ItemType Directory -Force -Path (Join-Path $kok "images") | Out-Null
$jsonl = Join-Path $kok "uia.jsonl"
$ekran = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
$T = [System.Windows.Automation.ControlType]
$turler = @{
  $T::Button.Id = "button"; $T::MenuItem.Id = "menuitem"; $T::TabItem.Id = "tab"; $T::ListItem.Id = "item";
  $T::Hyperlink.Id = "link"; $T::Edit.Id = "input"; $T::CheckBox.Id = "checkbox"; $T::ComboBox.Id = "combobox";
  $T::TreeItem.Id = "item"; $T::RadioButton.Id = "radio"; $T::SplitButton.Id = "button"; $T::MenuBar.Id = "menu";
  $T::DataItem.Id = "item"; $T::Slider.Id = "slider"; $T::Text.Id = "text"
}
$sayac = 0

function Kaydet([string]$etiket) {
  Start-Sleep -Milliseconds $Bekle
  $h = [W]::GetForegroundWindow()
  if ($h -eq [IntPtr]::Zero) { return }
  $kok_el = [System.Windows.Automation.AutomationElement]::FromHandle($h)
  $script:sayac++
  $ad = "{0:D3}_{1}.png" -f $script:sayac, $etiket
  $bmp = New-Object System.Drawing.Bitmap $ekran.Width, $ekran.Height
  $g = [System.Drawing.Graphics]::FromImage($bmp)
  $g.CopyFromScreen($ekran.Location, [System.Drawing.Point]::Empty, $ekran.Size)
  $bmp.Save((Join-Path $kok "images\$ad"), [System.Drawing.Imaging.ImageFormat]::Png)
  $g.Dispose(); $bmp.Dispose()
  $ogeler = $kok_el.FindAll([System.Windows.Automation.TreeScope]::Descendants, [System.Windows.Automation.Condition]::TrueCondition)
  $n = 0
  foreach ($e in $ogeler) {
    try {
      $c = $e.Current
      if ($c.IsOffscreen -or -not $turler.ContainsKey($c.ControlType.Id)) { continue }
      $r = $c.BoundingRectangle
      if ($r.IsEmpty -or $r.Width -lt 4 -or $r.Height -lt 4) { continue }
      $x1 = [math]::Max(0, $r.Left - $ekran.Left); $y1 = [math]::Max(0, $r.Top - $ekran.Top)
      $x2 = [math]::Min($ekran.Width, $r.Right - $ekran.Left); $y2 = [math]::Min($ekran.Height, $r.Bottom - $ekran.Top)
      if ($x2 - $x1 -lt 4 -or $y2 - $y1 -lt 4) { continue }
      $satir = [ordered]@{
        image = "images/$ad"; app = $etiket; name = $c.Name; kind = $turler[$c.ControlType.Id];
        automation_id = $c.AutomationId; help = $c.HelpText; bbox = @([int]$x1, [int]$y1, [int]$x2, [int]$y2);
        screen = @($ekran.Width, $ekran.Height)
      }
      Add-Content -Path $jsonl -Value ($satir | ConvertTo-Json -Compress) -Encoding UTF8
      $n++
    } catch { }
  }
  Write-Host ("{0}: {1} öğe" -f $ad, $n)
}

function Ac([string]$komut, [string]$etiket, [string[]]$tuslar = @()) {
  Start-Process $komut | Out-Null
  Start-Sleep -Milliseconds ($Bekle + 1500)
  Kaydet $etiket
  foreach ($t in $tuslar) {
    [System.Windows.Forms.SendKeys]::SendWait($t)
    Kaydet ($etiket + "_" + ($t -replace '[^a-zA-Z0-9]', 'k'))
    [System.Windows.Forms.SendKeys]::SendWait("{ESC}")
  }
}

Write-Host "Toplama başlıyor. Fare ve klavyeye dokunmayın..." -ForegroundColor Yellow
# Menü açmak için yalnızca Alt+harf ve ESC kullanılır; hiçbir öğeye tıklanmaz.
Ac "notepad.exe" "notdefteri" @("%d", "%g")
Ac "explorer.exe" "gezgin"
Ac "calc.exe" "hesapmakinesi"
Ac "mspaint.exe" "paint"
foreach ($s in @("ms-settings:", "ms-settings:display", "ms-settings:sound", "ms-settings:network", "ms-settings:bluetooth",
                 "ms-settings:personalization", "ms-settings:appsfeatures", "ms-settings:dateandtime", "ms-settings:easeofaccess",
                 "ms-settings:privacy", "ms-settings:windowsupdate", "ms-settings:about")) {
  Ac $s ("ayarlar_" + ($s -replace 'ms-settings:', '' -replace '^$', 'ana'))
}
[System.Windows.Forms.SendKeys]::SendWait("^{ESC}")  # Başlat menüsü
Kaydet "baslat"
[System.Windows.Forms.SendKeys]::SendWait("{ESC}")

Write-Host "`nBitti: $kok" -ForegroundColor Green
Write-Host "Açılan pencereleri kapatabilirsiniz. Klasörü paylaşmadan önce görüntülere göz atın."
Read-Host "Kapatmak için Enter"
