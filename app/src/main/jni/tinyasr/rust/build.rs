fn main() {
    // 链入预编译的 TinyASR Rust 静态库 libtinyasr.a（arm64-v8a）。
    let lib_dir = std::path::PathBuf::from(env!("CARGO_MANIFEST_DIR"))
        .join("..")
        .join("lib")
        .join("arm64-v8a");
    println!("cargo:rustc-link-search=native={}", lib_dir.display());
    println!("cargo:rustc-link-lib=static=tinyasr");
}
