//! Error type for the port.
//!
//! The Python original reports failures by raising exceptions that
//! `youtube_dl.main` turns into an exit status of 1 (or 2 for option
//! parsing). We model the same categories with one enum and never panic on
//! user input.

use std::fmt;
use std::io;

/// Errors surfaced to the CLI.
#[derive(Debug)]
pub enum Error {
    /// A recoverable runtime error with a user-facing message.
    Msg(String),
    /// Filesystem failure.
    Io(io::Error),
    /// Network/HTTP failure.
    Http(String),
    /// No extractor can handle the URL.
    Unsupported(String),
    /// Invalid command line.
    Usage(String),
    /// A transfer ended before the declared size.
    ContentTooShort { downloaded: u64, expected: u64 },
}

impl Error {
    /// Build a plain message error.
    pub fn msg(message: impl Into<String>) -> Self {
        Error::Msg(message.into())
    }
}

impl fmt::Display for Error {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            Error::Msg(message) => write!(f, "{message}"),
            Error::Io(err) => write!(f, "{err}"),
            Error::Http(message) => write!(f, "{message}"),
            Error::Unsupported(url) => write!(f, "Unsupported URL: {url}"),
            Error::Usage(message) => write!(f, "{message}"),
            Error::ContentTooShort {
                downloaded,
                expected,
            } => write!(f, "Downloaded {downloaded} bytes, expected {expected}"),
        }
    }
}

impl std::error::Error for Error {
    fn source(&self) -> Option<&(dyn std::error::Error + 'static)> {
        match self {
            Error::Io(err) => Some(err),
            _ => None,
        }
    }
}

impl From<io::Error> for Error {
    fn from(err: io::Error) -> Self {
        Error::Io(err)
    }
}

impl From<serde_json::Error> for Error {
    fn from(err: serde_json::Error) -> Self {
        Error::Msg(format!("JSON error: {err}"))
    }
}

/// Result alias used across the crate.
pub type Result<T> = std::result::Result<T, Error>;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn displays_messages() {
        assert_eq!(Error::msg("boom").to_string(), "boom");
        assert_eq!(
            Error::Unsupported("ftp://x".into()).to_string(),
            "Unsupported URL: ftp://x"
        );
        assert_eq!(
            Error::ContentTooShort {
                downloaded: 3,
                expected: 5
            }
            .to_string(),
            "Downloaded 3 bytes, expected 5"
        );
    }
}
