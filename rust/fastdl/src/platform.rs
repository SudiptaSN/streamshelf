//! OS-specific helpers, split by target: `platform_windows.rs` (tests on a PC) and
//! `platform_unix.rs` (Android/Linux: the same functions, mostly trivial).

#[cfg(windows)]
#[path = "platform_windows.rs"]
mod imp;

#[cfg(not(windows))]
#[path = "platform_unix.rs"]
mod imp;

pub use imp::*;

/// Writes a small file durably (fsynced before rename) so a power cut or sudden kill cannot leave
/// a zero-filled state file after atomic replacement.
pub fn write_synced(path: &std::path::Path, bytes: &[u8]) -> std::io::Result<()> {
    let mut file = std::fs::File::create(path)?;
    std::io::Write::write_all(&mut file, bytes)?;
    file.sync_all()
}
