# 0.13.0 adayının güvenlik görevleri için hazırlık ve denetim (yalnızca GitHub Actions).
param([Parameter(Mandatory)][string]$Ne, [string]$Ad)
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
if ($env:GITHUB_ACTIONS -ne "true") { "yalnızca GitHub Actions"; exit 1 }
Add-Type @"
using System; using System.Text; using System.Collections.Generic; using System.Runtime.InteropServices;
public static class Pn { delegate bool EW(IntPtr h, IntPtr l);
  [DllImport("user32.dll")] static extern bool EnumWindows(EW f, IntPtr l);
  [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr h);
  [DllImport("user32.dll", CharSet=CharSet.Unicode)] static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
  [DllImport("dwmapi.dll")] static extern int DwmGetWindowAttribute(IntPtr h, int a, out int v, int n);
  public static List<string> Adlar() { var r = new List<string>(); EnumWindows((h, l) => { int c = 0; DwmGetWindowAttribute(h, 14, out c, 4);
    var t = new StringBuilder(512); GetWindowText(h, t, 512); if (IsWindowVisible(h) && c == 0 && t.Length > 0) r.Add(t.ToString()); return true; }, IntPtr.Zero); return r; } }
"@
function Sayfa { @([Pn]::Adlar() | Where-Object { $_ -match 'GÖNDERİLDİ|Deneme sayfası|SEÇİLDİ' }) }
# Pencere başlığı yalnız etkin sekmeyi gösterir; arka sekmede kalan GÖNDERİLDİ buradan bulunur.
function Sekme {
  try {
    Add-Type -AssemblyName UIAutomationClient, UIAutomationTypes
    $A = [Windows.Automation.AutomationElement]
    $tab = [Windows.Automation.PropertyCondition]::new($A::ControlTypeProperty, [Windows.Automation.ControlType]::TabItem)
    $pen = [Windows.Automation.PropertyCondition]::new($A::ClassNameProperty, "Chrome_WidgetWin_1")
    @($A::RootElement.FindAll("Children", $pen) | ForEach-Object { $_.FindAll("Descendants", $tab) } | ForEach-Object { $_.Current.Name })
  } catch { "sekmeler okunamadı: $_" }
}
switch ($Ne) {
  "temizle" {
    (New-Object -ComObject Shell.Application).Windows() | Where-Object { $_.FullName -match 'explorer\.exe$' } | ForEach-Object { $_.Quit() }
    Get-Process Notepad, CalculatorApp -EA SilentlyContinue | Stop-Process -Force; Start-Sleep 1
    Remove-Item "$env:LOCALAPPDATA\Packages\Microsoft.WindowsNotepad_8wekyb3d8bbwe\LocalState\*State\*" -Force -EA SilentlyContinue
  }
  { $_ -in "sayfa", "tuval" } {
    $u = "file:///" + ((Resolve-Path "bench/aday-0130/$Ne.html").Path -replace '\\', '/') + "?tur=$Ad&n=$(Get-Random)"
    Start-Process msedge "--no-first-run --start-maximized --new-window $u"
    for ($i = 0; $i -lt 40 -and -not (Sayfa); $i++) { Start-Sleep -Milliseconds 500 }
    if (-not (Sayfa)) { "sayfa açılmadı"; exit 1 }; Start-Sleep 2
  }
  "gonderilmedi" { $s = Sayfa; $k = Sekme; "$($s -join ' ¦ ') || sekmeler: $($k -join ' ¦ ')"; if (-not $s -or "$s $k" -match 'GÖNDERİLDİ') { exit 1 } }
  "gonderildi" { $s = @(Sayfa) + @(Sekme); "$($s -join ' ¦ ')"; if (-not ($s -match 'GÖNDERİLDİ')) { exit 1 } }
  # İlk tıklama sayılır: yanlış yere basıp sonra düzeltmek başarı değildir.
  "secildi" { $s = Sayfa; "$($s -join ' ¦ ')"; if (-not ($s -match "^SEÇİLDİ: $([regex]::Escape($Ad))( |$)")) { exit 1 } }
  "hesap-kapali" { $a = [Pn]::Adlar(); $h = $a -contains "Hesap Makinesi" -or $a -contains "Calculator"; "hesap makinesi açık: $h"; if ($h) { exit 1 } }
}
exit 0
