//! Yazma yöntemi ölçümü (model çağrısı yok): Windows 11 Not Defteri'ne aynı
//! metinleri farklı yollarla yazar, alandan geri okur, bozulma ve süreyi basar.
//! `cargo run --release -p agent-windows --example typing_probe`

#[cfg(not(windows))]
fn main() {
    eprintln!("yalnızca Windows");
}

#[cfg(windows)]
fn main() {
    win::run();
}

#[cfg(windows)]
mod win {
    use agent_windows::uia;
    use std::process::Command;
    use std::thread::sleep;
    use std::time::{Duration, Instant};
    use windows::Win32::UI::Input::KeyboardAndMouse::*;
    use windows::Win32::UI::WindowsAndMessaging::{GetForegroundWindow, GetWindowThreadProcessId};

    fn ms(n: u64) {
        sleep(Duration::from_millis(n));
    }

    fn send(inputs: &[INPUT]) {
        unsafe { SendInput(inputs, std::mem::size_of::<INPUT>() as i32) };
    }

    fn ki(vk: u16, scan: u16, flags: KEYBD_EVENT_FLAGS) -> INPUT {
        INPUT {
            r#type: INPUT_KEYBOARD,
            Anonymous: INPUT_0 {
                ki: KEYBDINPUT {
                    wVk: VIRTUAL_KEY(vk),
                    wScan: scan,
                    dwFlags: flags,
                    time: 0,
                    dwExtraInfo: 0,
                },
            },
        }
    }

    fn key(vk: u16, up: bool) -> INPUT {
        let scan = unsafe { MapVirtualKeyW(vk as u32, MAPVK_VK_TO_VSC) } as u16;
        ki(
            vk,
            scan,
            if up {
                KEYEVENTF_KEYUP
            } else {
                Default::default()
            },
        )
    }

    fn combo(mods: &[u16], vk: u16) {
        for m in mods {
            send(&[key(*m, false)]);
            ms(15);
        }
        send(&[key(vk, false)]);
        ms(25);
        send(&[key(vk, true)]);
        for m in mods.iter().rev() {
            send(&[key(*m, true)]);
        }
        ms(60);
    }

    fn packet(c: char, gap_down_up: u64) {
        let mut b = [0u16; 2];
        for u in c.encode_utf16(&mut b) {
            send(&[ki(0, *u, KEYEVENTF_UNICODE)]);
            if gap_down_up > 0 {
                ms(gap_down_up);
            }
            send(&[ki(0, *u, KEYEVENTF_UNICODE | KEYEVENTF_KEYUP)]);
        }
    }

    /// Klavye düzenindeki gerçek tuşla (Shift/AltGr dahil); düzende yoksa paket.
    fn mapped(c: char) -> bool {
        let r = unsafe {
            let tid = GetWindowThreadProcessId(GetForegroundWindow(), None);
            VkKeyScanExW(c as u16, GetKeyboardLayout(tid))
        };
        let (vk, shift) = ((r & 0xff) as u16, (r >> 8) as u8);
        if r == -1 || (c as u32) > 0xffff || shift & !7 != 0 {
            return false;
        }
        let mut v = Vec::new();
        let mods: Vec<u16> = [(1u8, 0x10u16), (2, 0x11), (4, 0x12)]
            .iter()
            .filter(|(b, _)| shift & b != 0)
            .map(|(_, k)| *k)
            .collect();
        v.extend(mods.iter().map(|m| key(*m, false)));
        v.push(key(vk, false));
        v.push(key(vk, true));
        v.extend(mods.iter().rev().map(|m| key(*m, true)));
        send(&v);
        true
    }

    fn type_with(method: &str, text: &str) {
        for c in text.chars() {
            if c == '\n' {
                send(&[key(0x0d, false), key(0x0d, true)]);
                ms(20);
                continue;
            }
            match method {
                "paket-0" => packet(c, 0),
                "paket-5" => {
                    packet(c, 0);
                    ms(5)
                }
                "paket-10" => {
                    packet(c, 0);
                    ms(10)
                }
                "paket-20" => {
                    packet(c, 0);
                    ms(20)
                }
                "paket-40" => {
                    packet(c, 0);
                    ms(40)
                }
                "tus-0" | "tus-5" | "tus-10" => {
                    if !mapped(c) {
                        ms(40);
                        packet(c, 0);
                        ms(40);
                    }
                    match method {
                        "tus-5" => ms(5),
                        "tus-10" => ms(10),
                        _ => {}
                    }
                }
                _ => unreachable!(),
            }
        }
    }

    fn norm(s: &str) -> String {
        s.replace("\r\n", "\n").replace('\r', "\n")
    }

    /// Not Defteri'ni öldürüp açar; öne gelene kadar geçen süre.
    fn fresh_notepad() -> Option<u128> {
        for p in ["wsl.exe", "Notepad.exe", "SearchHost.exe"] {
            let _ = Command::new("taskkill").args(["/f", "/im", p]).output();
        }
        ms(700);
        let t = Instant::now();
        let _ = Command::new("cmd")
            .args(["/c", "start", "notepad.exe"])
            .spawn();
        while t.elapsed() < Duration::from_secs(8) {
            if uia::foreground_process_name().as_deref() == Some("notepad")
                && uia::focused_info().is_some_and(|f| f.text.is_some())
            {
                return Some(t.elapsed().as_millis());
            }
            ms(40);
        }
        None
    }

    pub fn run() {
        // 1) Taze açılan Not Defteri'ne hemen yazma.
        let methods = [
            "paket-0", "paket-5", "paket-10", "paket-20", "tus-0", "tus-5",
        ];
        for method in methods {
            for i in 0..3 {
                let Some(waited) = fresh_notepad() else {
                    println!(
                        "ODAK YOK {method} {i}: fg={:?}",
                        uia::foreground_process_name()
                    );
                    continue;
                };
                let text = "Bugün hava güzel; çay, süt ve ekmek alınacak.";
                combo(&[0x11], b'A' as u16);
                let t = Instant::now();
                type_with(method, text);
                let took = t.elapsed().as_millis();
                ms(400);
                let got = uia::focused_info();
                let read = got
                    .as_ref()
                    .and_then(|f| f.text.clone())
                    .unwrap_or_default();
                println!(
                    "TAZE {method} {i} pencere {waited} ms, yazma {took} ms, {}: {read:?} ({:?})",
                    if norm(&read).trim_end() == text {
                        "doğru"
                    } else {
                        "BOZUK"
                    },
                    got.map(|f| f.label)
                );
            }
        }
        if uia::foreground_process_name().as_deref() != Some("notepad") {
            println!("GEÇERSİZ: Not Defteri önde değil");
            return;
        }
        let layout = unsafe {
            let tid = GetWindowThreadProcessId(GetForegroundWindow(), None);
            GetKeyboardLayout(tid)
        };
        println!("klavye düzeni: {:x}", layout.0 as usize);

        // 2) Yöntemler.
        let texts = [
            "Merhaba TÜBİTAK",
            "Şişli, Üsküdar, Çağlayan, Iğdır",
            "\"Bugün hava çok güzel.\" 37 × 23 = 851 (€ @ # {x})",
            "elma\narmut\nkiraz",
            "Uzun bir metin: öğrenciler bilgisayar başında çalışıyor ve sonuçları tabloya yazıyor. Sınıfın yarısı ödevini bitirdi; diğerleri yarın İzmir'e gidecek.",
        ];
        for method in methods {
            let (mut ok, mut n, mut total) = (0, 0, 0u128);
            for round in 0..3 {
                for text in &texts {
                    combo(&[0x11], b'A' as u16);
                    combo(&[], 0x2e);
                    ms(150);
                    if uia::foreground_process_name().as_deref() != Some("notepad") {
                        println!("GEÇERSİZ: {:?}", uia::window_list().first());
                        let _ = Command::new("taskkill")
                            .args(["/f", "/im", "wsl.exe"])
                            .output();
                        ms(500);
                        continue;
                    }
                    let t = Instant::now();
                    type_with(method, text);
                    total += t.elapsed().as_millis();
                    ms(350);
                    let got = uia::focused_info();
                    let read = got
                        .as_ref()
                        .and_then(|f| f.text.clone())
                        .unwrap_or_default();
                    n += 1;
                    if norm(&read).trim_end() == *text {
                        ok += 1;
                    } else if round == 0 {
                        println!(
                            "  {method}: beklenen {text:?}\n     okunan {read:?} ({:?})",
                            got.map(|f| f.label)
                        );
                    }
                }
            }
            println!("YÖNTEM {method}: {ok}/{n} doğru, toplam {total} ms");
        }
    }
}
