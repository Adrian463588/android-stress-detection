# Autonomous Engineering Backlog (StressDetectorWearPhone)

File ini digunakan oleh AI Agent dan Developer untuk melacak task tanpa kehilangan konteks (anti-context rot) selama eksekusi continuous loop 24/7.

---

## Active Epics & Stories

### [DONE] Epic 0: Headless Lightweight Android Virtual Runtime Setup
- [x] **Story 0.1**: Konfigurasi AOSP API 33 headless emulator (`codex_psikotes_api33`) dengan RAM clamped 1536MB.
- [x] **Story 0.2**: Buat skrip siklus hidup emulator (`start-emulator.ps1`, `stop-emulator.ps1`, `status-emulator.ps1`).
- [x] **Story 0.3**: Setup observasi UI via Mobile MCP (`@mobilenext/mobile-mcp`) dan `capture-ui-tree.ps1`.
- [x] **Story 0.4**: Bangun Fast-Fail loop harness (`run-fast-loop.ps1`).

---

### [TODO] Epic 1: Autonomous Verification & Parity Checks
- [ ] **Story 1.1**: Verifikasi startup HomeScreen pada emulator headless dan audit elemen accessibility tree.
- [ ] **Story 1.2**: Verifikasi integrasi model ONNX runtime pada runtime x86_64 headless.
- [ ] **Story 1.3**: Uji skenario Verbatim & Live PPG screen interaction via Mobile MCP synthetic gestures.

---

### [TODO] Epic 2: Quality & Anti-Slop Android Audit
- [ ] **Story 2.1**: Jalankan static analysis `./gradlew detekt ktlintCheck` dan perbaiki pelanggaran formatting.
- [ ] **Story 2.2**: Audit touch targets minimum 48dp pada seluruh tombol interaktif HomeScreen.
