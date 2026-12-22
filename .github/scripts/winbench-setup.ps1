# TR-WinBench: GitHub'ın Windows 11 sanal makinesini Türkçe arayüzlü, normal
# bir kullanıcı masaüstüne getirir. Windows PowerShell 5.1 ile çalışır.
$ErrorActionPreference = "Continue"
# İlk oturum "gizlilik ayarları" ekranı tüm masaüstünü kaplıyor.
New-Item "HKLM:\SOFTWARE\Policies\Microsoft\Windows\OOBE" -Force | Out-Null
Set-ItemProperty "HKLM:\SOFTWARE\Policies\Microsoft\Windows\OOBE" DisablePrivacyExperience 1 -Type DWord
New-Item "HKLM:\SOFTWARE\Policies\Microsoft\Edge" -Force | Out-Null
Set-ItemProperty "HKLM:\SOFTWARE\Policies\Microsoft\Edge" HideFirstRunExperience 1 -Type DWord

Install-Language tr-TR -CopyToSettings | Out-Host
Set-SystemPreferredUILanguage tr-TR
Set-WinUILanguageOverride tr-TR
Set-WinUserLanguageList tr-TR -Force
Set-Culture tr-TR
Set-ItemProperty "HKCU:\Control Panel\Desktop" -Name PreferredUILanguages -Type MultiString -Value "tr-TR"

# Paint paketi kurulu ama mspaint.exe takma adı bu hesapta yok: paketi kaydet.
Get-AppxPackage -AllUsers Microsoft.Paint | ForEach-Object { Add-AppxPackage -Register "$($_.InstallLocation)\AppxManifest.xml" -DisableDevelopmentMode }
Get-ChildItem "$env:LOCALAPPDATA\Microsoft\WindowsApps" -EA SilentlyContinue | Select-Object Name | Format-Table | Out-Host

Add-Type @"
using System; using System.Runtime.InteropServices;
public class Disp {
  [StructLayout(LayoutKind.Sequential, CharSet=CharSet.Ansi)] public struct DM {
    [MarshalAs(UnmanagedType.ByValTStr, SizeConst=32)] public string name; public short sv, dv, size, extra; public int fields;
    public int x, y, orient, fixedOut; public short color, duplex, yres, tt, collate;
    [MarshalAs(UnmanagedType.ByValTStr, SizeConst=32)] public string form; public short log; public int bpp, w, h, flags, freq, a, b, c, d, e, f, g, i; }
  [DllImport("user32.dll", CharSet=CharSet.Ansi)] static extern int ChangeDisplaySettingsA(ref DM m, int f);
  public static int Set(int w, int h) { DM m = new DM(); m.size = (short)Marshal.SizeOf(typeof(DM)); m.w = w; m.h = h; m.fields = 0x180000; return ChangeDisplaySettingsA(ref m, 0); }
}
"@
"cozunurluk degisimi (0 = tamam): $([Disp]::Set(1920,1080))"

Stop-Process -Name wsl, WWAHost, UserOOBEBroker, CloudExperienceHostBroker, SystemPropertiesPerformance -Force -EA SilentlyContinue
Get-Process | Where-Object Path -match 'OOBE|CloudExperience' | Stop-Process -Force -EA SilentlyContinue
Stop-Process -Name explorer -Force; Start-Sleep 10
if (-not (Get-Process explorer -EA SilentlyContinue)) { Start-Process explorer; Start-Sleep 5 }
(New-Object -ComObject Shell.Application).MinimizeAll()
Start-Sleep 2
