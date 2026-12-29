/// Pure no-OS marker interval validator compiled to WebAssembly (`wasm32-unknown-unknown`).
#[no_mangle]
pub extern "C" fn is_valid_skip_interval(start_ms: i64, end_ms: i64, duration_ms: i64) -> i32 {
    if start_ms < 0 || end_ms <= start_ms || duration_ms <= 0 || end_ms > duration_ms {
        return 0;
    }
    let span = end_ms - start_ms;
    if span >= 5_000 && span <= 240_000 { 1 } else { 0 }
}
