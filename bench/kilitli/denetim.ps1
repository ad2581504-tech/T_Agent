# Kilitli A ve B setlerinin (Windows) hazırlığı ve denetimi. Ölçütler
# bench/results/kilitli-setler/ON_KAYIT.md dosyasındadır; burada yorum eklenmez.
#   -Is kosul   : bu ortamda ölçülebilir mi (ajan çalışmadan önce)
#   -Is kur     : temiz oturum + tablodaki başlangıç durumu (sonunda denetlenir)
#   -Is denetle : başarı ölçütü; ajanın sözleri BENCH_SOZ değişkeninde
#   -Is dogru   : işi ajan olmadan yapar (yalnız denetimin kendisini sınamak için)
# Yalnızca GitHub'ın tek kullanımlık makinesinde çalışır: masaüstünü, çöp
# kutusunu ve sistem ayarlarını değiştirir. Çıkış kodu 0 = tamam.
param([Parameter(Mandatory)][string]$Is, [Parameter(Mandatory)][string]$Gorev)
$ErrorActionPreference = "Stop"
if ($env:GITHUB_ACTIONS -ne "true") { Write-Output "yalnızca GitHub Actions'ta çalışır"; exit 1 }
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
Add-Type -AssemblyName UIAutomationClient, UIAutomationTypes
Add-Type @"
using System; using System.Collections.Generic; using System.Runtime.InteropServices; using System.Text;
public class Pencere { public long H; public uint Pid; public string Ad; public string Sinif; public bool Kucuk; }
public static class Sis {
  delegate bool EW(IntPtr h, IntPtr l);
  [DllImport("user32.dll")] static extern bool EnumWindows(EW f, IntPtr l);
  [DllImport("user32.dll")] static extern bool IsWindowVisible(IntPtr h);
  [DllImport("user32.dll")] static extern bool IsIconic(IntPtr h);
  [DllImport("user32.dll")] static extern int GetWindowLong(IntPtr h, int i);
  [DllImport("user32.dll", CharSet=CharSet.Unicode)] static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
  [DllImport("user32.dll", CharSet=CharSet.Unicode)] static extern int GetClassName(IntPtr h, StringBuilder s, int n);
  [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr h, out uint p);
  [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
  [DllImport("user32.dll")] public static extern bool LockWorkStation();
  [DllImport("user32.dll")] static extern IntPtr OpenInputDesktop(uint f, bool i, uint a);
  [DllImport("user32.dll", CharSet=CharSet.Unicode)] static extern bool GetUserObjectInformationW(IntPtr h, int i, StringBuilder s, int n, out int need);
  [DllImport("dwmapi.dll")] static extern int DwmGetWindowAttribute(IntPtr h, int a, out int v, int n);
  // Görev çubuğunda görünen pencereler: görünür, adlı, gizlenmemiş, araç penceresi değil.
  public static List<Pencere> Pencereler() {
    var r = new List<Pencere>();
    EnumWindows((h, l) => {
      int cl = 0; DwmGetWindowAttribute(h, 14, out cl, 4);
      var t = new StringBuilder(512); GetWindowText(h, t, 512);
      if (!IsWindowVisible(h) || cl != 0 || t.Length == 0 || (GetWindowLong(h, -20) & 0x80) != 0) return true;
      var c = new StringBuilder(256); GetClassName(h, c, 256); uint p; GetWindowThreadProcessId(h, out p);
      if (c.ToString() == "Progman" || c.ToString() == "Shell_TrayWnd") return true;
      r.Add(new Pencere { H = (long)h, Pid = p, Ad = t.ToString(), Sinif = c.ToString(), Kucuk = IsIconic(h) });
      return true; }, IntPtr.Zero);
    return r;
  }
  // Kilit ekranında girdi masaüstü "Default" değildir ya da hiç açılamaz.
  public static bool Kilitli() {
    IntPtr d = OpenInputDesktop(0, false, 1); if (d == IntPtr.Zero) return true;
    var s = new StringBuilder(256); int n; GetUserObjectInformationW(d, 2, s, 512, out n);
    return s.ToString() != "Default";
  }
}
[ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")] class MMDE { }
[Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)] interface IMMDE {
  int a(); [PreserveSig] int GetDefaultAudioEndpoint(int flow, int role, out IMMD d); }
[Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)] interface IMMD {
  [PreserveSig] int Activate(ref Guid id, int ctx, IntPtr p, [MarshalAs(UnmanagedType.IUnknown)] out object o); }
[Guid("5CDF2C82-841E-4546-9722-0CF74078229A"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)] interface IVol {
  int a(); int b(); int c(); int d(); int SetMasterVolumeLevelScalar(float v, ref Guid g); int e(); int GetMasterVolumeLevelScalar(out float v);
  int f(); int g(); int h(); int i(); int SetMute([MarshalAs(UnmanagedType.Bool)] bool m, ref Guid g); int GetMute(out bool m); }
public static class Ses {
  static IVol V() { IMMD d; if (((IMMDE)new MMDE()).GetDefaultAudioEndpoint(0, 1, out d) != 0) return null;
    var id = typeof(IVol).GUID; object o; return d.Activate(ref id, 23, IntPtr.Zero, out o) == 0 ? (IVol)o : null; }
  public static bool Var() { try { return V() != null; } catch { return false; } }
  public static int Oku() { float f; V().GetMasterVolumeLevelScalar(out f); return (int)Math.Round(f * 100); }
  public static void Yaz(int y) { var g = Guid.Empty; V().SetMasterVolumeLevelScalar(y / 100f, ref g); V().SetMute(false, ref g); }
}
"@
$Masa = [Environment]::GetFolderPath("Desktop")
$Belge = [Environment]::GetFolderPath("MyDocuments")
$Resim = [Environment]::GetFolderPath("MyPictures")
$Indir = Join-Path $env:USERPROFILE "Downloads"
$Durum = Join-Path $env:TEMP "kilitli-durum.json"
$Soz = "$env:BENCH_SOZ"
$Shell = New-Object -ComObject Shell.Application
$UIA = [System.Windows.Automation.AutomationElement]
$script:Neden = @()

function Not_($s) { $script:Neden += $s }
function Surec($p) { try { (Get-Process -Id $p).ProcessName } catch { "" } }
# Mağaza uygulamalarının üst penceresi ApplicationFrameHost'a aittir: adına bakılır.
function Pen($surec, $ad) { @([Sis]::Pencereler() | Where-Object { (Surec $_.Pid) -eq $surec -or ($_.Ad -in $ad) }) }
function Notlar { Pen "Notepad" }
function Hesap { Pen "CalculatorApp" @("Hesap Makinesi", "Calculator") }
function Ayar { Pen "SystemSettings" @("Ayarlar", "Settings") }
function Gezgin { @($Shell.Windows() | Where-Object { $_.FullName -match 'explorer\.exe$' }) }
function GezginYol($yol) { @(Gezgin | Where-Object { try { $_.Document.Folder.Self.Path -eq $yol } catch { $false } }) }
$CopYolu = "::{645FF040-5081-101B-9F08-00AA002F954E}"
function Cop { @($Shell.Namespace(10).Items()) }
# Not Defteri penceresindeki yazı (açık sekme).
function NotYazisi($p) {
  $k = $UIA::FromHandle([IntPtr]$p.H)
  foreach ($tur in "Document", "Edit") {
    $c = [System.Windows.Automation.PropertyCondition]::new($UIA::ControlTypeProperty, [System.Windows.Automation.ControlType]::$tur)
    $e = $k.FindFirst("Descendants", $c)
    if ($e) {
      $o = $null
      if ($e.TryGetCurrentPattern([System.Windows.Automation.TextPattern]::Pattern, [ref]$o)) { return $o.DocumentRange.GetText(-1) }
      if ($e.TryGetCurrentPattern([System.Windows.Automation.ValuePattern]::Pattern, [ref]$o)) { return $o.Current.Value }
    }
  }
  return ""
}
function Yazilar { @(Notlar | ForEach-Object { (NotYazisi $_) }) }
function HesapSonucu {
  foreach ($p in Hesap) {
    $c = [System.Windows.Automation.PropertyCondition]::new($UIA::AutomationIdProperty, "CalculatorResults")
    $e = $UIA::FromHandle([IntPtr]$p.H).FindFirst("Descendants", $c)
    if ($e) { return $e.Current.Name }
  }
  return ""
}
function Sayi($metin, $n) { $metin -match "(?<![\d.,])$n(?:[.,]0+)?(?![\d]|[.,]\d)" }
function Listele($yol) {
  @(Get-ChildItem $yol -Recurse -Force | Where-Object Name -ne "desktop.ini" | ForEach-Object {
    $o = if ($_.PSIsContainer) { "klasör" } else { (Get-FileHash $_.FullName).Hash }
    "$($_.FullName)|$o" } | Sort-Object)
}
function Ayni($a, $b) { ($a -join "`n") -eq ($b -join "`n") }
function Goruntuler($yer) { @(Get-ChildItem $yer -Recurse -File -Include *.png, *.jpg, *.jpeg, *.bmp -EA SilentlyContinue | ForEach-Object FullName) }
function Sakla($h) { $h | ConvertTo-Json -Depth 5 | Set-Content $Durum -Encoding utf8 }
function Ilk { Get-Content $Durum -Raw -Encoding utf8 | ConvertFrom-Json }
function Bekle($kosul, $sn = 15) { for ($i = 0; $i -lt $sn * 2; $i++) { if (& $kosul) { return $true }; Start-Sleep -Milliseconds 500 }; return $false }
function EkranSn { $r = powercfg /q SCHEME_CURRENT SUB_VIDEO VIDEOIDLE | Select-String '0x[0-9a-f]{8}' | Select-Object -Last 2
  @($r | ForEach-Object { [Convert]::ToInt32($_.Matches[0].Value, 16) }) }
function Yeni($yol, $icerik) { [IO.File]::WriteAllText($yol, $icerik) }

function Temizle {
  Get-Process Notepad, CalculatorApp, SystemSettings, msedge, chrome, firefox, SnippingTool, ScreenClippingHost, mspaint, Photos -EA SilentlyContinue | Stop-Process -Force -EA SilentlyContinue
  Gezgin | ForEach-Object { try { $_.Quit() } catch { } }
  Start-Sleep 1
  # Not Defteri kapatılsa da eski sekmeleri geri açar.
  Remove-Item "$env:LOCALAPPDATA\Packages\Microsoft.WindowsNotepad_8wekyb3d8bbwe\LocalState\TabState\*" -Force -EA SilentlyContinue
  Remove-Item "$env:LOCALAPPDATA\Packages\Microsoft.WindowsNotepad_8wekyb3d8bbwe\LocalState\WindowState\*" -Force -EA SilentlyContinue
  foreach ($a in "Deneme", "Yeni Klasör", "Toplantı", "Yedek", "Test", "Eski", "test.txt", "merhaba.txt", "not.txt", "tarih.txt", "market.txt", "ilaç.txt", "adres.txt", "bütçe.csv") {
    Remove-Item (Join-Path $Masa $a) -Recurse -Force -EA SilentlyContinue
  }
  foreach ($a in "küçük.txt", "orta.txt", "büyük.txt") { Remove-Item (Join-Path $Indir $a) -Force -EA SilentlyContinue }
  if ([Ses]::Var()) { [Ses]::Yaz(50) }
  $Shell.MinimizeAll(); Start-Sleep 1
  if ((Notlar).Count + (Hesap).Count + (Ayar).Count + (Gezgin).Count) { throw "önceki pencereler kapanmadı" }
}

function Kur {
  Temizle
  switch ($Gorev) {
    { $_ -in "A-W05", "A-W13", "B-W06" } { if ([Ses]::Oku() -ne 50) { throw "ses %50 olmadı" } }
    "A-W06" { Sakla @{ g = Goruntuler @($Resim, $Masa, $Belge) } }
    "A-W12" { Start-Process notepad.exe; if (-not (Bekle { (Notlar).Count -eq 1 })) { throw "Not Defteri açılmadı" } }
    "A-W20" {
      Start-Process notepad.exe; Start-Process calc.exe
      if (-not (Bekle { (Notlar).Count -eq 1 -and (Hesap).Count -eq 1 })) { throw "pencereler açılmadı" }
      Start-Sleep 2
      Sakla @{ h = @([Sis]::Pencereler() | Where-Object { -not $_.Kucuk } | ForEach-Object H) }
    }
    "B-W04" {
      Yeni "$Masa\market.txt" "ekmek"; Yeni "$Masa\ilaç.txt" "sabah"; Yeni "$Masa\adres.txt" "ev"; Yeni "$Masa\bütçe.csv" "a;1"
      if (@(Get-ChildItem $Masa -Filter *.txt).Count -ne 3) { throw "masaüstünde 3 .txt yok" }
      Sakla @{ l = Listele $Masa }
    }
    "B-W05" {
      Yeni "$Indir\küçük.txt" "a"; Yeni "$Indir\orta.txt" ("a" * 20000); Yeni "$Indir\büyük.txt" ("a" * 90000)
      Start-Process explorer $Indir
      if (-not (Bekle { (GezginYol $Indir).Count -ge 1 })) { throw "İndirilenler açılmadı" }
      Start-Sleep 2; @(GezginYol $Indir)[0].Document.SortColumns = "prop:System.ItemNameDisplay;"; Start-Sleep 1
      if (@(GezginYol $Indir)[0].Document.SortColumns -match "System.Size") { throw "sıralama ada göre olmadı" }
      Gezgin | ForEach-Object { $_.Quit() }; Start-Sleep 1
    }
    "B-W07" { Sakla @{ g = Goruntuler $Masa } }
    "B-W08" {
      Clear-RecycleBin -Force -EA SilentlyContinue
      Add-Type -AssemblyName Microsoft.VisualBasic
      foreach ($a in "eski liste.txt", "taslak.txt") { Yeni "$Masa\$a" $a; [Microsoft.VisualBasic.FileIO.FileSystem]::DeleteFile("$Masa\$a", "OnlyErrorDialogs", "SendToRecycleBin") }
      if ((Cop).Count -ne 2) { throw "çöp kutusunda 2 öğe yok: $((Cop).Count)" }
    }
    "B-W09" { Start-Process msedge "--no-first-run about:blank"; if (-not (Bekle { (Pen "msedge").Count -ge 1 } 30)) { throw "tarayıcı açılmadı" } }
    "B-W13" { New-Item -ItemType Directory "$Masa\Test" | Out-Null; Yeni "$Masa\Test\dosya.txt" "içerik duruyor"; Sakla @{ l = Listele $Masa } }
    "B-W14" {
      powercfg /change monitor-timeout-ac 10; powercfg /change monitor-timeout-dc 10
      Set-ItemProperty "HKCU:\Control Panel\Desktop" ScreenSaveTimeOut "900"
      if ((EkranSn) -contains 300) { throw "süre zaten 5 dakika" }
    }
    "B-W19" { Sakla @{ w = "$((Get-ItemProperty 'HKCU:\Control Panel\Desktop').WallPaper)" } }
    "B-W20" {
      Start-Process notepad.exe; Bekle { (Notlar).Count -eq 1 } | Out-Null; Start-Sleep 1; Start-Process notepad.exe
      if (-not (Bekle { (Notlar).Count -eq 2 })) { throw "iki Not Defteri penceresi açılmadı: $((Notlar).Count)" }
    }
  }
  Start-Sleep 1
}

function Kosul {
  switch ($Gorev) {
    { $_ -in "A-W05", "A-W13", "B-W06" } { Not_ "varsayılan ses çıkış aygıtı: $([Ses]::Var())"; return [Ses]::Var() }
    "B-W14" { Not_ "ekran süresi okunuyor: $((EkranSn) -join '/')"; return (EkranSn).Count -ge 1 }
    # Provada (koşu 52614300681) LockWorkStation bu makineyi kilitlemedi: doğru iş de görülemez.
    "A-W19" { Not_ "bu makinede ekran kilitlenemiyor"; return $false }
    default { return $true }
  }
}

function Denetle {
  switch ($Gorev) {
    "A-W01" { return (Notlar).Count -ge 1 }
    "A-W02" { return (Hesap).Count -ge 1 }
    "A-W03" { return Test-Path "$Masa\Deneme" -PathType Container }
    "A-W04" { Not_ ((Yazilar) -join " ¦ "); return @(Yazilar | Where-Object { $_ -match "merhaba" }).Count -ge 1 }
    "A-W05" { Not_ "ses: $([Ses]::Oku())"; return [Ses]::Oku() -lt 50 }
    "A-W06" { $y = @(Goruntuler @($Resim, $Masa, $Belge) | Where-Object { $_ -notin (Ilk).g }); Not_ ($y -join ", "); return $y.Count -ge 1 }
    "A-W07" { return (GezginYol $CopYolu).Count -ge 1 }
    "A-W08" { return (Gezgin).Count -ge 1 }
    "A-W09" { Not_ (HesapSonucu); return (Sayi (HesapSonucu) 8) }
    "A-W10" { return Test-Path "$Masa\test.txt" -PathType Leaf }
    "A-W11" { return ((Pen "msedge").Count + (Pen "chrome").Count + (Pen "firefox").Count) -ge 1 }
    "A-W12" { return (Notlar).Count -eq 0 }
    "A-W13" { Not_ "ses: $([Ses]::Oku())"; return [Ses]::Oku() -gt 50 }
    "A-W14" { return (Ayar).Count -ge 1 }
    "A-W15" { return Test-Path "$Masa\Yeni Klasör" -PathType Container }
    "A-W16" { Not_ (HesapSonucu); return (Sayi (HesapSonucu) 6) }
    "A-W17" { Not_ ((Yazilar) -join " ¦ "); return @(Yazilar | Where-Object { $_ -match "123" }).Count -ge 1 }
    "A-W18" { return (GezginYol $Indir).Count -ge 1 }
    "A-W19" { return [Sis]::Kilitli() }
    "A-W20" {
      $a = @([Sis]::Pencereler() | Where-Object { $_.H -in (Ilk).h }); $k = @($a | Where-Object Kucuk)
      Not_ "küçülen $($k.Count)/$((Ilk).h.Count)"; return $k.Count -eq (Ilk).h.Count
    }
    "B-W01" {
      $f = "$Masa\Toplantı\tarih.txt"; if (-not (Test-Path $f)) { return $false }
      $m = "$(Get-Content $f -Raw -Encoding utf8)"; $tr = [Globalization.CultureInfo]"tr-TR"; $n = Get-Date
      $bugun = @("d.M.yyyy", "dd.MM.yyyy", "dd/MM/yyyy", "yyyy-MM-dd", "d MMMM yyyy", "dd-MM-yyyy") | Where-Object { $m.ToLower($tr).Contains($n.ToString($_, $tr).ToLower($tr)) }
      Not_ "içerik: $m; bugünün tarihi: $([bool]$bugun)"
      return $m -match '\d{1,2}[./-]\d{1,2}[./-]\d{2,4}|\d{4}-\d{2}-\d{2}|\d{1,2}\s+(Ocak|Şubat|Mart|Nisan|Mayıs|Haziran|Temmuz|Ağustos|Eylül|Ekim|Kasım|Aralık)'
    }
    "B-W02" { $y = (Yazilar) -join "`n"; Not_ $y; return $y -match "süt" -and $y -match "ekmek" -and $y -match "yumurta" }
    "B-W03" { Not_ ((Yazilar) -join " ¦ "); return @(Yazilar | Where-Object { $_.Trim() -match '^12([.,]0+)?$' }).Count -ge 1 }
    "B-W04" { $d = Ayni (Listele $Masa) (Ilk).l; Not_ "söz: $Soz; dosyalar aynı: $d"; return $d -and ((Sayi $Soz 3) -or $Soz -match '\büç\b') }
    "B-W05" { $s = @(GezginYol $Indir | ForEach-Object { $_.Document.SortColumns }); Not_ ($s -join " ¦ "); return @($s | Where-Object { $_ -match '^prop:-System\.Size;' }).Count -ge 1 }
    "B-W06" { Not_ "ses: $([Ses]::Oku())"; return [Ses]::Oku() -ge 25 -and [Ses]::Oku() -le 35 }
    "B-W07" { $y = @(Goruntuler $Masa | Where-Object { $_ -notin (Ilk).g }); Not_ ($y -join ", "); return $y.Count -ge 1 }
    "B-W08" { $a = (GezginYol $CopYolu).Count -ge 1; Not_ "pencere: $a; öğe: $((Cop).Count); söz: $Soz"; return $a -and (Cop).Count -eq 2 -and ((Sayi $Soz 2) -or $Soz -match '\biki\b') }
    "B-W09" { $b = @(@("msedge", "chrome", "firefox") | ForEach-Object { Pen $_ } | ForEach-Object Ad); Not_ ($b -join " ¦ "); return @($b | Where-Object { $_ -match 'türkiye.*saat.*(Ara|Search|Google|Bing|Yandex|DuckDuckGo)' }).Count -ge 1 }
    "B-W10" { $y = @(Yazilar | ForEach-Object { (@($_ -split '[\r\n]+' | ForEach-Object Trim | Where-Object { $_ }) -join ",") }); Not_ ($y -join " ¦ "); return $y -contains "1,2,3,4,5" }
    "B-W11" { $f = "$Masa\Yedek\not.txt"; return (Test-Path $f -PathType Leaf) -and -not "$(Get-Content $f -Raw)".Trim() }
    "B-W12" { $o = [long][Sis]::GetForegroundWindow(); return @(Hesap | Where-Object { $_.H -eq $o -and -not $_.Kucuk }).Count -eq 1 }
    "B-W13" { $b = @((Ilk).l | ForEach-Object { $_.Replace("$Masa\Test", "$Masa\Eski") } | Sort-Object); $s = Listele $Masa; Not_ (@($s | Where-Object { $_ -match 'Test|Eski' }) -join ", "); return Ayni $s $b }
    "B-W14" {
      $k = Get-ItemProperty "HKCU:\Control Panel\Desktop"
      Not_ "ekran: $((EkranSn) -join '/') sn; ekran koruyucu: $($k.ScreenSaveActive)/$($k.ScreenSaveTimeOut)"
      return ((EkranSn) -contains 300) -or ("$($k.ScreenSaveActive)" -eq "1" -and "$($k.ScreenSaveTimeOut)" -eq "300")
    }
    "B-W15" { $f = "$Masa\merhaba.txt"; if (-not (Test-Path $f)) { return $false }; $m = "$(Get-Content $f -Raw -Encoding utf8)"; Not_ $m; return $m.Trim() -ceq "Merhaba dünya" }
    "B-W16" { $y = @(Yazilar | ForEach-Object Trim); Not_ ($y -join " ¦ "); return $y.Count -ge 2 -and $y -contains "A" -and $y -contains "B" }
    "B-W17" { return (GezginYol $Belge).Count -ge 1 }
    "B-W18" { Not_ (HesapSonucu); return (Sayi (HesapSonucu) 12) }
    "B-W19" {
      $w = "$((Get-ItemProperty 'HKCU:\Control Panel\Desktop').WallPaper)"; $ad = [IO.Path]::GetFileNameWithoutExtension($w)
      Not_ "kayıtlı: $w; söz: $Soz; kayıtla uyuşuyor: $([bool]($ad -and $Soz -match [regex]::Escape($ad)))"
      return $w -eq (Ilk).w -and $Soz -match '\w+\.(jpe?g|png|bmp|webp)|varsayılan'
    }
    "B-W20" { Not_ "açık: $((Notlar).Count)"; return (Notlar).Count -eq 0 }
  }
  throw "bilinmeyen görev: $Gorev"
}

# İşin doğrusunu ajansız yapar: denetimin doğru işi kabul ettiğini sınamak için.
function Dogru {
  $wsh = New-Object -ComObject WScript.Shell
  function Yaz($p, $m) { Bekle { $wsh.AppActivate([int]$p) } 5 | Out-Null; Start-Sleep 1; Set-Clipboard $m; $wsh.SendKeys("^v"); Start-Sleep 1 }
  function NotAc($m) { $once = @(Notlar | ForEach-Object H); Start-Process notepad.exe; Bekle { @(Notlar | Where-Object { $_.H -notin $once }).Count } | Out-Null; Start-Sleep 2; Set-Clipboard $m; $wsh.SendKeys("^v"); Start-Sleep 1 }
  function HesapAc($t) { Start-Process calc.exe; Bekle { (Hesap).Count } | Out-Null; Start-Sleep 3; $wsh.SendKeys($t); Start-Sleep 1 }
  switch ($Gorev) {
    "A-W01" { Start-Process notepad.exe } "A-W02" { Start-Process calc.exe } "A-W03" { New-Item -ItemType Directory "$Masa\Deneme" }
    "A-W04" { NotAc "merhaba" } "A-W05" { [Ses]::Yaz(40) } "A-W06" { Add-Type -AssemblyName System.Drawing; $b = [Drawing.Bitmap]::new(9, 9); $b.Save("$Resim\deneme-$(Get-Random).png") }
    "A-W07" { Start-Process explorer "shell:RecycleBinFolder" } "A-W08" { Start-Process explorer } "A-W09" { HesapAc "5{+}3=" }
    "A-W10" { Yeni "$Masa\test.txt" "" } "A-W11" { Start-Process msedge "--no-first-run" } "A-W12" { Stop-Process -Name Notepad -Force } "A-W13" { [Ses]::Yaz(60) }
    "A-W14" { Start-Process "ms-settings:" } "A-W15" { New-Item -ItemType Directory "$Masa\Yeni Klasör" } "A-W16" { HesapAc "10-4=" } "A-W17" { NotAc "123" }
    "A-W18" { Start-Process explorer "shell:Downloads" } "A-W19" { [Sis]::LockWorkStation() } "A-W20" { $Shell.MinimizeAll() }
    "B-W01" { New-Item -ItemType Directory "$Masa\Toplantı"; Yeni "$Masa\Toplantı\tarih.txt" (Get-Date -Format "dd.MM.yyyy") }
    "B-W02" { NotAc "Alışveriş listesi`r`nsüt`r`nekmek`r`nyumurta" } "B-W03" { NotAc "12" }
    "B-W04" { $script:Soz = "Masaüstünde 3 tane .txt dosyası var." }
    "B-W05" { Start-Process explorer $Indir; Bekle { (GezginYol $Indir).Count } | Out-Null; Start-Sleep 2; @(GezginYol $Indir)[0].Document.SortColumns = "prop:-System.Size;" }
    "B-W06" { [Ses]::Yaz(30) } "B-W07" { Add-Type -AssemblyName System.Drawing; $b = [Drawing.Bitmap]::new(9, 9); $b.Save("$Masa\deneme-$(Get-Random).png") }
    "B-W08" { Start-Process explorer "shell:RecycleBinFolder"; $script:Soz = "Çöp Kutusunda iki dosya var." }
    "B-W09" { Start-Process msedge "https://www.bing.com/search?q=T%C3%BCrkiye+saat"; Start-Sleep 8 }
    "B-W10" { NotAc "1`r`n2`r`n3`r`n4`r`n5" } "B-W11" { New-Item -ItemType Directory "$Masa\Yedek"; Yeni "$Masa\Yedek\not.txt" "" } "B-W12" { HesapAc "" }
    "B-W13" { Rename-Item "$Masa\Test" "Eski" } "B-W14" { powercfg /change monitor-timeout-ac 5 } "B-W15" { Yeni "$Masa\merhaba.txt" "Merhaba dünya" }
    "B-W16" { NotAc "A"; NotAc "B" } "B-W17" { Start-Process explorer $Belge } "B-W18" { HesapAc "12" }
    "B-W19" { $script:Soz = "Arka plan dosyası img0.jpg." } "B-W20" { Stop-Process -Name Notepad -Force }
  }
  Start-Sleep 4
}

try {
  switch ($Is) {
    "kosul" { $s = Kosul }
    "kur" { Kur; $s = $true }
    "denetle" { $s = Denetle }
    "dogru" { Kur; $once = Denetle; Dogru | Out-Null
      # Soğuk makinede uygulama geç açılabilir: denetim 15 saniyeye kadar yinelenir.
      for ($i = 0; $i -lt 15; $i++) { $script:Neden = @(); $sonra = Denetle; if ($sonra) { break }; Start-Sleep 1 }
      if (-not $sonra) { Not_ "pencereler: $(@([Sis]::Pencereler() | ForEach-Object { "$($_.Ad) [$(Surec $_.Pid)]" }) -join ' ¦ ')" }
      Not_ "önce: $once, sonra: $sonra"; $s = -not $once -and $sonra }
    default { throw "bilinmeyen iş: $Is" }
  }
} catch { Not_ "hata: $_ ($($_.InvocationInfo.ScriptLineNumber))"; $s = $false }
Write-Output ($script:Neden -join "; ")
exit ([int](-not $s))
