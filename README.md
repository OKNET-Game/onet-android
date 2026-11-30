# onet-android
Source code Kotlin Android Studio, aset tema default, dan unit test UI/gameplay.

### Format Nama Branch: `<tipe>/<nomor-issue>-<deskripsi-singkat>`
Contoh: `feat/12-match-algorithm, fix/24-timer-freeze, docs/3-api-contract`

### Format Pesan Commit (Conventional Commits): `<tipe>(<area>): <ringkasan perubahan>`
- `feat(gameplay): implement 3-turn pathfinding validation`
- `fix(leaderboard): sort null country codes at bottom`
- `docs(api): add submit score request schema`
- `chore(setup): initialize retrofit client`

### Aturan Pull Request (PR):
- Setiap PR wajib menyertakan kata kunci `Closes #<nomor-issue>` (contoh: `Closes #12`) di kolom deskripsi agar Issue otomatis pindah ke **Done** saat di-merge.
- PR dari Frontend di-review oleh Frontend lainnya; PR dari Backend di-review oleh Backend lainnya.
