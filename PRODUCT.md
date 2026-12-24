# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Mahasiswa yang mencatat pemasukan dan pengeluaran pribadi. Mereka membuka FinNote dalam tiga situasi: mencatat cepat setelah jajan (sebentar, di kampus atau di jalan), mengecek sisa budget sekilas sebelum membeli sesuatu, dan sesekali merekap atau mengekspor transaksi ke CSV.

## Product Purpose

FinNote adalah aplikasi pencatat keuangan (expense tracker) Android dengan batas anggaran bulanan. Tujuannya membuat pengguna tahu kondisi keuangannya dalam hitungan detik tanpa merasa dihakimi. Berhasil berarti transaksi tercatat cepat dan sisa budget terbaca sekilas.

## Positioning

"The Quiet Pocket Ledger": antarmuka tenang yang tidak mengintimidasi dan tidak menghakimi, dengan penyimpanan lokal penuh di SQLite di perangkat.

## Operating Context

- Dipakai di ponsel, sering dengan satu tangan dan dalam waktu singkat.
- Seluruh data tersimpan lokal di SQLite di perangkat.
- Transaksi memiliki tanggal, kategori, deskripsi, dan jumlah. Riwayat dikelompokkan per bulan.
- Pengembangan dan pengujian lewat terminal (Gradle, `make`, emulator).

## Capabilities and Constraints

- Kotlin dengan XML layout dan Material Design Components. Minimum SDK 24. Arsitektur single-activity.
- Fitur: catat pemasukan/pengeluaran, batas anggaran bulanan, riwayat per bulan, ekspor CSV, profil, dan status transaksi berupa pill di tengah atas untuk tambah/edit/hapus.
- Draft transaksi harus selamat dari kegagalan penyimpanan, rotasi, dan perpindahan tab. Tidak boleh ada simpan ganda.
- Terminologi: "Pemasukan" dan "Pengeluaran", "Batas anggaran" atau "Batas bulanan", "Transaksi".
- Belum diputuskan: ikon dan logo final, serta dukungan bahasa selain Indonesia.

## Brand Commitments

- Nama: FinNote. Filosofi: "The Quiet Pocket Ledger".
- Suara UI: Bahasa Indonesia yang netral dan ramah, singkat dan jelas, tanpa "Anda" formal dan tanpa slang. Hanya Bahasa Indonesia untuk saat ini.
- Pengeluaran memakai merah FinNote dan pemasukan memakai hijau FinNote.
- Font Inter sudah dipakai dan terpasang di aplikasi.

## Evidence on Hand

- README.md menjelaskan fitur, filosofi, dan alur verifikasi.
- 41 unit test, delapan regresi `TransactionPersistenceTest`, dan tes diskard form.
- Belum ada testimoni, jumlah pengguna, atau bukti pasar. Jangan mengarangnya.

## Product Principles

1. Terbaca dalam hitungan detik: kondisi keuangan harus jelas sekilas.
2. Tidak menghakimi: kondisi budget disampaikan dengan tenang, bukan lewat alarm.
3. Simpan lokal penuh: keberhasilan penyimpanan lokal di SQLite adalah sumber kebenaran utama, tanpa ketergantungan jaringan.
4. Input pengguna tidak boleh hilang diam-diam: draft dilindungi dan kegagalan memberi kesempatan mencoba lagi.
5. Cepat untuk satu tangan: mencatat harus ringkas dan mudah dijangkau.

## Accessibility & Inclusion

Tema gelap sistem, ukuran teks besar, mode animasi dimatikan (`ValueAnimator.areAnimatorsEnabled()`), target sentuh minimal 48dp, dan layout adaptif untuk jendela lebar dengan navigation rail. Pastikan konten punya `contentDescription` untuk TalkBack.
