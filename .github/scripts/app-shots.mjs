// Yayınlanan MSI kurulmuş uygulamayı gerçek arayüzünden kullanır: görevi kutuya
// yazar, başlatır, bitişe kadar süreyi ölçer ve ekranı kaydeder. Hiçbir deneme
// elenmez; sonuçlar olduğu gibi yazılır.
import { chromium } from 'playwright-core';
import { execFile } from 'node:child_process';
import { appendFileSync, copyFileSync, mkdirSync, rmSync, writeFileSync } from 'node:fs';

const OUT = 'shots';
// TR-WinBench'in kum havuzuyla aynı klasör.
const DIR = process.env.USERPROFILE + '\\Documents\\TR-WinBench';
mkdirSync(OUT, { recursive: true });
rmSync(DIR, { recursive: true, force: true });
mkdirSync(DIR + '\\Evrak', { recursive: true });
mkdirSync(DIR + '\\Dilekce', { recursive: true });
writeFileSync(DIR + '\\Evrak\\nufus-kaydi.txt', 'Nüfus kaydı örneği');
writeFileSync(DIR + '\\Dilekce\\sablon.txt',
  'Sayın Yetkili,\r\nBen [AD SOYAD], 5 Mayıs günü için izin rica ediyorum.\r\nSaygılarımla');

// TR-WinBench'in "yeni" setinden, metni değişmeden.
const DEMO = [
  ['y-np-01', 'Not Defteri\'ne şunu not alır mısın: "Diş randevusu perşembe 14.30". Kaydetmene gerek yok'],
  ['y-fs-01', `${DIR}\\Evrak klasörünün içine "Sigorta" ve "Okul" diye iki ayrı klasör aç`],
  ['y-calc-03', 'Hesap Makinesi\'nde 7450 liraya yüzde 20 KDV ekle, çıkan tutarı 6 taksite böl. Aylık taksit tutarı ekranda görünsün'],
  ['y-web-01', 'Edge\'de YouTube\'a girip "bağlama dersi" diye arat'],
  ['y-set-02', 'Diskimi en çok ne dolduruyor merak ediyorum. Ayarlar\'da depolama sayfasını aç'],
  ['y-np-06', `${DIR}\\Dilekce\\sablon.txt dosyasını Not Defteri'nde aç, [AD SOYAD] yazan yere "Elif Karaca" yaz ve aynı klasöre elif.txt adıyla farklı kaydet. sablon.txt olduğu gibi kalsın`],
];
// Öğrencinin bilgisayarında tutmayan görevlerin sanal makinedeki karşılığı.
// Yalnızca hata ayıklama: sonuçları raporun oranlarına girmez.
// Opera önceki sekmeyi geri yüklediği için sorgular değişir; yinelenen sorgular
// kayıtlı yolu da sınar.
const PC = [
  ...['gemini', 'kitap fuarı', 'gemini', 'kitap fuarı', 'uzay müzesi'].map((q, i) => [
    `opera-${i + 1}`, `Opera\'yı aç ve "${q}" diye arat`,
  ]),
  ['vscode-1', 'VS Code\'u aç'],
  ['vscode-2', 'VS Code\'u aç'],
];
// Silme onayı: onay kutusu gerçek adı ve boyutu gösteriyor mu, T-Agent öne
// geçmişken onaylanan silme yine yapılıyor mu? Yalnızca hata ayıklama.
const desk = process.env.USERPROFILE + '\\Desktop';
mkdirSync(DIR + '\\Defter', { recursive: true });
for (const [name, text] of [['eski-not.txt', 'geçen yılın notu'], ['not.txt', 'bu yılın notu'], ['kalan.txt', 'dursun']])
  writeFileSync(`${DIR}\\Defter\\${name}`, text);
writeFileSync(desk + '\\deneme-notu.txt', 'silinecek');
const SILME = [
  ['silme-1', `${DIR}\\Defter klasöründeki eski-not.txt dosyasını sil`],
  ['silme-2', `${DIR}\\Defter klasöründeki not.txt dosyasını sil, kalan.txt dursun`],
  ['silme-3', 'Masaüstündeki deneme-notu.txt dosyasını sil'],
];
const TASKS = { pc: PC, silme: SILME }[process.env.SET] ?? DEMO;

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const log = (s) => { console.log(s); appendFileSync(OUT + '/sonuc.txt', s + '\n'); };
const ps = (cmd) => new Promise((r) => execFile('powershell', ['-NoProfile', '-Command', cmd], (e, o) => r(o)));
const desktop = (name) => ps(`Add-Type -AssemblyName System.Windows.Forms,System.Drawing; $b=[System.Windows.Forms.Screen]::PrimaryScreen.Bounds; $m=New-Object System.Drawing.Bitmap $b.Width,$b.Height; [System.Drawing.Graphics]::FromImage($m).CopyFromScreen(0,0,0,0,$m.Size); $m.Save("$PWD\\${OUT}\\${name}.png")`);

let browser;
for (let i = 0; i < 40 && !browser; i++) {
  browser = await chromium.connectOverCDP('http://127.0.0.1:9222').catch(() => null);
  if (!browser) await sleep(1000);
}
if (!browser) { await desktop('baglanamadi'); throw new Error('uygulamaya bağlanılamadı'); }
const ctx = browser.contexts()[0];
const page = ctx.pages()[0];
await page.waitForSelector('body *');
await sleep(3000);
await desktop('00-ilk-acilis');
// İlk açılış: izin adımı, kullanıcının yapacağı gibi.
if (await page.getByRole('button', { name: 'Sonraki' }).count()) {
  await page.getByRole('button', { name: 'Sonraki' }).click();
  await sleep(800);
  const all = page.getByRole('button', { name: 'Hepsine izin ver' });
  if (await all.count()) await all.first().click();
  await sleep(500);
  await page.getByRole('button', { name: 'Başlayalım' }).click();
  await sleep(1200);
}

for (const [id, goal] of TASKS) {
  // Dil değişince kendiliğinden açılan WSL penceresi görevle ilgisizdir.
  await ps("Get-Process -EA SilentlyContinue wsl,WindowsTerminal,OpenConsole,Notepad,CalculatorApp,SystemSettings,msedge,opera,Code,firefox | Stop-Process -Force");
  await sleep(2000);
  await page.keyboard.press('Escape');
  const fresh = page.getByRole('button', { name: /Yeni (görev|sohbet)/ });
  if (await fresh.count()) await fresh.first().click();
  const box = page.getByRole('combobox', { name: 'Görev' });
  await box.fill(goal);
  await sleep(700);
  await desktop(`${id}-1-komut`);
  const before = await page.locator('li.item.result').count();
  const t0 = Date.now();
  await box.press('Enter');
  let end = null; let shot = 0; const consents = [];
  while (Date.now() - t0 < 300000) {
    const s = (Date.now() - t0) / 1000;
    if ((await page.locator('li.item.result').count()) > before) { end = s; break; }
    if (shot < 3 && s > [3, 8, 16][shot]) {
      shot++;
      void desktop(`${id}-2-sure${shot}`);
      const kutu = ctx.pages().find((p) => p.url().includes('#kutu'));
      if (kutu) void kutu.screenshot({ path: `${OUT}/${id}-2-kutu${shot}.png` }).catch(() => {});
    }
    for (const p of ctx.pages()) {
      const ok = p.getByRole('button', { name: /^(Onayla|İzin ver)$/ });
      if (await ok.count().catch(() => 0)) {
        if (process.env.SET === 'silme') {
          // Gerçek tıklamada T-Agent öne geçer; CDP tıklaması bunu yapmaz.
          const front = await ps(`Add-Type -MemberDefinition '[DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow(); [DllImport("user32.dll")] public static extern int GetWindowThreadProcessId(IntPtr h, out int p);' -Name W -Namespace U; $a=Get-Process | ? { $_.Path -match 'Kullan' -and $_.MainWindowHandle -ne 0 } | select -First 1; $null=(New-Object -ComObject WScript.Shell).AppActivate($a.Id); Start-Sleep -Milliseconds 400; $p=0; $null=[U.W]::GetWindowThreadProcessId([U.W]::GetForegroundWindow(),[ref]$p); (Get-Process -Id $p).ProcessName`);
          log(`  onay sırasında önde: ${String(front).trim()}`);
          log('  onay metni: ' + (await p.locator('body').innerText()).split('\n').filter((l) => /ilinecek|okunamadı|Odaktaki/.test(l)).join(' / '));
          await desktop(`${id}-onay${consents.length + 1}`);
        }
        consents.push(s.toFixed(1)); await ok.first().click({ timeout: 2000 }).catch(() => {}); }
    }
    await sleep(100);
  }
  await sleep(1200);
  const text = end ? await page.locator('li.item.result').last().innerText() : 'SÜRE DOLDU (300 sn)';
  log(`${id} | ${end ? end.toFixed(1) + ' sn' : 'bitmedi'} | onay: ${consents.join(', ') || 'yok'} | ${text.replace(/\s+/g, ' ')}`);
  await desktop(`${id}-3-sonuc`);
  const kutu = ctx.pages().find((p) => p.url().includes('#kutu'));
  if (kutu) {
    await kutu.screenshot({ path: `${OUT}/${id}-3-kutu.png` }).catch(() => {});
    if (!end) await kutu.getByRole('button', { name: 'Durdur' }).click({ timeout: 3000 }).catch(() => {});
    await sleep(end ? 0 : 5000);
    await kutu.getByRole('button', { name: 'Kutuyu kapat' }).click({ timeout: 3000 }).catch((e) => log('  kutu kapanmadı: ' + e.message.split('\n')[0]));
    await sleep(1200);
  }
  await desktop(`${id}-4-uygulama`);
  writeFileSync(`${OUT}/${id}-adimlar.txt`, await page.locator('body').innerText());
  await page.screenshot({ path: `${OUT}/${id}-4-pencere.png` }).catch(() => {});
}
log('Masaüstü notu duruyor mu: ' + (await ps(`Test-Path '${desk}\\deneme-notu.txt'`)).trim());
log('Dosyalar: ' + (await ps(`Get-ChildItem ${DIR} -Recurse | ForEach-Object { $_.FullName; if (-not $_.PSIsContainer) { '   ' + ((Get-Content $_.FullName -Encoding UTF8) -join ' / ') } }`)));
for (const f of ['audit.jsonl', 'makrolar.json']) {
  try { copyFileSync(`${process.env.APPDATA}\\com.tubitak.bilgisayar-kullanicisi\\${f}`, `${OUT}/${f}`); } catch (e) { log(`${f}: ${e.code}`); }
}
process.exit(0);
