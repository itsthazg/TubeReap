//! tubereap: an MVP port of youtube-dl to Rust.
//!
//! The source reference is youtube-dl commit
//! `41b8560994f9c9a6d1591cd48e0b5d768634b100` (Unlicense). Only the modules
//! listed in `PLAN.md` are ported; the Python tree is read-only.

pub mod cli;
pub mod downloader;
pub mod error;
pub mod extractor;
pub mod format_select;
pub mod http;
pub mod model;
pub mod util;
pub mod ytdl;

pub use error::{Error, Result};
pub use model::{Format, Thumbnail, VideoInfo};
