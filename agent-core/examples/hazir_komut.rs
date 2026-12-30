//! Ölçüm: standart girdideki her cümle için hazır komutun ne yapacağını yazar
//! (bench/results/elli-cumle).
use std::io::BufRead;
fn main() {
    for l in std::io::stdin().lock().lines().map_while(Result::ok) {
        match agent_core::fastpath::match_goal(&l) {
            None => println!("MODEL"),
            Some(c) => {
                let steps: Vec<String> = c
                    .steps
                    .iter()
                    .map(|s| format!("{:?}x{}", s.action, s.repeat))
                    .collect();
                println!("{} | {} | {}", c.id, c.summary, steps.join("; "));
            }
        }
    }
}
