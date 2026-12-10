//! Model çıktısından JSON nesnelerini dayanıklı biçimde çıkarma.
//!
//! Görsel dil modelleri "yalnızca JSON üret" talimatına rağmen şunları
//! yapabilir: `<think>…</think>` bloğu eklemek, JSON'u ```json bloğuna
//! sarmak, önüne/arkasına açıklama yazmak veya **iki JSON nesnesini art arda**
//! döndürmek (`{…}{…}`). Canlı testte sonuncusu "trailing characters"
//! hatasıyla görevi bitirdi. Bu modül metindeki üst düzey JSON nesnelerini
//! sırayla bulur; çağıran taraf ilk işe yarayanı seçer.

use serde_json::Value;

/// `<think>…</think>` bloğunu atar (kapanmamış blok varsa olduğu gibi bırakır).
pub fn strip_think(raw: &str) -> &str {
    match raw.rfind("</think>") {
        Some(i) => &raw[i + "</think>".len()..],
        None => raw,
    }
}

/// Metindeki üst düzey JSON **nesnelerini** sırayla döndürür.
///
/// Her `{` konumundan bir JSON değeri okunmaya çalışılır; başarılı olursa
/// nesnenin sonuna atlanır, olmazsa bir sonraki `{` denenir. Böylece
/// art arda gelen nesneler, kod blokları ve araya giren metin sorun olmaz.
pub fn json_objects(raw: &str) -> Vec<Value> {
    let text = strip_think(raw);
    let mut out = Vec::new();
    let mut pos = 0usize;
    while pos < text.len() {
        let Some(rel) = text[pos..].find('{') else {
            break;
        };
        let start = pos + rel;
        let mut iter = serde_json::Deserializer::from_str(&text[start..]).into_iter::<Value>();
        match iter.next() {
            Some(Ok(v)) if v.is_object() => {
                out.push(v);
                pos = start + iter.byte_offset().max(1);
            }
            _ => pos = start + 1,
        }
    }
    out
}

/// İlk JSON nesnesini `T` olarak çözen değeri döndürür.
pub fn first_as<T: serde::de::DeserializeOwned>(raw: &str) -> Option<T> {
    json_objects(raw)
        .into_iter()
        .find_map(|v| serde_json::from_value::<T>(v).ok())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn finds_concatenated_objects() {
        let v = json_objects(r#"{"a":1}{"b":2}"#);
        assert_eq!(v.len(), 2);
        assert_eq!(v[0]["a"], 1);
        assert_eq!(v[1]["b"], 2);
    }

    #[test]
    fn skips_noise_and_code_fences() {
        let v = json_objects("Plan:\n```json\n{\"a\":{\"x\":[1,2]}}\n```\nbitti {bozuk");
        assert_eq!(v.len(), 1);
        assert_eq!(v[0]["a"]["x"][1], 2);
    }

    #[test]
    fn ignores_think_block() {
        let v = json_objects("<think>{\"no\":1}</think>\n{\"yes\":1}");
        assert_eq!(v.len(), 1);
        assert_eq!(v[0]["yes"], 1);
    }

    #[test]
    fn braces_inside_strings_are_fine() {
        let v = json_objects(r#"{"t":"a } b {"} {"u":2}"#);
        assert_eq!(v.len(), 2);
    }

    #[test]
    fn first_as_picks_first_matching_shape() {
        #[derive(serde::Deserialize)]
        struct V {
            verified: bool,
        }
        let v: V = first_as(r#"{"note":"x"} {"verified":true}"#).unwrap();
        assert!(v.verified);
    }
}
