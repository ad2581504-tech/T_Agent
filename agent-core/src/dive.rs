//! DeskDive tarzı çalışma mekanizması ("dalış" döngüsü).
//!
//! lymvista/DeskDive (MIT OR Apache-2.0) masaüstünü tek bir sohbet
//! oturumuyla yönetir: model her turda yalnızca en son ekran görüntüsünü görür,
//! araç çağrılarıyla (`move`, `click`, `scroll`, `key`, `text`, `wait`,
//! `action_block`, `semantic_action`) yanıt verir, çağrılar uygulanır, sonuçlar
//! bir sonraki turda modele döner. Model araç çağırmadan yazıyla yanıt verince
//! görev biter; ayrı bir planlama ya da doğrulama çağrısı yoktur. Tek eylemin
//! işi bitirdiği durumda `finish_on_success` son model turunu da atlar. Hedefler
//! ekranın oranıyla (0-1) ya da görünür etiketle (`query`) verilir.
//!
//! Bu modül araç sözleşmesini (DeskDive `src/models/brain/tools.rs` ve
//! `responses.rs` örnek alınarak), yanıt çözümlemeyi ve oturum geçmişini
//! (eski ekran görüntüleri budanır, yalnızca son ekran gider) içerir.
//! Döngünün kendisi [`crate::runtime::AgentRuntime`] içindedir; izin, risk
//! onayı, guard ve kill switch katmanları aynen kullanılır.
//!
//! Fark: EVREN servisinde yerel araç çağrısı desteği doğrulanmadığı için
//! çağrılar JSON metin olarak taşınır (DeskDive'ın metin kod çözücüsü
//! `ActionBlock::parse_terse` gibi). OpenAI `tool_calls` biçimi de kabul edilir.

use serde_json::{json, Value};

use crate::files::FileOp;
use crate::json_extract::json_objects;
use crate::provider::ChatMessage;
use crate::types::{Action, MouseButton};

/// Bir turdaki en fazla çağrı (DeskDive `ActionBlock::MAX_STEPS`).
pub const MAX_CALLS: usize = 3;
/// Geçmişte tutulan en fazla tur (asistan + kullanıcı çifti).
pub const MAX_EXCHANGES: usize = 3;
/// Görev boyunca tutulan en fazla model notu.
pub const MAX_MEMO: usize = 5;

/// Sabit sistem talimatı (yaklaşık 900 jeton). Hiç değişmediği için EVREN
/// önek önbelleği her turda kullanır. Ölçüm betiği de aynı dosyayı okur.
pub const SYSTEM_V2: &str = include_str!("prompts/dive_v2.txt");

/// Yürütücünün "yazı beklenen yere gitmemiş olabilir" uyarısı. Bundan sonra
/// aynı gruptaki adımlar (ör. enter) yanlış pencereye gidebilir.
pub const TEXT_NOT_SEEN: &str = "metin birebir görülmedi";

/// Yazı tek satırlık kutudaki eski metne eklendi (ör. saklanan arama);
/// kalan adımlar yanlış metinle çalışırdı.
pub const TEXT_LEFTOVER: &str = "kutuda önceden metin vardı";

/// Alanın içeriği okunamadı. Yazı yarım kalmış olabilir ("gemini" → "ge");
/// Enter'dan önce ekrana bakılır.
pub const TEXT_UNREAD: &str = "ulaştığı doğrulanamadı";

/// Modelin bir turdaki yanıtı.
#[derive(Debug, Clone, PartialEq)]
pub struct DiveReply {
    pub say: String,
    pub calls: Vec<DiveCall>,
    /// Kısa şemada `"end":true`: bu eylemler işi bitiriyor.
    pub end: bool,
    /// Model bir sonraki turda (yüksek çözünürlüklü) görüntü istiyor.
    pub look: bool,
    /// Model işi yapamadığını söylüyor (`"ok":false` ya da mesajı böyle diyor).
    pub failed: bool,
    /// Modelin sonraki turlar için sakladığı bilgi (`"note"`): eski ekranlar
    /// geçmişe girmediğinden başka penceredeki sayı böyle hatırlanır.
    pub note: String,
}

/// Tek bir araç çağrısı.
#[derive(Debug, Clone, PartialEq)]
pub struct DiveCall {
    pub name: String,
    pub args: Value,
    pub finish_on_success: bool,
}

/// Bir çağrının çözümlenmiş hedefi.
#[derive(Debug, Clone, PartialEq)]
pub enum Target {
    /// Ekran oranı (0-1).
    Point(f64, f64),
    /// Görünür etiket; konumu runtime bulur (UIA adı, yerel konumlandırıcı).
    Query(String),
    /// Listede olmayan hedef: modelin verdiği nokta ve hedefin kısa adı. Yerel
    /// konumlandırıcı açıksa nokta onunla inceltilir.
    Described(f64, f64, String),
    /// Ekran görüntüsündeki numara / öğe listesindeki kimlik.
    Element(String),
}

/// Uygulanacak tek adım (henüz ekran koordinatına çevrilmemiş).
#[derive(Debug, Clone, PartialEq)]
pub enum DiveStep {
    Move(Target),
    Click {
        target: Target,
        button: MouseButton,
        count: u8,
    },
    Scroll {
        target: Target,
        /// DeskDive sözleşmesi: pozitif yukarı.
        delta: i32,
    },
    Key(Vec<String>),
    Text(String),
    Wait(u64),
    LaunchApp(String),
    /// Web adresi (https) ya da bilinen site adı (`sites::resolve`).
    OpenUrl(String),
    /// Kullanıcı klasörlerinde dosya işlemi.
    File(FileOp),
    /// Klasör ya da belge yolu.
    OpenPath(String),
    Stop,
}

impl DiveStep {
    /// Kullanıcıya gösterilen kısa Türkçe niyet.
    pub fn intent(&self) -> String {
        fn t(target: &Target) -> String {
            match target {
                Target::Query(q) => format!("\"{q}\""),
                Target::Point(x, y) => format!("({x:.2}, {y:.2})"),
                Target::Described(_, _, q) => format!("\"{q}\""),
                Target::Element(id) => format!("#{id}"),
            }
        }
        match self {
            DiveStep::Move(target) => format!("Üzerine gel: {}", t(target)),
            DiveStep::Click {
                target,
                button,
                count,
            } => {
                let kind = match (button, count) {
                    (MouseButton::Right, _) => "Sağ tıkla",
                    (_, 2) => "Çift tıkla",
                    (MouseButton::Middle, _) => "Orta tıkla",
                    _ => "Tıkla",
                };
                format!("{kind}: {}", t(target))
            }
            DiveStep::Scroll { delta, .. } => {
                if *delta >= 0 {
                    format!("Yukarı kaydır ({delta})")
                } else {
                    format!("Aşağı kaydır ({})", -delta)
                }
            }
            DiveStep::Key(chord) => format!("Tuş: {}", chord.join("+")),
            DiveStep::Text(text) => {
                let short: String = text.chars().take(40).collect();
                let more = if text.chars().count() > 40 { "…" } else { "" };
                format!("Yaz: \"{short}{more}\"")
            }
            DiveStep::Wait(ms) => format!("Bekle: {ms} ms"),
            DiveStep::LaunchApp(app) => format!("Uygulamayı aç: {app}"),
            DiveStep::OpenUrl(url) => format!("Adresi aç: {url}"),
            DiveStep::File(op) => op.describe_tr(),
            DiveStep::OpenPath(path) => format!("Aç: {path}"),
            DiveStep::Stop => "Oturumu kapat".into(),
        }
    }

    pub fn target(&self) -> Option<&Target> {
        match self {
            DiveStep::Move(t)
            | DiveStep::Click { target: t, .. }
            | DiveStep::Scroll { target: t, .. } => Some(t),
            _ => None,
        }
    }

    /// Hedef noktası çözümlendikten sonra (görüntü pikseli) eyleme çevirir.
    /// `element_id`, nokta bir UIA öğesinden geldiyse öğenin kimliğidir.
    pub fn to_action(
        &self,
        point: Option<(f64, f64)>,
        element_id: Option<String>,
    ) -> Option<Action> {
        Some(match self {
            DiveStep::Move(_) => {
                let (x, y) = point?;
                Action::MoveMouse { x, y }
            }
            DiveStep::Click { button, count, .. } => {
                let (x, y) = point?;
                match (button, count) {
                    (MouseButton::Right, _) => Action::RightClick { x, y },
                    (MouseButton::Left, 2..) => Action::DoubleClick { x, y, element_id },
                    _ => Action::Click {
                        x,
                        y,
                        button: *button,
                        element_id,
                    },
                }
            }
            DiveStep::Scroll { delta, .. } => {
                let (x, y) = point?;
                // Bizim yürütücüde dy > 0 aşağı kaydırır.
                Action::Scroll {
                    x,
                    y,
                    dx: 0,
                    dy: -delta,
                }
            }
            DiveStep::Key(keys) => Action::PressKeys { keys: keys.clone() },
            DiveStep::Text(text) => Action::TypeText {
                text: text.clone(),
                element_id: None,
            },
            DiveStep::Wait(ms) => Action::Wait {
                ms: (*ms).min(10_000),
            },
            DiveStep::LaunchApp(app) => Action::OpenApp { app: app.clone() },
            DiveStep::OpenUrl(url) => Action::OpenUrl {
                url: url.clone(),
                browser: None,
            },
            DiveStep::File(op) => Action::File { op: op.clone() },
            DiveStep::OpenPath(path) => Action::OpenPath { path: path.clone() },
            DiveStep::Stop => return None,
        })
    }

    /// `finish_on_success` bu adım için geçerli mi? (DeskDive `FinishOnSuccess`:
    /// tıklama ve kaydırma ekranda bir değişiklik görülünce, diğerleri
    /// uygulanınca biter.)
    pub fn finish_needs_screen_change(&self) -> bool {
        matches!(
            self,
            DiveStep::Click { .. }
                | DiveStep::Scroll { .. }
                | DiveStep::OpenUrl(_)
                | DiveStep::OpenPath(_)
        )
    }
}

/// Model yanıtını çözümler. Kabul edilen biçimler:
/// `{"say","calls":[{"name","args"}]}`, OpenAI `{"tool_calls":[{"function":{…}}]}`
/// ve tek çağrı `{"name","args"}`.
pub fn parse_reply(raw: &str) -> Result<DiveReply, String> {
    let objects = json_objects(raw);
    if let Some(obj) = objects.iter().find(|o| o.get("a").is_some()) {
        return parse_short(obj);
    }
    // Modelin "a" listesini unuttuğu tek eylem: {"click":30,"end":true}.
    if let Some(obj) = objects
        .iter()
        .find(|o| SHORT_VERBS.iter().any(|v| o.get(*v).is_some()))
    {
        let mut wrapped = serde_json::Map::new();
        let mut action = serde_json::Map::new();
        for (k, v) in obj.as_object().into_iter().flatten() {
            if matches!(k.as_str(), "end" | "msg" | "look" | "ok" | "note") {
                wrapped.insert(k.clone(), v.clone());
            } else {
                action.insert(k.clone(), v.clone());
            }
        }
        wrapped.insert("a".into(), json!([Value::Object(action)]));
        return parse_short(&Value::Object(wrapped));
    }
    // Yapacak eylem kalmayınca "a" bazen hiç yazılmaz: {"end":true,"msg":"…"}.
    if let Some(obj) = objects.iter().find(|o| {
        // Tanınmayan her anahtar bir eylem olabilir; bitti sayılmaz.
        o.as_object().is_some_and(|m| {
            ["end", "ok", "note"].iter().any(|k| m.contains_key(*k))
                && m.keys()
                    .all(|k| matches!(k.as_str(), "end" | "ok" | "msg" | "look" | "note"))
        })
    }) {
        return parse_short(obj);
    }
    let Some(obj) = objects.iter().find(|o| {
        o.get("calls").is_some()
            || o.get("tool_calls").is_some()
            || o.get("name").is_some()
            || o.get("say").is_some()
    }) else {
        let text = crate::json_extract::strip_think(raw).trim();
        if text.is_empty() {
            return Err("boş yanıt".into());
        }
        if text.contains('{') {
            return Err("JSON nesnesi çözümlenemedi".into());
        }
        // Düz metin yanıt: DeskDive'da araçsız yanıt oturumu bitirir.
        return Ok(DiveReply {
            say: text.chars().take(400).collect(),
            calls: Vec::new(),
            end: true,
            look: false,
            failed: admits_failure(text),
            note: String::new(),
        });
    };
    let say = ["say", "message", "content", "thought"]
        .iter()
        .find_map(|k| obj.get(*k).and_then(Value::as_str))
        .unwrap_or_default()
        .trim()
        .to_string();
    let list: Vec<&Value> = if let Some(calls) = obj.get("calls").or_else(|| obj.get("tool_calls"))
    {
        match calls {
            Value::Array(items) => items.iter().collect(),
            Value::Null => Vec::new(),
            other => vec![other],
        }
    } else if obj.get("name").is_some() {
        vec![obj]
    } else {
        Vec::new()
    };
    let mut calls = Vec::new();
    for item in list {
        calls.push(parse_call(item)?);
    }
    if calls.len() > MAX_CALLS {
        return Err(format!("bir turda en fazla {MAX_CALLS} çağrı"));
    }
    Ok(DiveReply {
        failed: calls.is_empty() && admits_failure(&say),
        say,
        calls,
        end: false,
        look: false,
        note: String::new(),
    })
}

/// Son mesaj işin yapılmadığını söylüyor mu? Böyle biten görev "tamamlandı"
/// diye bildirilmez. "bulunamadı" bilerek yok: soruya doğru yanıt olabilir.
fn admits_failure(say: &str) -> bool {
    let s = fold(say);
    let words: Vec<&str> = s
        .split(|c: char| !c.is_alphanumeric())
        .filter(|w| !w.is_empty())
        .collect();
    let failed = (0..words.len())
        .any(|i| words[i] == "başarisiz" && words.get(i + 1).is_none_or(|w| *w == "oldu"));
    // "kaydedemedim", "silinemedi", "açamıyorum"… ("tespit edilemedi",
    // "henüz başlamadı" ise bir soruya yanıttır.)
    failed
        || words.iter().any(|w| {
            !w.starts_with("bul")
                && !matches!(
                    *w,
                    "edilemedi" | "başlamadi" | "beklemedi" | "istemedi" | "anlamadi"
                )
                && [
                    "amadi", "emedi", "amadim", "emedim", "amiyor", "emiyor", "amiyorum",
                    "emiyorum", "yapamam",
                ]
                .iter()
                .any(|e| w.ends_with(e))
        })
        || ["tamamlanmadi", "mümkün olmadi", "sonuç yanliş"]
            .iter()
            .any(|w| s.contains(w))
}

/// Kısa şemanın eylem anahtarları.
const SHORT_VERBS: &[&str] = &[
    "click", "dclick", "rclick", "type", "key", "scroll", "open", "url", "wait", "mkdir",
    "newfile", "move", "copy", "rename", "list", "read", "edit", "append", "delete", "settext",
];

/// Akışta gelen yarım yanıttan ilk eylem nesnesini çıkarır (tamamlandıysa).
/// İmlecin yanıt bitmeden hedefe kaymaya başlaması için.
pub fn first_action(partial: &str) -> Option<Value> {
    let start = partial.find("\"a\"")?;
    let rest = &partial[start..];
    let open = rest.find('[')?;
    let body = &rest[open + 1..];
    let first = body.find('{')?;
    let (mut depth, mut in_str, mut esc) = (0i32, false, false);
    for (i, c) in body[first..].char_indices() {
        if in_str {
            match (esc, c) {
                (true, _) => esc = false,
                (false, '\\') => esc = true,
                (false, '"') => in_str = false,
                _ => {}
            }
            continue;
        }
        match c {
            '"' => in_str = true,
            '{' => depth += 1,
            '}' => {
                depth -= 1;
                if depth == 0 {
                    return serde_json::from_str(&body[first..first + i + 1]).ok();
                }
            }
            _ => {}
        }
    }
    None
}

/// Kısa şema: `{"a":[{"click":12},{"type":"x","in":5}],"end":true,"msg":"…"}`.
/// Her eylem tek anahtarlı bir nesnedir; mevcut araç sözleşmesine çevrilir.
fn parse_short(obj: &Value) -> Result<DiveReply, String> {
    let truthy = |v: Option<&Value>| match v {
        Some(Value::Bool(b)) => *b,
        Some(Value::Number(n)) => n.as_f64().unwrap_or(0.0) != 0.0,
        Some(Value::String(s)) => matches!(fold(s).as_str(), "true" | "1" | "evet"),
        _ => false,
    };
    let items: Vec<&Value> = match obj.get("a") {
        Some(Value::Array(a)) => a.iter().collect(),
        Some(Value::Null) | None => Vec::new(),
        Some(other) => vec![other],
    };
    let scalar = |v: &Value| -> String {
        let text = match v {
            Value::String(s) => s.trim().to_string(),
            Value::Null => String::new(),
            other => other.to_string(),
        };
        text.chars().take(200).collect()
    };
    let mut look = truthy(obj.get("look"));
    let mut note = obj.get("note").map(scalar).unwrap_or_default();
    let mut calls = Vec::new();
    for item in items {
        let o = item.as_object().ok_or("a: eylem nesne değil")?;
        if o.contains_key("look") {
            look = true;
            continue;
        }
        if let (1, Some(v)) = (o.len(), o.get("note")) {
            note = scalar(v);
            continue;
        }
        let (name, arg) = o
            .iter()
            .find(|(k, _)| SHORT_VERBS.contains(&k.as_str()))
            .or_else(|| {
                o.iter()
                    .find(|(k, _)| !matches!(k.as_str(), "in" | "at" | "to"))
            })
            .ok_or("a: boş eylem")?;
        let target = |v: &Value| short_target(v);
        let (name, args) = match name.as_str() {
            // Küçük modeller adları bazen değiştirir: yaygın eşanlamlılar kabul.
            "click" | "tap" => ("click", json!({"target": target(arg)})),
            "dclick" | "double_click" => ("click", json!({"target": target(arg), "count": 2})),
            "rclick" | "right_click" => {
                ("click", json!({"target": target(arg), "button": "right"}))
            }
            "type" | "text" | "write" => match o.get("in") {
                Some(t) => ("text", json!({"text": arg, "target": target(t)})),
                None => ("text", json!({"text": arg})),
            },
            "settext" => {
                let place = o.get("in").ok_or("settext: \"in\":ID gerekli")?;
                ("settext", json!({"text": arg, "target": target(place)}))
            }
            "key" | "keys" | "press" | "hotkey" => ("key", json!({"chord": arg})),
            "scroll" => (
                "scroll",
                json!({"delta": arg, "target": o.get("at").map(target)
                    .unwrap_or(json!({"point": {"x": 0.5, "y": 0.5}}))}),
            ),
            "open" | "launch" | "app" => match arg.as_str() {
                Some(url) if url.contains("://") => ("open_url", json!({"url": url})),
                Some(p)
                    if crate::files::looks_like_path(p)
                        || (crate::files::is_root_name(p) && crate::apps::resolve(p).is_none()) =>
                {
                    ("open_path", json!({"path": p}))
                }
                _ => ("launch_app", json!({"app": arg})),
            },
            "mkdir" => ("file", json!({"op": "mkdir", "path": arg})),
            "newfile" => (
                "file",
                json!({"op": "new_file", "path": arg,
                    "text": o.get("text").cloned().unwrap_or(json!(""))}),
            ),
            "move" | "copy" => {
                let from = if arg.is_string() {
                    json!([arg])
                } else {
                    arg.clone()
                };
                ("file", json!({"op": name, "from": from, "to": o.get("to")}))
            }
            "rename" => (
                "file",
                json!({"op": "rename", "path": arg, "name": o.get("to")}),
            ),
            "list" | "read" => ("file", json!({"op": name, "path": arg})),
            "edit" => (
                "file",
                json!({"op": "edit", "path": arg, "find": o.get("find"), "text": o.get("to"),
                    "all": truthy(o.get("all"))}),
            ),
            "append" => (
                "file",
                json!({"op": "append", "path": arg, "text": o.get("text")}),
            ),
            "delete" => {
                let paths = if arg.is_string() {
                    json!([arg])
                } else {
                    arg.clone()
                };
                ("file", json!({"op": "delete", "paths": paths}))
            }
            "url" | "goto" | "navigate" | "open_url" => ("open_url", json!({"url": arg})),
            "wait" => ("wait", json!({"ms": arg})),
            other => return Err(format!("bilinmeyen eylem: {other}")),
        };
        calls.push(DiveCall {
            name: name.into(),
            args,
            finish_on_success: false,
        });
    }
    // Fazlası hata değil: ilk SHORT_MAX_CALLS uygulanır, "end" yok sayılır
    // (kalanını model bir sonraki turda ekranı görerek verir).
    let truncated = calls.len() > SHORT_MAX_CALLS;
    calls.truncate(SHORT_MAX_CALLS);
    let say: String = obj
        .get("msg")
        .and_then(Value::as_str)
        .unwrap_or_default()
        .trim()
        .chars()
        .take(200)
        .collect();
    Ok(DiveReply {
        // Açıkça "ok":true denmişse "güncelleme yüklenemedi" bir yanıttır.
        failed: match obj.get("ok") {
            None | Some(Value::Null) => calls.is_empty() && admits_failure(&say),
            ok => !truthy(ok),
        },
        say,
        calls,
        end: truthy(obj.get("end")) && !truncated,
        look,
        note,
    })
}

/// Kısa şemada bir turdaki en fazla eylem (ör. üç satır + iki enter = 5).
pub const SHORT_MAX_CALLS: usize = 6;

/// Kısa şemadaki hedef: öğe numarası ya da görüntüye göre 0-1000 nokta
/// (piksel merkezine, ekran oranına çevrilir).
fn short_target(v: &Value) -> Value {
    let x = v.get("x").and_then(num);
    let y = v.get("y").and_then(num);
    if let Some(q) = v.get("q").and_then(Value::as_str) {
        let mut t = match (x, y) {
            (Some(x), Some(y)) => short_target(&json!({"x": x, "y": y})),
            _ => json!({}),
        };
        t["query"] = json!(q);
        return t;
    }
    match (x, y) {
        // Kesirli ve ≤1 ise eski 0-1 oranı, değilse 0-1000 tam sayı.
        (Some(x), Some(y)) if x > 1.0 || y > 1.0 || (x.fract() == 0.0 && y.fract() == 0.0) => {
            let f = |n: f64| (n.clamp(0.0, 999.0).floor() + 0.5) / 1000.0;
            json!({"point": {"x": f(x), "y": f(y)}})
        }
        (Some(x), Some(y)) => json!({"point": {"x": x, "y": y}}),
        _ => match v {
            Value::Number(_) => json!({"element": v}),
            Value::String(s)
                if s.trim()
                    .trim_start_matches('#')
                    .bytes()
                    .all(|b| b.is_ascii_digit()) =>
            {
                json!({"element": s.trim().trim_start_matches('#')})
            }
            other => other.clone(),
        },
    }
}

fn parse_call(item: &Value) -> Result<DiveCall, String> {
    let function = item.get("function").unwrap_or(item);
    let name = function
        .get("name")
        .or_else(|| function.get("tool"))
        .and_then(Value::as_str)
        .ok_or("çağrıda araç adı (name) yok")?
        .trim()
        .to_lowercase();
    let mut args = function
        .get("args")
        .or_else(|| function.get("arguments"))
        .or_else(|| function.get("parameters"))
        .cloned()
        .unwrap_or_else(|| json!({}));
    if let Value::String(s) = &args {
        args = serde_json::from_str(s).map_err(|_| format!("{name}: argümanlar JSON değil"))?;
    }
    let finish = item
        .get("finish_on_success")
        .or_else(|| args.get("finish_on_success"))
        .and_then(Value::as_bool)
        .unwrap_or(false);
    Ok(DiveCall {
        name,
        args,
        finish_on_success: finish,
    })
}

fn num(v: &Value) -> Option<f64> {
    v.as_f64().or_else(|| v.as_str()?.trim().parse().ok())
}

/// Hedefi çözümler. DeskDive gibi piksel ya da 0-1000 değerini kabul etmez.
pub fn parse_target(v: &Value) -> Result<Target, String> {
    if let Some(id) = element_id_of(v) {
        return Ok(Target::Element(id));
    }
    if let Some(q) = v.as_str() {
        let q = q.trim().trim_start_matches("query:").trim();
        return if q.is_empty() {
            Err("boş hedef".into())
        } else {
            Ok(Target::Query(q.to_string()))
        };
    }
    if let Some(q) = v.get("query").and_then(Value::as_str) {
        let q: String = q.trim().chars().take(80).collect();
        if !q.is_empty() {
            return Ok(match v.get("point").map(parse_target) {
                Some(Ok(Target::Point(x, y))) => Target::Described(x, y, q),
                _ => Target::Query(q),
            });
        }
    }
    let p = v.get("point").unwrap_or(v);
    let (x, y) = match p {
        Value::Array(a) if a.len() == 2 => (num(&a[0]), num(&a[1])),
        _ => (p.get("x").and_then(num), p.get("y").and_then(num)),
    };
    match (x, y) {
        (Some(x), Some(y)) if (0.0..=1.0).contains(&x) && (0.0..=1.0).contains(&y) => {
            Ok(Target::Point(x, y))
        }
        (Some(_), Some(_)) => Err(
            "hedef noktası 0-1 aralığında olmalı (ekran oranı; piksel ya da 0-1000 değil)".into(),
        ),
        _ => {
            Err("hedef yok: {\"point\":{\"x\":…,\"y\":…}} ya da {\"query\":\"etiket\"} ver".into())
        }
    }
}

/// `12`, `"#12"`, `{"element":12}`, `{"id":"12"}` → `"12"`.
fn element_id_of(v: &Value) -> Option<String> {
    let id = |v: &Value| match v {
        Value::Number(n) => n.as_u64().map(|n| n.to_string()),
        Value::String(s) => {
            let s = s
                .trim()
                .trim_start_matches('#')
                .trim_start_matches("el-")
                .trim();
            (!s.is_empty() && s.chars().all(|c| c.is_ascii_digit())).then(|| s.to_string())
        }
        _ => None,
    };
    match v {
        Value::Number(_) => id(v),
        Value::String(s) if s.trim().starts_with('#') || s.trim().starts_with("el-") => id(v),
        Value::Object(o) => o.get("element").or_else(|| o.get("id")).and_then(id),
        _ => None,
    }
}

fn keys_of(v: &Value) -> Result<Vec<String>, String> {
    let chord = v.get("chord").or_else(|| v.get("keys")).unwrap_or(v);
    let keys: Vec<String> = match chord {
        Value::Array(a) => a
            .iter()
            .filter_map(Value::as_str)
            .map(|s| s.trim().to_string())
            .collect(),
        Value::String(s) => s.split('+').map(|p| p.trim().to_string()).collect(),
        _ => Vec::new(),
    };
    let keys: Vec<String> = keys.into_iter().filter(|k| !k.is_empty()).collect();
    if keys.is_empty() {
        Err("key: tuş listesi (chord) boş".into())
    } else {
        Ok(keys)
    }
}

fn button_of(v: &Value) -> MouseButton {
    match v.get("button").and_then(Value::as_str).unwrap_or("left") {
        "right" | "sağ" => MouseButton::Right,
        "middle" | "orta" => MouseButton::Middle,
        _ => MouseButton::Left,
    }
}

fn single(name: &str, args: &Value) -> Result<DiveStep, String> {
    let target = || {
        args.get("target")
            .ok_or_else(|| format!("{name}: target yok"))
            .and_then(parse_target)
    };
    Ok(match name {
        "move" | "hover" => DiveStep::Move(target()?),
        "click" => DiveStep::Click {
            target: target()?,
            button: button_of(args),
            count: args
                .get("count")
                .and_then(Value::as_u64)
                .unwrap_or(1)
                .clamp(1, 2) as u8,
        },
        "double_click" => DiveStep::Click {
            target: target()?,
            button: MouseButton::Left,
            count: 2,
        },
        "right_click" => DiveStep::Click {
            target: target()?,
            button: MouseButton::Right,
            count: 1,
        },
        "scroll" => {
            let delta = args
                .get("delta")
                .and_then(num)
                .ok_or("scroll: delta yok")?
                .round() as i32;
            if delta == 0 || !(-20..=20).contains(&delta) {
                return Err("scroll: delta -20..20 arasında ve sıfırdan farklı olmalı".into());
            }
            DiveStep::Scroll {
                target: target()?,
                delta,
            }
        }
        "key" | "press_key" | "hotkey" => DiveStep::Key(keys_of(args)?),
        "text" | "type_text" | "type" => {
            let text = args
                .get("text")
                .and_then(Value::as_str)
                .ok_or("text: metin yok")?;
            if text.is_empty() {
                return Err("text: metin boş".into());
            }
            DiveStep::Text(text.to_string())
        }
        "wait" => DiveStep::Wait(args.get("ms").and_then(num).unwrap_or(500.0).max(0.0) as u64),
        "launch_app" | "open_app" => DiveStep::LaunchApp(
            args.get("app")
                .or_else(|| args.get("target"))
                .and_then(Value::as_str)
                .ok_or("launch_app: uygulama adı yok")?
                .trim()
                .to_string(),
        ),
        "open_url" | "url" => {
            let raw = args
                .get("url")
                .or_else(|| args.get("target"))
                .and_then(Value::as_str)
                .ok_or("open_url: adres yok")?
                .trim();
            let url = match crate::sites::resolve(raw) {
                Some(known) if !raw.starts_with("https://") => known.to_string(),
                _ => raw.to_string(),
            };
            DiveStep::OpenUrl(url)
        }
        "semantic_action" => {
            let intent = args
                .get("intent")
                .and_then(Value::as_str)
                .unwrap_or_default();
            let target = args
                .get("target")
                .and_then(Value::as_str)
                .unwrap_or_default()
                .trim();
            match intent {
                "launch_app" | "open_app" if !target.is_empty() => {
                    DiveStep::LaunchApp(target.to_string())
                }
                _ => {
                    return Err(format!(
                        "semantic_action: '{intent}' desteklenmiyor; yalnızca launch_app. Diğerleri için click ya da key kullan."
                    ))
                }
            }
        }
        "file" => DiveStep::File(serde_json::from_value(args.clone()).map_err(|_| {
            "dosya eylemi eksik; örnek: {\"mkdir\":\"Masaüstü/Ad\"}, {\"move\":[\"...\"],\"to\":\"klasör\"}, {\"rename\":\"...\",\"to\":\"yeni ad\"}, {\"edit\":\"...\",\"find\":\"eski\",\"to\":\"yeni\"}"
                .to_string()
        })?),
        "open_path" => DiveStep::OpenPath(
            args.get("path")
                .and_then(Value::as_str)
                .ok_or("open_path: yol yok")?
                .trim()
                .to_string(),
        ),
        "stop" => DiveStep::Stop,
        other => return Err(format!("bilinmeyen araç: {other}")),
    })
}

/// Çağrıyı adımlara çevirir (`action_block` birden çok adım verir).
pub fn steps_of(call: &DiveCall) -> Result<Vec<DiveStep>, String> {
    if call.name == "action_block" {
        let steps = call
            .args
            .get("steps")
            .and_then(Value::as_array)
            .ok_or("action_block: steps yok")?;
        if steps.is_empty() || steps.len() > MAX_CALLS {
            return Err(format!("action_block: 1-{MAX_CALLS} adım olmalı"));
        }
        let mut out = Vec::new();
        for step in steps {
            let obj = step.as_object().ok_or("action_block: adım nesne değil")?;
            if obj.len() != 1 {
                return Err("action_block: her adımda tek eylem olmalı".into());
            }
            let (name, args) = obj.iter().next().expect("tek anahtar");
            if name == "action_block" || name == "stop" {
                return Err("action_block içinde bu araç kullanılamaz".into());
            }
            out.extend(expand(name, args)?);
        }
        return Ok(out);
    }
    expand(&call.name, &call.args)
}

/// `text` bir `target` taşıyorsa önce o alana tıklanır, sonra yazılır.
fn expand(name: &str, args: &Value) -> Result<Vec<DiveStep>, String> {
    // Açık belgenin tamamını yenisiyle değiştirir: tıkla, hepsini seç, yaz.
    if name == "settext" {
        let mut steps = expand("text", args)?;
        if steps.len() != 2 {
            return Err("settext: \"in\":ID gerekli".into());
        }
        steps.insert(1, DiveStep::Key(vec!["ctrl".into(), "a".into()]));
        return Ok(steps);
    }
    let step = single(name, args)?;
    match (&step, args.get("target")) {
        (DiveStep::Text(_), Some(t)) => Ok(vec![
            DiveStep::Click {
                target: parse_target(t)?,
                button: MouseButton::Left,
                count: 1,
            },
            step,
        ]),
        _ => Ok(vec![step]),
    }
}

/// Metin gibi yazılmak istenen kısayol: {"type":"ctrl+a"}. Belgeye "ctrl+a"
/// yazılmasın diye tuşa çevrilir. Yalnızca zararsız düzenleme tuşları; görev
/// kısayollardan söz ediyorsa gerçekten metindir.
pub fn shortcut_in_text(text: &str, goal: &str) -> Option<Vec<String>> {
    const SAFE: [&str; 11] = [
        "backspace",
        "esc",
        "ctrl+a",
        "ctrl+c",
        "ctrl+v",
        "ctrl+s",
        "ctrl+f",
        "ctrl+h",
        "ctrl+l",
        "ctrl+end",
        "ctrl+home",
    ];
    let chord: String = text
        .to_lowercase()
        .split_whitespace()
        .collect::<Vec<_>>()
        .concat();
    let goal = fold(goal);
    let about_keys = goal.contains("ctrl")
        || goal.contains("kisayol")
        || goal
            .split(|c: char| !c.is_alphanumeric())
            .any(|w| w == "esc" || w == "backspace" || w.starts_with("tuş"));
    (!about_keys && SAFE.contains(&chord.as_str()))
        .then(|| chord.split('+').map(String::from).collect())
}

/// Yazılacak metin yalnızca bir tuşun adıysa o ad ("enter", "delete"). Silme ve
/// gönderme etkisi olduğu için tuşa çevrilmez, yazılmaz da: model uyarılır.
pub fn key_name_in_text(text: &str, goal: &str) -> Option<&'static str> {
    let word = fold(text);
    let about_keys = words(goal).any(|w| w == word || w.starts_with("tuş") || w == "kisayol");
    ["enter", "delete", "del", "tab"]
        .into_iter()
        .find(|k| *k == word && !about_keys)
}

fn words(s: &str) -> impl Iterator<Item = String> {
    fold(s)
        .split(|c: char| !c.is_alphanumeric())
        .filter(|w| !w.is_empty())
        .map(String::from)
        .collect::<Vec<_>>()
        .into_iter()
}

/// Ekran listesinde satır sonu "⏎" diye gösterilir; model bunu ya da ters bölü
/// ve "n" ikilisini geri yazarsa belgeye o karakterler girerdi. Kullanıcı
/// kendisi istediyse ve dosya yolunda (`C:\notlar`) dokunulmaz.
pub fn real_newlines(text: &str, goal: &str) -> String {
    let mut out = if goal.contains('⏎') {
        text.to_string()
    } else {
        text.replace('⏎', "\n")
    };
    if out.contains("\\n") && !goal.contains("\\n") {
        out = out
            .split_inclusive(char::is_whitespace)
            .map(|piece| {
                if in_path(piece) {
                    piece.to_string()
                } else {
                    piece.replace("\\r\\n", "\n").replace("\\n", "\n")
                }
            })
            .collect();
    }
    out
}

/// Ters bölüler bir dosya yolunun parçası mı?
fn in_path(piece: &str) -> bool {
    let first = piece.trim_start_matches(['"', '\'', '(']);
    let root = first.split('\\').next().unwrap_or_default();
    piece.contains(":\\")
        || piece.contains('%')
        || first.starts_with("\\\\")
        || first.starts_with(".\\")
        || (!root.is_empty() && crate::files::is_root_name(root))
}

/// Yazı ve dosya metni taşıyan adımlarda satır sonlarını düzeltir; yollara dokunmaz.
pub fn fix_newlines(step: &mut DiveStep, goal: &str) {
    match step {
        DiveStep::Text(t)
        | DiveStep::File(FileOp::NewFile { text: t, .. } | FileOp::Append { text: t, .. }) => {
            *t = real_newlines(t, goal);
        }
        DiveStep::File(FileOp::Edit { find, text, .. }) => {
            *find = real_newlines(find, goal);
            *text = real_newlines(text, goal);
        }
        _ => {}
    }
}

/// Türkçe büyük/küçük harf ve noktalı/noktasız i farkını yok sayan biçim.
pub fn fold(s: &str) -> String {
    s.chars()
        .flat_map(|c| match c {
            'İ' | 'I' | 'ı' => vec!['i'],
            other => other.to_lowercase().collect(),
        })
        .collect::<String>()
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

/// Etiketi öğe adlarıyla eşleştirir: önce tam eşleşme, sonra tek "içeren"
/// eşleşme. Belirsizse `None` (DeskDive: belirsiz hedefte tahmin etme).
pub fn match_label<'a, T>(query: &str, items: &'a [T], name: impl Fn(&T) -> &str) -> Option<&'a T> {
    let q = fold(query);
    if q.is_empty() {
        return None;
    }
    let exact: Vec<&T> = items.iter().filter(|e| fold(name(e)) == q).collect();
    if exact.len() == 1 {
        return Some(exact[0]);
    }
    if exact.len() > 1 {
        return None;
    }
    let partial: Vec<&T> = items
        .iter()
        .filter(|e| {
            let n = fold(name(e));
            !n.is_empty() && n.chars().count() <= 80 && n.contains(&q)
        })
        .collect();
    (partial.len() == 1).then(|| partial[0])
}

/// Tek görev oturumu. İstek her zaman aynı önekle başlar: sabit sistem
/// talimatı → sabit görev → en fazla [`MAX_EXCHANGES`] kısa geçmiş çifti
/// (o turun notları + modelin JSON yanıtı) → güncel ekran. Eski ekran
/// listeleri ve görüntüler geçmişe hiç girmez; önek değişmediği için EVREN
/// önbelleği (cached_tokens) korunur.
#[derive(Debug, Clone, Default)]
pub struct DiveSession {
    goal: Option<String>,
    history: Vec<(String, String)>,
    memo: Vec<String>,
}

impl DiveSession {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn is_empty(&self) -> bool {
        self.goal.is_none()
    }

    /// Görevi ilk kez belirler (sonraki çağrılar değiştirmez).
    pub fn start(&mut self, goal: &str) {
        if self.goal.is_none() {
            self.goal = Some(goal.to_string());
        }
    }

    /// Bu turun isteği: `notes` kısa bilgi (sonuçlar, uygulama), `screen`
    /// öğe listesi, `image` (mime, base64) yalnızca politika gerektirirse.
    pub fn request(
        &self,
        notes: &str,
        screen: &str,
        image: Option<(&str, String)>,
    ) -> Vec<ChatMessage> {
        let mut out = vec![ChatMessage::system(SYSTEM_V2)];
        if let Some(goal) = &self.goal {
            out.push(ChatMessage::user(format!("GÖREV: {goal}")));
        }
        for (n, a) in &self.history {
            out.push(ChatMessage::user(n.clone()));
            out.push(ChatMessage::assistant(a.clone()));
        }
        let mut text = if notes.is_empty() {
            screen.to_string()
        } else {
            format!("{notes}\n{screen}")
        };
        if !self.memo.is_empty() {
            text = format!("NOTLARIN: {}\n{text}", self.memo.join(" | "));
        }
        out.push(match image {
            Some((mime, b64)) => ChatMessage::user_with_image(text, mime, b64),
            None => ChatMessage::user(text),
        });
        out
    }

    /// Yeni istekte eski görevin notları (sayılar) güncel sanılmasın.
    pub fn forget_notes(&mut self) {
        self.memo.clear();
    }

    /// Modelin notunu görev boyunca saklar (en son [`MAX_MEMO`] tanesi).
    pub fn remember(&mut self, note: &str) {
        if !note.is_empty() && !self.memo.iter().any(|m| m == note) {
            self.memo.push(note.to_string());
            let extra = self.memo.len().saturating_sub(MAX_MEMO);
            self.memo.drain(..extra);
        }
    }

    /// Turu geçmişe ekler: ekran listesi olmadan, yalnızca notlar ve yanıt.
    pub fn record(&mut self, notes: &str, reply: &str) {
        let n = if notes.trim().is_empty() { "-" } else { notes };
        self.history.push((
            n.chars().take(600).collect(),
            reply.chars().take(400).collect(),
        ));
        let extra = self.history.len().saturating_sub(MAX_EXCHANGES);
        self.history.drain(..extra);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn line_marks_become_real_line_breaks_but_paths_do_not() {
        let fix = |t: &str| real_newlines(t, "listeye ekle");
        assert_eq!(fix("a⏎b"), "a\nb");
        assert_eq!(fix(r"süt\nekmek\r\npeynir"), "süt\nekmek\npeynir");
        for path in [
            r"C:\notlar\yeni.txt",
            r"Yol: C:\notlar\yeni.txt olsun",
            r"\\sunucu\notlar",
            r"Belgeler\notlar",
            "düz metin",
        ] {
            assert_eq!(fix(path), path);
        }
        assert_eq!(real_newlines("a⏎b", "⏎ işaretini yaz"), "a⏎b");
        assert_eq!(real_newlines(r"a\nb", r"koda \n yaz"), r"a\nb");

        let mut step = DiveStep::File(FileOp::Edit {
            path: r"C:\notlar\n.txt".into(),
            find: "a⏎b".into(),
            text: "c⏎d".into(),
            all: false,
        });
        fix_newlines(&mut step, "düzelt");
        let DiveStep::File(FileOp::Edit {
            path, find, text, ..
        }) = &step
        else {
            panic!("{step:?}");
        };
        assert_eq!(
            (path.as_str(), find.as_str(), text.as_str()),
            (r"C:\notlar\n.txt", "a\nb", "c\nd")
        );
    }

    #[test]
    fn a_lone_key_name_is_not_typed() {
        let back = Some(vec!["backspace".to_string()]);
        assert_eq!(shortcut_in_text("backspace", "son harfi sil"), back);
        assert_eq!(
            shortcut_in_text("backspace", "backspace kelimesini yaz"),
            None
        );
        assert_eq!(shortcut_in_text("backspace nedir", "not al"), None);
        assert_eq!(shortcut_in_text("delete", "satırı sil"), None);
        assert_eq!(key_name_in_text("Delete", "satırı sil"), Some("delete"));
        assert_eq!(key_name_in_text("enter", "gönder"), Some("enter"));
        assert_eq!(key_name_in_text("enter", "enter yaz"), None);
        assert_eq!(key_name_in_text("enter tuşu", "not al"), None);
        assert_eq!(key_name_in_text("ekmek", "not al"), None);
    }
    use crate::provider::{ContentPart, Role};

    #[test]
    fn finished_and_failed_are_told_apart() {
        for (raw, end, failed) in [
            (r#"{"a":[],"end":"true","msg":"Bitti"}"#, true, false),
            (r#"{"end":true,"msg":"Bitti"}"#, true, false),
            (r#"{"ok":false,"msg":"olmadı"}"#, false, true),
            (r#"{"end":true,"look":0}"#, true, false),
            (r#"{"a":[],"end":true,"ok":"false","msg":"x"}"#, true, true),
            (r#"{"a":[],"end":true,"ok":0}"#, true, true),
            (
                r#"{"a":[],"end":true,"ok":true,"msg":"Son güncelleme yüklenemedi."}"#,
                true,
                false,
            ),
        ] {
            let r = parse_reply(raw).unwrap();
            assert_eq!((r.end, r.failed), (end, failed), "{raw}");
        }
        for raw in [
            r#"{"tap":5,"end":true}"#,
            r#"{"press":"enter","end":true,"msg":"Bitti"}"#,
        ] {
            assert!(!parse_reply(raw).is_ok_and(|r| r.end), "{raw}");
        }
        for say in [
            "Yükleme başarısız oldu.",
            "Kaydetme başarısız.",
            "Dosyayı kaydedemedim.",
            "Dosya silinemedi.",
            "Uygulamayı açamadım.",
            "Mesaj gönderilemedi.",
            "Bunu yapamıyorum",
        ] {
            assert!(admits_failure(say), "{say}");
        }
        for say in [
            "Son güncelleme başarısız olmuş.",
            "Dosya bulunamadı.",
            "Virüs tespit edilemedi.",
            "Toplantı henüz başlamadı.",
            "Not kaydedildi.",
        ] {
            assert!(!admits_failure(say), "{say}");
        }
    }

    #[test]
    fn short_file_actions_and_paths() {
        for name in ["Masaüstü", "Resimler"] {
            let r = parse_reply(&format!(r#"{{"a":[{{"open":"{name}"}}]}}"#)).unwrap();
            assert!(matches!(
                r.calls[0].name.as_str(),
                "open_path" | "launch_app"
            ));
            assert!(
                r.calls[0].name == "open_path" || crate::apps::resolve(name).is_some(),
                "{name}"
            );
        }
        assert!(crate::apps::resolve("İndirilenler").is_some());
        let steps = |raw: &str| -> Vec<DiveStep> {
            let r = parse_reply(raw).unwrap();
            r.calls.iter().flat_map(|c| steps_of(c).unwrap()).collect()
        };
        assert_eq!(
            steps(
                r#"{"a":[{"newfile":"Belgeler/n.txt","text":"a\nb"},{"rename":"Belgeler/n.txt","to":"m"},{"open":"Belgeler/m.txt"},{"open":"https://example.org/a"},{"open":"notepad"}]}"#
            ),
            vec![
                DiveStep::File(FileOp::NewFile {
                    path: "Belgeler/n.txt".into(),
                    text: "a\nb".into()
                }),
                DiveStep::File(FileOp::Rename {
                    path: "Belgeler/n.txt".into(),
                    name: "m".into()
                }),
                DiveStep::OpenPath("Belgeler/m.txt".into()),
                DiveStep::OpenUrl("https://example.org/a".into()),
                DiveStep::LaunchApp("notepad".into()),
            ]
        );
        // Tek eylem "a" olmadan da anlaşılır; eksik hedef açıklanır.
        assert_eq!(steps(r#"{"mkdir":"Masaüstü/X","end":true}"#).len(), 1);
        let bad = parse_reply(r#"{"a":[{"move":["a"]}]}"#).unwrap();
        assert!(steps_of(&bad.calls[0]).unwrap_err().contains("mkdir"));
    }

    #[test]
    fn element_targets_in_every_form() {
        for v in [
            json!(12),
            json!("#12"),
            json!({"element":"12"}),
            json!({"id":12}),
            json!({"element":"el-12"}),
        ] {
            assert_eq!(parse_target(&v), Ok(Target::Element("12".into())), "{v}");
        }
        assert_eq!(
            parse_target(&json!("Kaydet")),
            Ok(Target::Query("Kaydet".into()))
        );
    }

    #[test]
    fn parses_deskdive_style_reply() {
        let r = parse_reply(
            r#"<think>x</think>{"say":"Kaydediyorum","calls":[{"name":"click","args":{"target":{"query":"Kaydet"}},"finish_on_success":true}]}"#,
        )
        .unwrap();
        assert_eq!(r.say, "Kaydediyorum");
        assert_eq!(r.calls.len(), 1);
        assert!(r.calls[0].finish_on_success);
        let steps = steps_of(&r.calls[0]).unwrap();
        assert_eq!(
            steps[0],
            DiveStep::Click {
                target: Target::Query("Kaydet".into()),
                button: MouseButton::Left,
                count: 1
            }
        );
    }

    #[test]
    fn parses_openai_tool_calls_with_string_arguments() {
        let r = parse_reply(
            r#"{"tool_calls":[{"type":"function","function":{"name":"key","arguments":"{\"chord\":[\"ctrl\",\"l\"]}"}}]}"#,
        )
        .unwrap();
        assert_eq!(
            steps_of(&r.calls[0]).unwrap(),
            vec![DiveStep::Key(vec!["ctrl".into(), "l".into()])]
        );
    }

    #[test]
    fn empty_calls_or_plain_text_finishes() {
        let r = parse_reply(r#"{"say":"Hesap makinesi açık, sonuç 42.","calls":[]}"#).unwrap();
        assert!(r.calls.is_empty());
        assert_eq!(r.say, "Hesap makinesi açık, sonuç 42.");
        let r = parse_reply("Tamamlandı.").unwrap();
        assert!(r.calls.is_empty());
        assert!(parse_reply("").is_err());
        assert!(parse_reply("{bozuk").is_err());
    }

    #[test]
    fn rejects_pixels_and_too_many_calls() {
        assert!(parse_target(&json!({"point":{"x":640,"y":300}})).is_err());
        assert_eq!(
            parse_target(&json!({"point":{"x":0.5,"y":0.25}})).unwrap(),
            Target::Point(0.5, 0.25)
        );
        assert_eq!(
            parse_target(&json!([0.1, 0.9])).unwrap(),
            Target::Point(0.1, 0.9)
        );
        let four = r#"{"calls":[{"name":"wait","args":{}},{"name":"wait","args":{}},{"name":"wait","args":{}},{"name":"wait","args":{}}]}"#;
        assert!(parse_reply(four).is_err());
    }

    #[test]
    fn action_block_flattens_and_scroll_sign_flips() {
        let call = DiveCall {
            name: "action_block".into(),
            args: json!({"steps":[
                {"click":{"target":{"point":{"x":0.5,"y":0.5}}}},
                {"type_text":{"text":"merhaba"}},
                {"press_key":{"chord":["enter"]}}
            ]}),
            finish_on_success: false,
        };
        let steps = steps_of(&call).unwrap();
        assert_eq!(steps.len(), 3);
        assert_eq!(steps[1], DiveStep::Text("merhaba".into()));
        let scroll = single(
            "scroll",
            &json!({"target":{"point":{"x":0.5,"y":0.5}},"delta":-8}),
        )
        .unwrap();
        assert_eq!(
            scroll.to_action(Some((10.0, 20.0)), None),
            Some(Action::Scroll {
                x: 10.0,
                y: 20.0,
                dx: 0,
                dy: 8
            }),
            "DeskDive'da negatif aşağı; bizde dy > 0 aşağı"
        );
        let launch = single(
            "semantic_action",
            &json!({"intent":"launch_app","target":"not defteri","expected_effect":"açılır"}),
        )
        .unwrap();
        assert_eq!(launch, DiveStep::LaunchApp("not defteri".into()));
        assert!(single(
            "semantic_action",
            &json!({"intent":"open_url","target":"x"})
        )
        .is_err());
        assert_eq!(
            single("open_url", &json!({"url":"e-Devlet"})).unwrap(),
            DiveStep::OpenUrl("https://www.turkiye.gov.tr".into())
        );
        assert_eq!(
            single("open_url", &json!({"url":"https://x.org/a"})).unwrap(),
            DiveStep::OpenUrl("https://x.org/a".into())
        );
    }

    #[test]
    fn label_match_is_turkish_case_insensitive_and_refuses_ambiguity() {
        let items = vec![
            "İLETİ GÖNDER",
            "Kaydet",
            "Farklı Kaydet",
            "Ara",
            "Arama kutusu",
        ];
        assert_eq!(
            match_label("ileti gönder", &items, |s| s),
            Some(&"İLETİ GÖNDER")
        );
        assert_eq!(match_label("kaydet", &items, |s| s), Some(&"Kaydet"));
        assert_eq!(match_label("farklı", &items, |s| s), Some(&"Farklı Kaydet"));
        assert_eq!(match_label("ar", &items, |s| s), None, "iki öğe içeriyor");
    }

    #[test]
    fn session_prefix_is_stable_and_history_has_no_screens() {
        let mut s = DiveSession::new();
        s.start("x yap");
        s.start("başka");
        let images = |m: &[ChatMessage]| {
            m.iter()
                .flat_map(|m| m.parts.iter())
                .filter(|p| matches!(p, ContentPart::Image { .. }))
                .count()
        };
        let first = s.request("", "EKRAN 1", Some(("image/jpeg", "AAA".into())));
        assert_eq!(images(&first), 1);
        for i in 0..10 {
            s.record(&format!("SONUÇ {i}"), r#"{"a":[],"end":false}"#);
        }
        let req = s.request("SONUÇ son", "EKRAN 2", Some(("image/jpeg", "BBB".into())));
        assert_eq!(req.len(), 2 + MAX_EXCHANGES * 2 + 1);
        assert_eq!(req[0].text(), SYSTEM_V2);
        assert_eq!(req[1].text(), "GÖREV: x yap", "görev hep kalır");
        assert_eq!(req[2].text(), "SONUÇ 7");
        assert_eq!(req[3].role, Role::Assistant);
        assert!(!req[2].text().contains("EKRAN"), "geçmişte ekran yok");
        assert_eq!(images(&req), 1);
        assert!(req.last().unwrap().text().contains("EKRAN 2"));
    }

    #[test]
    fn model_notes_survive_the_pruned_history() {
        let mut s = DiveSession::new();
        s.start("topla");
        let r = parse_reply(r#"{"a":[{"open":"calculator"}],"note":"sayılar 1000 ve 234"}"#);
        s.remember(&r.unwrap().note);
        s.remember("");
        for i in 0..8 {
            s.record(&format!("SONUÇ {i}"), "{}");
        }
        let last = |s: &DiveSession| s.request("SONUÇ", "EKRAN", None).pop().unwrap().text();
        assert!(last(&s).starts_with("NOTLARIN: sayılar 1000 ve 234\n"));
        s.forget_notes();
        assert!(!last(&s).contains("NOTLARIN"));
        // Küçük modelin farklı yazımları yanıtı bozmaz, notu da kaybettirmez.
        for (raw, note, calls) in [
            (r#"{"a":[{"click":5},{"note":"12 ve 30"}]}"#, "12 ve 30", 1),
            (r#"{"note":1250}"#, "1250", 0),
            (r#"{"note":"x","look":1}"#, "x", 0),
            (r#"{"click":5,"note":"12"}"#, "12", 1),
        ] {
            let r = parse_reply(raw).unwrap();
            assert_eq!((r.note.as_str(), r.calls.len()), (note, calls), "{raw}");
        }
        assert!(
            !parse_reply(r#"{"note":"x","end":true,"msg":"Bitti"}"#)
                .unwrap()
                .failed
        );
    }

    #[test]
    fn shortcut_written_as_text_becomes_a_key() {
        let keys = |t: &str| shortcut_in_text(t, "dosyayı kopyala").map(|k| k.join("+"));
        assert_eq!(keys("ctrl+a").as_deref(), Some("ctrl+a"));
        assert_eq!(keys("Ctrl + End").as_deref(), Some("ctrl+end"));
        assert_eq!(keys("esc").as_deref(), Some("esc"));
        for t in ["a+b", "Alt+F4", "Win+11", "ctrl+d", "ctrl+c kopyalar", ""] {
            assert_eq!(keys(t), None, "{t}");
        }
        for goal in ["nota ctrl + c yaz", "Kopyalama kısayolunu yaz", "ESC yaz"] {
            assert_eq!(shortcut_in_text("Ctrl+C", goal), None, "{goal}");
        }
    }

    #[test]
    fn first_action_is_found_in_a_partial_stream() {
        assert_eq!(first_action(r#"{"a":[{"cli"#), None);
        assert_eq!(
            first_action(r#"{"a":[{"click":12}"#),
            Some(json!({"click":12}))
        );
        assert_eq!(
            first_action(r#"{"a":[{"type":"a}b\"c","in":{"x":1}}, {"key""#),
            Some(json!({"type":"a}b\"c","in":{"x":1}}))
        );
        let r = parse_reply(r#"{"click":30,"end":true}"#).unwrap();
        assert!(r.end && r.calls.len() == 1 && r.calls[0].name == "click");
    }

    #[test]
    fn parses_short_schema() {
        let r = parse_reply(
            r#"{"a":[{"click":12},{"type":"e-devlet","in":5},{"key":"enter"}],"end":true}"#,
        )
        .unwrap();
        assert!(r.end && !r.look);
        let steps: Vec<DiveStep> = r.calls.iter().flat_map(|c| steps_of(c).unwrap()).collect();
        assert_eq!(steps.len(), 4, "type+in = tıkla + yaz");
        assert!(
            matches!(&steps[0], DiveStep::Click { target: Target::Element(id), .. } if id == "12")
        );
        assert!(
            matches!(&steps[1], DiveStep::Click { target: Target::Element(id), .. } if id == "5")
        );
        assert_eq!(steps[2], DiveStep::Text("e-devlet".into()));
        assert_eq!(steps[3], DiveStep::Key(vec!["enter".into()]));

        let r =
            parse_reply(r##"{"a":[{"dclick":{"x":500,"y":250}},{"rclick":"#3"}],"end":false}"##)
                .unwrap();
        let s0 = steps_of(&r.calls[0]).unwrap();
        assert!(
            matches!(&s0[0], DiveStep::Click { target: Target::Point(x, y), count: 2, .. }
            if (*x - 0.5005).abs() < 1e-9 && (*y - 0.2505).abs() < 1e-9)
        );
        let s1 = steps_of(&r.calls[1]).unwrap();
        assert!(matches!(
            &s1[0],
            DiveStep::Click {
                button: MouseButton::Right,
                ..
            }
        ));

        let r = parse_reply(r#"{"a":[{"look":1}],"end":false}"#).unwrap();
        assert!(r.look && r.calls.is_empty());
        let r = parse_reply(r#"{"a":[],"end":true,"msg":"Zaten açık."}"#).unwrap();
        assert!(r.end && r.say == "Zaten açık.");
        assert!(parse_reply(r#"{"a":[{"fly":1}]}"#).is_err());
        let many = r#"{"a":[{"wait":1},{"wait":1},{"wait":1},{"wait":1},{"wait":1},{"wait":1},{"wait":1}],"end":true}"#;
        let r = parse_reply(many).unwrap();
        assert_eq!(r.calls.len(), SHORT_MAX_CALLS);
        assert!(!r.end, "kesilen yanıt bitirmez");
        assert_eq!(
            parse_reply(r#"{"a":[{"text":"selam"}]}"#).unwrap().calls[0].name,
            "text"
        );
        let r = parse_reply(r#"{"a":[{"scroll":-5}]}"#).unwrap();
        assert!(matches!(
            &steps_of(&r.calls[0]).unwrap()[0],
            DiveStep::Scroll {
                delta: -5,
                target: Target::Point(..)
            }
        ));
    }
}
