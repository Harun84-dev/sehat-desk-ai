# Referensi penggunaan HP yang aman & sehat

Edukatif untuk dewasa sehat, **bukan diagnosis**. Ambang bertanda *heuristik* adalah pilihan aplikasi (ubah di `core/Calc.kt`, objek `T`).

| # | Topik | Temuan / rekomendasi | Dipakai di | Sumber |
|---|-------|----------------------|------------|--------|
| R1 | Durasi / jeda mata | Aturan 20-20-20: tiap 20 menit lihat objek ±6 m (20 kaki) ≥20 detik. Kedipan bisa turun sekitar separuh saat menatap layar. (Catatan: bukti klinis aturan ini terbatas, tetapi AAO & AOA merekomendasikannya.) | Pengingat jeda mata, `SessionTracker` | AAO: https://aao.org/newsroom/news-releases/detail/protect-your-eyes-from-too-much-screen-time ; Axios 2024 (catatan bukti): https://www.axios.com/2024/09/05/dry-eye-screens-20-20-20-rule |
| R2 | Jarak | Jarak HP kelompok bergejala 30±6 cm vs tanpa gejala 35±7 cm; disarankan menjauhkan bila <35 cm. Rata-rata habitual ±36,8 cm (n=237). Setelah 60 menit membaca, jarak mendekat (29,2 → 27,8 cm) dan keluhan mata naik. | `DIST_WARN_CM=35`; `DIST_BAD_CM=25` (heuristik) | Ramteke 2023 https://pmc.ncbi.nlm.nih.gov/articles/PMC10920617 ; https://pmc.ncbi.nlm.nih.gov/articles/PMC8093538 ; https://pubmed.ncbi.nlm.nih.gov/27716998/ |
| R3 | Postur leher | Beban leher (model): 15° ≈ 12 kg, 30° ≈ 18 kg, 45° ≈ 22 kg, 60° ≈ 27 kg. Saran: pandang HP dengan tulang belakang netral, turunkan mata bukan kepala. | Saran "angkat HP" | Hansraj 2014 — ringkasan https://www.npr.org/sections/thetwo-way/2014/11/20/365473750/keep-your-head-up-text-neck-can-take-a-toll-on-the-spine ; tinjauan https://pmc.ncbi.nlm.nih.gov/articles/PMC12775622 |
| R4 | Postur nyata | Pengguna HP rata-rata menunduk 33–45° (terbesar saat mengetik, duduk). Survei lapangan: 45–50°, jauh di atas ±15° yang dianggap aman untuk otot leher. | Ambang `GAZE_WARN/BAD` (heuristik) | Lee 2015 https://pubmed.ncbi.nlm.nih.gov/25323467/ ; https://pmc.ncbi.nlm.nih.gov/articles/PMC9030495 |
| R5 | Kedipan | Kedipan turun drastis saat bermain/membaca di HP (anak: 20,8 → 8,9/menit pada menit pertama). Pengukuran kedip sangat bervariasi (±12/menit antar-hari). | Peringatan kedip (`BLINK_LOW=8`, butuh 3 pengukuran berturut-turut) | https://pmc.ncbi.nlm.nih.gov/articles/PMC9169596 ; https://pmc.ncbi.nlm.nih.gov/articles/PMC9927758/ |
| R6 | Cahaya | Layar jauh lebih terang dari sekitar membuat mata bekerja lebih keras → samakan kecerahan layar dengan cahaya ruang. Dimmed (±20 lx) menurunkan performa interaksi HP. Filter cahaya biru **tidak** terbukti mengurangi ketegangan mata. | Peringatan gelap+terang, silau | AAO https://aao.org/newsroom/news-releases/detail/protect-your-eyes-from-too-much-screen-time ; https://link.springer.com/10.1007/978-3-030-29387-1_26 |
| R7 | Malam hari | Membaca di perangkat bercahaya sebelum tidur: tidur +±10 menit lebih lama, melatonin ditekan, jam sirkadian tertunda, kurang waspada esok pagi. | Peringatan larut malam | Chang 2015 https://pubmed.ncbi.nlm.nih.gov/25535358/ |
| R8 | Anak | WHO 2019: bayi <1 th tanpa layar; 2–4 th ≤1 jam/hari. (Ada kritik bahwa bukti batas durasi lemah.) | Rencana "mode anak" | https://www.who.int/publications/i/item/9789241550536 ; kritik https://komonews.com/news/nation-world/un-no-screen-time-for-babies-only-1-hour-for-kids-under-5-04-24-2019-182004214 |
| R9 | Fitur dari desktop | OSHA (jarak layar komputer 50–100 cm), WHO 2020 aktivitas & perilaku sedentari, Cochrane ergonomi — tetap berlaku untuk laptop/tablet di meja. | — | lihat `health_report.py` desktop |

## Rekomendasi praktis (ringkas)
1. Jauhkan HP ≥35 cm; perbesar huruf, bukan dekatkan layar.
2. Angkat HP mendekati tinggi mata, sandarkan siku; turunkan mata, bukan kepala.
3. Tiap 20 menit: lihat jauh 20 detik + kedip penuh. Tiap ±60 menit: jeda 5–10 menit, berdiri, regangkan leher/bahu.
4. Hindari memakai HP di ruang gelap dengan layar terang; hindari berbaring.
5. Kurangi layar menjelang tidur.

## Batasan (jujur)
- Sudut "postur" dari akselerometer = **proxy** (sudut layar). Mata bisa melirik ke bawah tanpa leher menunduk, dan sebaliknya.
- Jarak dari kamera depan: model lubang jarum dengan jarak antar-pupil 63 mm; **kalibrasi** 1x disarankan. Akurasi cukup untuk "dekat/ideal", bukan pengukuran presisi.
- Kedipan dari ML Kit (probabilitas mata terbuka) pada ±9 fps bisa melewatkan kedipan cepat → perkiraan kasar.
- Lux dari sensor cahaya di depan HP bisa terhalang tangan/kantong.
