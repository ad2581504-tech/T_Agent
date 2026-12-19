//! Tauri 2 masaüstü kabuğu — `src_tauri` kütüphanesi.
//!
//! Komutlar, durum yönetimi ve IPC yönlendirici buradan fachada olarak
//! dışa açılır. `main.rs` giriş noktasıdır.

pub mod commands;
pub mod floating;
pub mod ipc;
pub mod local_model;
pub mod state;
