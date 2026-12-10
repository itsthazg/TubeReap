//! `tubereap` command-line entry point.

use tubereap::cli;
use tubereap::ytdl;

fn main() {
    std::process::exit(run());
}

fn run() -> i32 {
    let cli = match cli::parse(std::env::args().skip(1)) {
        Ok(cli) => cli,
        Err(err) => {
            eprintln!("ERROR: {err}");
            return 2;
        }
    };

    if cli.help {
        print!("{}", cli::HELP);
        return 0;
    }
    if cli.version {
        println!("{}", ytdl::VERSION);
        return 0;
    }

    ytdl::run_cli(&cli)
}
