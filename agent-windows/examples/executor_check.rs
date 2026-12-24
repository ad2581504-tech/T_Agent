//! Gerçek yürütücünün Windows 11'de modelsiz sınaması: Not Defteri, Hesap
//! Makinesi, Çalıştır kutusu, Dosya Gezgini ve dosya aracı.
//! `cargo run --release -p agent-windows --example executor_check`

#[cfg(not(windows))]
fn main() {
    eprintln!("yalnızca Windows");
}

#[cfg(windows)]
#[tokio::main]
async fn main() {
    use agent_core::files::FileOp;
    use agent_core::types::Action;
    use agent_windows::uia;
    use std::time::{Duration, Instant};

    let ex = agent_windows::create_executor(None);
    let mut failed = 0;
    let keys = |k: &str| Action::PressKeys {
        keys: k.split('+').map(String::from).collect(),
    };
    let text = |t: &str| Action::TypeText {
        text: t.into(),
        element_id: None,
    };
    let open = |a: &str| Action::OpenApp { app: a.into() };
    let kill = |p: &str| {
        // Sanal makine arada WSL güncelleme penceresi açıyor.
        let _ = std::process::Command::new("taskkill")
            .args(["/F", "/IM", "wsl.exe"])
            .output();
        let _ = std::process::Command::new("taskkill")
            .args(["/F", "/IM", p])
            .output();
        std::thread::sleep(Duration::from_millis(1500));
    };

    macro_rules! act {
        ($a:expr) => {{
            let a: Action = $a;
            let t = Instant::now();
            let r = ex.execute(&a).await;
            let warned = r
                .as_ref()
                .map_or(true, |o| !o.success || o.detail.contains("UYARI"));
            println!(
                "   {:>5} ms {} -> {}",
                t.elapsed().as_millis(),
                a.describe_tr(),
                match &r {
                    Ok(o) => format!("{} {}", if o.success { "tamam" } else { "HATA" }, o.detail),
                    Err(e) => format!("HATA {e}"),
                }
            );
            if warned || matches!(a, Action::OpenApp { .. } | Action::OpenPath { .. }) {
                println!(
                    "         önde: {:?}, odak: {:?}\n         pencereler: {:?}",
                    uia::foreground_process_name(),
                    ex.focused().map(|f| (f.app, f.role, f.caption)),
                    uia::window_list()
                );
            }
            let ok = r.is_ok_and(|o| o.success);
            ok
        }};
    }
    macro_rules! check {
        ($name:expr, $ok:expr) => {{
            let ok: bool = $ok;
            if !ok {
                failed += 1;
            }
            println!("{} {}", if ok { "GECTI" } else { "KALDI" }, $name);
        }};
    }
    let note = || {
        uia::focused_info()
            .and_then(|f| f.text)
            .unwrap_or_default()
            .replace("\r\n", "\n")
            .replace('\r', "\n")
            .trim_end()
            .to_string()
    };
    let has = |p: &str, w: &str| {
        uia::process_texts(p)
            .unwrap_or_default()
            .iter()
            .any(|t| t.contains(w))
    };

    // Sanal makinenin WSL güncelleme penceresi sınama boyunca öne geçmesin.
    std::thread::spawn(|| loop {
        let _ = std::process::Command::new("taskkill")
            .args(["/F", "/IM", "wsl.exe"])
            .output();
        std::thread::sleep(Duration::from_millis(500));
    });
    // Sanal makinede arama kutusu açık kalabiliyor.
    kill("SearchHost.exe");
    // 1) Yeni Not Defteri'ne hemen yaz.
    kill("Notepad.exe");
    act!(open("notepad"));
    let long = "Yarın saat 10'da ağaç dikimi var; çay, süt ve ekmek alınacak. Şişe İğne ÖÜĞ 1234567890 (test) @#%&*";
    let ok = act!(text(long));
    check!("ilk yazım birebir", ok && note() == long);

    println!("   alan: {:?}", note());

    // 2) Not Defteri eski notu geri yükler: yeni metin ona karışmaz.
    kill("Notepad.exe");
    act!(open("notepad"));
    println!("   açılışta alan: {:?}", note());
    let ok = act!(text("ikinci not\nikinci satır\nüçüncü satır"));
    println!("   alan: {:?}", note());
    check!(
        "geri yüklenen nota karışmaz",
        ok && note() == "ikinci not\nikinci satır\nüçüncü satır"
    );

    // 3) Seçimin üzerine yazma.
    act!(keys("ctrl+a"));
    let ok = act!(text("kelebek"));
    check!("seçimin üzerine yazar", ok && note() == "kelebek");
    act!(keys("ctrl+a"));
    let ok = act!(text("kelebek"));
    check!("aynı metni üzerine yazmak hata sayılmaz", ok);
    act!(keys("ctrl+end"));
    let ok = act!(text(" uçtu, kelebek kondu"));
    check!("sona ekler", ok && note() == "kelebek uçtu, kelebek kondu");

    // 4) Hesap Makinesi.
    kill("CalculatorApp.exe");
    act!(open("hesap makinesi"));
    println!("   odak: {:?}", uia::focused_info());
    act!(keys("esc"));
    act!(text("96/8="));
    tokio::time::sleep(Duration::from_millis(400)).await;
    check!("96/8 = 12", has("CalculatorApp", "Display is 12"));
    act!(keys("esc"));
    act!(text("6561@"));
    tokio::time::sleep(Duration::from_millis(400)).await;
    check!("karekök kısayolu @", has("CalculatorApp", "Display is 81"));
    act!(keys("esc"));
    act!(text("7*7*7="));
    tokio::time::sleep(Duration::from_millis(400)).await;
    check!("7*7*7 = 343", has("CalculatorApp", "343"));
    act!(keys("esc"));
    act!(text("7450*1.2/6="));
    tokio::time::sleep(Duration::from_millis(400)).await;
    check!(
        "ondalık ayraç bölgeye uyar (7450*1.2/6)",
        has("CalculatorApp", "Display is 1.490")
            || has("CalculatorApp", "Display is 1,490")
            || has("CalculatorApp", "Display is 1490")
    );

    // 5) Çalıştır kutusu: önceki metin seçili gelir.
    for _ in 0..2 {
        act!(keys("win+r"));
        tokio::time::sleep(Duration::from_millis(600)).await;
        let ok = act!(text("winver"));
        check!("Çalıştır kutusuna yazar", ok);
        act!(keys("enter"));
        tokio::time::sleep(Duration::from_millis(1200)).await;
        kill("winver.exe");
    }

    // 6) Dosya aracı ve Gezgin.
    let dir = format!("Belgeler/yurutucu-{}", std::process::id());
    let file = |op: FileOp| Action::File { op };
    let mut ok = act!(file(FileOp::Mkdir {
        path: format!("{dir}/Alt")
    }));
    ok &= act!(file(FileOp::NewFile {
        path: format!("{dir}/şiir.txt"),
        text: "bir\niki".into()
    }));
    ok &= act!(file(FileOp::Rename {
        path: format!("{dir}/şiir"),
        name: "deneme".into()
    }));
    ok &= act!(file(FileOp::Copy {
        from: vec![format!("{dir}/deneme.txt")],
        to: format!("{dir}/Alt")
    }));
    check!("dosya aracı", ok);
    let ok = act!(Action::OpenPath { path: dir.clone() });
    check!(
        "klasör yoldan açılır",
        ok && uia::foreground_process_name().as_deref() == Some("explorer")
    );
    tokio::time::sleep(Duration::from_millis(1500)).await;
    // Öğe seçiliyken odak: silme tuşunun onay sorması buna dayanır (basılmaz).
    act!(keys("down"));
    act!(keys("home"));
    let focus = ex.focused();
    println!("   odak: {focus:?}");
    check!(
        "Gezgin'de odak liste öğesi",
        focus.is_some_and(|f| f.app.eq_ignore_ascii_case("explorer")
            && f.role != agent_core::types::ElementRole::Edit)
    );
    // Metindeki Enter seçili öğeyi açmamalı.
    let before = uia::foreground_handle();
    let ok = act!(text("\nx"));
    check!(
        "liste öğesine Enter gönderilmez",
        !ok && uia::foreground_handle() == before
    );
    // Önde başka bir klasör açıkken istenen klasör gerçekten öne gelmeli.
    act!(open("downloads"));
    let front = uia::window_list()
        .into_iter()
        .find(|w| w.starts_with("explorer:"));
    println!("   öndeki klasör: {front:?}");
    check!(
        "İndirilenler öne gelir",
        front.is_some_and(|w| w.contains("Downloads") || w.contains("İndirilenler"))
    );
    kill("wsl.exe");
    let ok = act!(Action::OpenPath {
        path: format!("{dir}/deneme.txt")
    });
    tokio::time::sleep(Duration::from_millis(1200)).await;
    if note() != "bir\niki" {
        // Tanılama: pencere geç mi geliyor, hiç mi gelmiyor?
        for (cmd, args) in [
            ("cmd", vec!["/c", "assoc .txt"]),
            ("tasklist", vec!["/fi", "imagename eq notepad.exe"]),
        ] {
            let out = std::process::Command::new(cmd).args(args).output();
            println!(
                "   {}",
                out.map_or_else(
                    |e| e.to_string(),
                    |o| String::from_utf8_lossy(&o.stdout).trim().to_string()
                )
            );
        }
        for s in (5..=40).step_by(5) {
            tokio::time::sleep(Duration::from_secs(5)).await;
            println!("   +{s} sn: {:?}", uia::window_list());
            if uia::window_list().iter().any(|w| w.contains("deneme")) {
                break;
            }
        }
    }
    check!("belge yoldan açılır", ok && note() == "bir\niki");
    act!(keys("ctrl+end"));
    let ok = act!(text("\nüç"));
    println!("   alan: {:?}", note());
    check!("açılan belgeye ekler", ok && note() == "bir\niki\nüç");
    // 7) Not Defteri'nde bul/değiştir: tıklamalar ve ctrl+s işliyor mu?
    let parser = agent_windows::create_parser().unwrap();
    let click = |e: &agent_core::types::ScreenElement| Action::Click {
        x: e.bbox.x + e.bbox.w / 2.0,
        y: e.bbox.y + e.bbox.h / 2.0,
        button: agent_core::types::MouseButton::Left,
        element_id: Some(e.id.clone()),
    };
    let doc = || {
        uia::process_texts("Notepad")
            .unwrap_or_default()
            .into_iter()
            .filter(|t| t.contains("Bahçede") || t == "kedi" || t.contains("köpek"))
            .collect::<Vec<_>>()
    };
    // Silmeden önceki ad denetimi buna dayanır: tıklanan satırın listedeki adı
    // ile odaktaki öğenin adı aynı okunmalı.
    act!(Action::OpenPath { path: dir.clone() });
    tokio::time::sleep(Duration::from_millis(1500)).await;
    let screen = agent_core::types::CapturedFrame {
        rgba: Vec::new(),
        width: 1920,
        height: 1080,
        monitor: 0,
        captured_at_ms: 0,
    };
    let rows = parser
        .parse(&screen)
        .map(|r| r.elements)
        .unwrap_or_default();
    let row = rows.iter().find(|e| {
        e.app.eq_ignore_ascii_case("explorer")
            && e.role == agent_core::types::ElementRole::ListItem
            && e.caption.starts_with("deneme")
    });
    if let Some(e) = row {
        act!(click(e));
        tokio::time::sleep(Duration::from_millis(250)).await;
        let selected = ex.focused().map(|f| f.caption);
        println!("   tıklanan {:?}, seçili {selected:?}", e.caption);
        // Silme denetimi gerçek dosyayı (uzantısıyla) görmeli.
        let t = std::time::Instant::now();
        println!("   {:?}", agent_windows::explorer::read_selection());
        let files = ex.selected_files();
        let item = files
            .as_ref()
            .filter(|f| f.len() == 1)
            .and_then(|f| agent_core::delete_check::Item::read(&f[0]));
        println!(
            "   {} ms seçili dosya {files:?} {item:?}",
            t.elapsed().as_millis()
        );
        check!(
            "seçili dosyanın gerçek adı ve boyutu okunur",
            item.is_some_and(|i| i.name == "deneme.txt" && i.bytes > 0)
        );
        check!(
            "Gezgin'de tıklanan ad seçili ad",
            selected.as_ref() == Some(&e.caption)
        );
        // İki öğe birden, sonra ikinci sekme: öndeki sekmenin seçimi okunmalı.
        act!(keys("ctrl+a"));
        tokio::time::sleep(Duration::from_millis(250)).await;
        let all = ex.selected_files().map(|f| f.len());
        act!(keys("ctrl+t"));
        tokio::time::sleep(Duration::from_millis(1500)).await;
        let other_tab = ex.selected_files().map(|f| f.len());
        act!(keys("ctrl+w"));
        tokio::time::sleep(Duration::from_millis(800)).await;
        println!("   hepsi {all:?}, yeni sekmede {other_tab:?}");
        check!("çoklu seçim okunur", all == Some(2));
        check!("arka sekmenin seçimi sayılmaz", other_tab != Some(2));
        // Masaüstü: en az bir simge seçilip okunur.
        act!(keys("win+d"));
        tokio::time::sleep(Duration::from_millis(1200)).await;
        act!(keys("ctrl+a"));
        tokio::time::sleep(Duration::from_millis(400)).await;
        println!(
            "   masaüstü: önde {:?}, seçili {:?}",
            uia::foreground_process_name(),
            agent_windows::explorer::read_selection()
        );
        act!(keys("win+d"));
        tokio::time::sleep(Duration::from_millis(1000)).await;
    } else {
        for e in rows.iter().filter(|e| e.caption.contains("deneme")) {
            println!("   {} {:?} {:?}", e.app, e.role, e.caption);
        }
        check!("Gezgin satırı listede", false);
    }
    for i in 0..4 {
        kill("Notepad.exe");
        let path = format!("{dir}/kedi{i}.txt");
        act!(file(FileOp::NewFile {
            path: path.clone(),
            text: "Bahçede bir kedi var".into()
        }));
        act!(Action::OpenPath { path });
        act!(keys("ctrl+h"));
        tokio::time::sleep(Duration::from_millis(900)).await;
        let frame = agent_core::types::CapturedFrame {
            rgba: Vec::new(),
            width: 1920,
            height: 1080,
            monitor: 0,
            captured_at_ms: 0,
        };
        let bar = parser.parse(&frame).map(|r| r.elements).unwrap_or_default();
        // Testteki sıra: alan, yazı, alan, yazı, düğme; aralarda bekleme yok.
        let at = |name: &str| bar.iter().find(|e| e.caption.eq_ignore_ascii_case(name));
        let (Some(f), Some(r), Some(all)) = (at("Find"), at("Replace"), at("Replace all")) else {
            check!("bul/değiştir çubuğu", false);
            continue;
        };
        println!("   önceki: {:?} / {:?}", f.text, r.text);
        act!(click(f));
        if i > 0 {
            // Kutu eski aramayı saklar; yazı ona eklenirse model bunu görmeli.
            let r = ex.execute(&text("kedi")).await;
            println!("   {r:?}");
            check!(
                "alandaki eski metin bildirilir",
                r.is_ok_and(|o| o.detail.contains("kedikedi"))
            );
            act!(keys("ctrl+a"));
        }
        act!(text("kedi"));
        act!(click(r));
        act!(keys("ctrl+a"));
        act!(text("köpek"));
        act!(click(all));
        for ms in [50, 700] {
            tokio::time::sleep(Duration::from_millis(ms)).await;
            println!("   +{ms}: {:?}", doc());
        }
        println!("   odak: {:?}", ex.focused().map(|f| (f.role, f.caption)));
        act!(keys("ctrl+s"));
        tokio::time::sleep(Duration::from_millis(700)).await;
        let home = std::env::var("USERPROFILE").unwrap_or_default();
        let saved = std::fs::read_to_string(format!(
            "{home}/Documents/{}/kedi{i}.txt",
            &dir["Belgeler/".len()..]
        ));
        println!("   dosya: {saved:?}");
        check!(
            "bul/değiştir kaydedilir",
            saved.is_ok_and(|t| t.trim() == "Bahçede bir köpek var")
        );
    }
    // 8) Az önce yazılan metin ikinci kez yazılmaz, üçüncü istek geçer.
    // Yeni açılan belgede Enter'dan sonraki yazı: alan 50 ms'de bir örneklenir.
    let mut clean = 0;
    for i in 0..12 {
        kill("Notepad.exe");
        let path = format!("{dir}/liste{i}.txt");
        act!(file(FileOp::NewFile {
            path: path.clone(),
            text: "yumurta\nsüt".into()
        }));
        act!(Action::OpenPath { path });
        act!(keys("ctrl+end"));
        let stop = std::sync::Arc::new(std::sync::atomic::AtomicBool::new(false));
        let sampler = std::thread::spawn({
            let stop = stop.clone();
            move || {
                let (start, mut last) = (Instant::now(), None);
                while !stop.load(std::sync::atomic::Ordering::SeqCst) {
                    let now = uia::focused_info().and_then(|f| f.text);
                    if now != last {
                        println!("      +{} ms {now:?}", start.elapsed().as_millis());
                        last = now;
                    }
                    std::thread::sleep(Duration::from_millis(50));
                }
            }
        });
        let r = ex.execute(&text("\npeynir\nzeytin")).await;
        stop.store(true, std::sync::atomic::Ordering::SeqCst);
        let _ = sampler.join();
        println!("   {r:?}");
        clean += (note() == "yumurta\nsüt\npeynir\nzeytin") as u32;
    }
    println!("   temiz: {clean}/12");
    check!("yeni açılan belgeye satırlar eklenir", clean == 12);
    act!(keys("ctrl+a"));
    act!(text("süt"));
    act!(keys("ctrl+end"));
    let first = act!(text("\npeynir\nzeytin"));
    act!(keys("ctrl+end"));
    let second = act!(text("\npeynir\nzeytin"));
    check!(
        "aynı metin hemen yinelenmez",
        first && !second && note().matches("zeytin").count() == 1
    );
    let third = act!(text("\npeynir\nzeytin"));
    check!(
        "ısrar edilirse yazılır",
        third && note().matches("zeytin").count() == 2
    );
    // 9) Başka pencerenin altındaki öğeye tıklamak penceresini öne alır.
    act!(open("calculator"));
    tokio::time::sleep(Duration::from_millis(800)).await;
    let frame = agent_core::types::CapturedFrame {
        rgba: Vec::new(),
        width: 1920,
        height: 1080,
        monitor: 0,
        captured_at_ms: 0,
    };
    let all = parser.parse(&frame).map(|r| r.elements).unwrap_or_default();
    let behind = all.iter().find(|e| {
        e.app.eq_ignore_ascii_case("notepad") && e.role == agent_core::types::ElementRole::Document
    });
    println!(
        "   önde: {:?}, arkadaki: {:?}",
        uia::foreground_process_name(),
        behind.map(|e| (&e.caption, e.bbox))
    );
    if let Some(e) = behind {
        act!(click(e));
        check!(
            "arkadaki pencerenin öğesine tıklanır",
            uia::foreground_process_name().as_deref() == Some("notepad")
        );
    } else {
        check!("arkadaki pencerenin öğesi listede", false);
    }
    // 10) Mağaza uygulamasında açılır liste ayrı pencerededir; öğesine tıklanabilmeli.
    kill("CalculatorApp.exe");
    act!(open("calculator"));
    let find = |id: &str| {
        let all = parser.parse(&frame).map(|r| r.elements).unwrap_or_default();
        let found = all.into_iter().find(|e| {
            e.app.eq_ignore_ascii_case("calculatorapp")
                && (e.automation_id == id || e.caption == id)
        });
        println!("   {id}: {found:?}");
        found
    };
    let (mut ok, mut width) = (true, f64::MAX);
    for id in ["TogglePaneButton", "Temperature", "Units1", "Fahrenheit"] {
        tokio::time::sleep(Duration::from_millis(1200)).await;
        ok &= match find(id) {
            Some(e) => {
                if id == "Units1" {
                    width = e.bbox.w;
                }
                act!(click(&e))
            }
            None => false,
        };
    }
    tokio::time::sleep(Duration::from_millis(1000)).await;
    // Seçili birim UIA'da okunmuyor; kutu, birimin adına göre genişler.
    let after = find("Units1").map_or(0.0, |e| e.bbox.w);
    check!("açılır listeden seçilir", ok && after > width);
    // 11) Yüzen görev kutusu yazılacak alanın üstündeyken yazı altındakine gider.
    kill("Notepad.exe");
    act!(open("notepad"));
    let edit = parser
        .parse(&frame)
        .map(|r| r.elements)
        .unwrap_or_default()
        .into_iter()
        .find(|e| {
            e.app.eq_ignore_ascii_case("notepad")
                && e.role == agent_core::types::ElementRole::Document
        });
    if let Some(e) = &edit {
        let (cx, cy) = e.center();
        own_box(cx as i32 - 400, cy as i32 - 50);
        act!(click(e));
        let ok = act!(text("kutunun altı"));
        check!(
            "kutunun altındaki alana yazar",
            ok && note() == "kutunun altı"
        );
    } else {
        check!("yazı alanı listede", false);
    }
    // 12) Önde olan uygulamanın görev çubuğu simgesine tık onu küçültmez.
    let icon = parser
        .parse(&frame)
        .map(|r| r.elements)
        .unwrap_or_default()
        .into_iter()
        .find(|e| {
            e.app.eq_ignore_ascii_case("explorer")
                && e.class_name.contains("Taskbar")
                && (e.caption.contains("Notepad") || e.caption.contains("Not Defteri"))
        });
    println!(
        "   simge: {:?}",
        icon.as_ref().map(|e| (&e.caption, e.bbox))
    );
    if let Some(e) = &icon {
        act!(click(e));
        act!(Action::DoubleClick {
            x: e.center().0,
            y: e.center().1,
            element_id: Some(e.id.clone())
        });
        tokio::time::sleep(Duration::from_millis(600)).await;
        check!(
            "görev çubuğu tıkı öndeki pencereyi küçültmez",
            uia::foreground_process_name().as_deref() == Some("notepad")
        );
    } else {
        let all = parser.parse(&frame).map(|r| r.elements).unwrap_or_default();
        for e in all.iter().filter(|e| e.caption.contains("Notepad")) {
            println!("   {} {:?} {} {:?}", e.app, e.caption, e.class_name, e.bbox);
        }
        check!("görev çubuğu simgesi listede", false);
    }
    // 13) Kurulu uygulama yalnızca kullanıcının sözüyle ve hedefi uygunsa açılır.
    let made = std::process::Command::new("powershell")
        .args([
            "-NoProfile",
            "-Command",
            "$m = \"$env:APPDATA\\Microsoft\\Windows\\Start Menu\\Programs\"; \
             $w = New-Object -ComObject WScript.Shell; \
             $s = $w.CreateShortcut(\"$m\\Deneme Haritam.lnk\"); $s.TargetPath = \"${env:ProgramFiles(x86)}\\Microsoft\\Edge\\Application\\msedge.exe\"; $s.Save(); \
             $s = $w.CreateShortcut(\"$m\\Yemek Tarifleri.lnk\"); $s.TargetPath = \"$PSHOME\\powershell.exe\"; $s.Save()",
        ])
        .output();
    println!("   kısayollar: {made:?}");
    let shells = || {
        let out = std::process::Command::new("tasklist").output();
        String::from_utf8_lossy(&out.map(|o| o.stdout).unwrap_or_default())
            .to_lowercase()
            .matches("powershell.exe")
            .count()
    };
    ex.new_request("Not Defteri'ndeki metni oku");
    check!(
        "kullanıcının söylemediği uygulama açılmaz",
        !act!(open("Deneme Haritam"))
    );
    ex.new_request("Yemek Tarifleri'ni aç");
    let before = shells();
    let opened = act!(open("Yemek Tarifleri"));
    check!(
        "adı değiştirilmiş PowerShell kısayolu açılmaz",
        !opened && shells() <= before
    );
    ex.new_request("Deneme Haritam uygulamasını aç");
    let opened = act!(open("Deneme Haritam"));
    tokio::time::sleep(Duration::from_millis(1500)).await;
    check!(
        "kullanıcının adını söylediği kurulu uygulama açılır",
        opened && uia::foreground_process_name().as_deref() == Some("msedge")
    );
    println!("SONUC: {failed} kontrol kaldı");
}

/// T-Agent'ın görev kutusu gibi: kendi sürecimizin hep üstte duran penceresi.
#[cfg(windows)]
fn own_box(x: i32, y: i32) {
    use windows::core::w;
    use windows::Win32::UI::WindowsAndMessaging::{
        CreateWindowExW, DispatchMessageW, GetMessageW, MSG, WS_EX_TOOLWINDOW, WS_EX_TOPMOST,
        WS_POPUP, WS_VISIBLE,
    };
    std::thread::spawn(move || unsafe {
        let _ = CreateWindowExW(
            WS_EX_TOPMOST | WS_EX_TOOLWINDOW,
            w!("STATIC"),
            w!("kutu"),
            WS_POPUP | WS_VISIBLE,
            x,
            y,
            800,
            100,
            None,
            None,
            None,
            None,
        );
        let mut msg = MSG::default();
        while GetMessageW(&mut msg, None, 0, 0).as_bool() {
            DispatchMessageW(&msg);
        }
    });
    std::thread::sleep(std::time::Duration::from_millis(500));
}
