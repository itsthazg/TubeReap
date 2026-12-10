//! Extractor registry and shared infrastructure.

pub mod common;
pub mod generic;
pub mod vimeo;

pub use common::{Extraction, InfoExtractor};

/// Whether a URL belongs to one of the site extractors. `GenericIE` handles
/// everything else.
pub fn registered_url(url: &str) -> bool {
    vimeo::suitable(url)
}

/// Dispatch a URL to the first suitable extractor.
pub fn extract(http: &crate::http::HttpClient, url: &str) -> crate::error::Result<Extraction> {
    if vimeo::suitable(url) {
        vimeo::VimeoIE.extract(http, url)
    } else {
        generic::GenericIE.extract(http, url)
    }
}
