//! Command-line parsing for the MVP option set.
//!
//! The Python build uses optparse. We implement the same user-visible
//! behavior for the supported options, including exit status 2 for usage
//! errors, without pulling in a CLI framework.

use crate::error::{Error, Result};

/// Parsed command line.
#[derive(Debug, Clone, Default, PartialEq)]
pub struct Cli {
    pub format: Option<String>,
    pub output: Option<String>,
    pub list_formats: bool,
    pub dump_json: bool,
    pub help: bool,
    pub version: bool,
    pub urls: Vec<String>,
}

pub const HELP: &str = "\
Usage: tubereap [OPTIONS] URL [URL...]

Options:
  -f, --format FORMAT     Video format code, see --list-formats
  -o, --output TEMPLATE   Output filename template, see \"%(title)s.%(ext)s\"
  -F, --list-formats      List all available formats of the video
  -j, --dump-json         Print the video metadata as JSON
      --version           Print program version and exit
  -h, --help              Print this help text and exit
";

/// Parse arguments excluding the program name.
pub fn parse<I, S>(args: I) -> Result<Cli>
where
    I: IntoIterator<Item = S>,
    S: Into<String>,
{
    let mut cli = Cli::default();
    let mut args = args.into_iter().map(Into::into).peekable();
    let mut options_done = false;

    while let Some(arg) = args.next() {
        if options_done {
            cli.urls.push(arg);
            continue;
        }
        if arg == "--" {
            options_done = true;
            continue;
        }
        if arg == "-h" || arg == "--help" {
            cli.help = true;
            continue;
        }
        if arg == "--version" {
            cli.version = true;
            continue;
        }
        if arg == "-F" || arg == "--list-formats" {
            cli.list_formats = true;
            continue;
        }
        if arg == "--no-list-formats" {
            cli.list_formats = false;
            continue;
        }
        if arg == "-j" || arg == "--dump-json" {
            cli.dump_json = true;
            continue;
        }

        if let Some(value) = arg.strip_prefix("--format=") {
            cli.format = Some(require_non_empty("--format", value)?);
            continue;
        }
        if let Some(value) = arg.strip_prefix("--output=") {
            cli.output = Some(require_non_empty("--output", value)?);
            continue;
        }
        if arg == "-f" || arg == "--format" {
            cli.format = Some(next_value(&mut args, "-f/--format")?);
            continue;
        }
        if arg == "-o" || arg == "--output" {
            cli.output = Some(next_value(&mut args, "-o/--output")?);
            continue;
        }
        if let Some(value) = arg.strip_prefix("-f") {
            if !value.is_empty() {
                cli.format = Some(value.to_string());
                continue;
            }
        }
        if let Some(value) = arg.strip_prefix("-o") {
            if !value.is_empty() {
                cli.output = Some(value.to_string());
                continue;
            }
        }
        if arg.starts_with('-') && arg != "-" {
            return Err(Error::Usage(format!("no such option: {arg}")));
        }
        cli.urls.push(arg);
    }

    if !cli.help && !cli.version && cli.urls.is_empty() {
        return Err(Error::Usage(
            "You must provide at least one URL.".to_string(),
        ));
    }
    Ok(cli)
}

fn require_non_empty(option: &str, value: &str) -> Result<String> {
    if value.is_empty() {
        return Err(Error::Usage(format!(
            "{option} requires a non-empty argument"
        )));
    }
    Ok(value.to_string())
}

fn next_value<I>(args: &mut std::iter::Peekable<I>, option: &str) -> Result<String>
where
    I: Iterator<Item = String>,
{
    match args.next() {
        Some(value) if !value.is_empty() => Ok(value),
        _ => Err(Error::Usage(format!("{option} option requires 1 argument"))),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn parsed(args: &[&str]) -> Result<Cli> {
        parse(args.iter().copied())
    }

    #[test]
    fn parses_supported_options() {
        let cli = parsed(&[
            "-f",
            "best",
            "-o",
            "%(title)s.%(ext)s",
            "-F",
            "--dump-json",
            "https://example.test/v",
        ])
        .expect("parse");
        assert_eq!(cli.format.as_deref(), Some("best"));
        assert_eq!(cli.output.as_deref(), Some("%(title)s.%(ext)s"));
        assert!(cli.list_formats);
        assert!(cli.dump_json);
        assert_eq!(cli.urls, vec!["https://example.test/v"]);
    }

    #[test]
    fn parses_equals_and_attached_values() {
        let cli = parsed(&["--format=worst", "-fbest", "--output=x", "-oy", "u"]).expect("parse");
        assert_eq!(cli.format.as_deref(), Some("best"));
        assert_eq!(cli.output.as_deref(), Some("y"));
    }

    #[test]
    fn handles_double_dash_and_dash_url() {
        let cli = parsed(&["--", "-F", "-"]).expect("parse");
        assert!(!cli.list_formats);
        assert_eq!(cli.urls, vec!["-F", "-"]);
    }

    #[test]
    fn reports_usage_errors() {
        assert!(parsed(&["--bogus"]).is_err());
        assert!(parsed(&["-f"]).is_err());
        assert!(parsed(&[]).is_err());
        assert!(parsed(&["--format="]).is_err());
        assert!(parsed(&["--dump-json"]).is_err());
    }

    #[test]
    fn help_and_version_do_not_require_urls() {
        assert!(parsed(&["--help"]).expect("help").help);
        assert!(parsed(&["--version"]).expect("version").version);
    }

    #[test]
    fn accepts_multiple_urls() {
        let cli = parsed(&["https://a/1", "https://b/2"]).expect("parse");
        assert_eq!(cli.urls.len(), 2);
    }
}
