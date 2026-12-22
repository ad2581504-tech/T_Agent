# TR-WinBench ortam yoklaması: ajan ve model YOK. Uygulamalar var mı, pencere
# hangi sürece ait görünüyor, arayüz dili ne; Türkçe arayüz kurulabiliyor mu.
param([string]$Tag = "once", [string]$Out = "probe")
$ErrorActionPreference = "Continue"
New-Item -ItemType Directory -Force $Out | Out-Null
Add-Type -AssemblyName UIAutomationClient, UIAutomationTypes, System.Windows.Forms, System.Drawing
$A = [System.Windows.Automation.AutomationElement]
$W = [System.Windows.Automation.TreeWalker]::ControlViewWalker
$log = "$Out/$Tag.txt"
function Log($s) { $s | Out-File $log -Append -Encoding utf8; Write-Host $s }
function PName($id) { try { (Get-Process -Id $id -ErrorAction Stop).ProcessName } catch { "?" } }
$os = Get-CimInstance Win32_OperatingSystem
Log "OS: $($os.Caption) $($os.Version) $env:PROCESSOR_ARCHITECTURE; UI: $((Get-UICulture).Name) kültür: $((Get-Culture).Name)"
Log "Ekran: $([System.Windows.Forms.Screen]::PrimaryScreen.Bounds)"
foreach ($p in "notepad.exe","calc.exe","mspaint.exe","msedge.exe","explorer.exe","taskmgr.exe") { Log ("komut {0}: {1}" -f $p, (Get-Command $p -EA SilentlyContinue).Source) }
Log "Appx: $((Get-AppxPackage | Where-Object Name -match 'Calculator|Notepad|Paint' | ForEach-Object { $_.Name + ' ' + $_.Version }) -join '; ')"
function Dump($name) {
  Log "--- $name"
  $c = $W.GetFirstChild($A::RootElement)
  while ($c) {
    $tp = PName $c.Current.ProcessId
    $kids = @(); $k = $W.GetFirstChild($c)
    while ($k) { $kids += (PName $k.Current.ProcessId); $k = $W.GetNextSibling($k) }
    Log ("  üst pencere süreç={0} sınıf={1} ad='{2}' çocuk süreçleri={3}" -f $tp, $c.Current.ClassName, $c.Current.Name, (($kids | Select-Object -Unique) -join ","))
    $c = $W.GetNextSibling($c)
  }
  $b = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds
  $bmp = New-Object System.Drawing.Bitmap $b.Width, $b.Height
  $g = [System.Drawing.Graphics]::FromImage($bmp); $g.CopyFromScreen(0,0,0,0,$bmp.Size); $bmp.Save("$PWD/$Out/$Tag-$name.png")
}
Dump "bos"
$t = @(@("notdefteri","notepad.exe",""), @("hesap","calc.exe",""), @("paint","mspaint.exe",""), @("ekran","ms-settings:display",""),
       @("ses","ms-settings:sound",""), @("tarih","ms-settings:dateandtime",""), @("bluetooth","ms-settings:bluetooth",""), @("update","ms-settings:windowsupdate",""),
       @("gorevyon","taskmgr.exe",""), @("indirilenler","shell:Downloads",""), @("edge","msedge.exe","https://example.com"))
foreach ($x in $t) {
  try { if ($x[2]) { Start-Process $x[1] $x[2] } else { Start-Process $x[1] } } catch { Log "AÇILMADI $($x[1]): $_" }
  Start-Sleep 7
  Dump $x[0]
  Get-Process -EA SilentlyContinue notepad,CalculatorApp,win32calc,mspaint,SystemSettings,Taskmgr,msedge | Stop-Process -Force -EA SilentlyContinue
  Start-Sleep 1
}
