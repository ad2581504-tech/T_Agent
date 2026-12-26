//! Ölçüm: standart girdideki her satırı maskeleyip yazar (bench/maskeleme).
use std::io::BufRead;
fn main() {
    for l in std::io::stdin().lock().lines() {
        println!("{}", agent_core::redaction::mask_text(&l.unwrap()));
    }
}
