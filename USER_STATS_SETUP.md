# Setup penghitung pengguna (Firebase)

Fitur ini aman dibuild tanpa Firebase (kartu menampilkan "—"). Agar angka muncul:

1. Buka https://console.firebase.google.com → **Add project**.
2. **Add app → Android**, package name: `id.mizzxproject.prime`.
   Unduh `google-services.json`, taruh di folder `app/` (sejajar `app/build.gradle.kts`).
3. **Build → Authentication → Sign-in method** → aktifkan **Anonymous**.
4. **Build → Firestore Database → Create database** (production mode).
5. (Tidak perlu) Dokumen `stats/global` dibuat otomatis oleh pengguna pertama.
6. Tab **Rules** → tempel isi `firestore.rules` → **Publish**.
7. Build ulang aplikasi. Angka tampil di **Pengaturan → Komunitas**.

Catatan:
- Yang dihitung adalah jumlah *instalasi* anonim. Uninstall lalu install ulang terhitung sebagai instalasi baru.
- Untuk melihat siapa saja yang aktif, buka koleksi `users` di Firebase Console (field `lastSeen`).
- Cantumkan pengumpulan data anonim ini di kebijakan privasi bila aplikasi dipublikasikan.
