# OLDB ortak çalışma düzeni

Codex ve Cursor için ortak başlangıç noktası GitHub'daki iki deponun main dalıdır.

- Ana depo oldb-backend, oldb-frontend ve deploy klasörlerini içerir.
- oldb-mobile ayrı bir Git deposudur. Mobil işlemlerde o klasördeki AGENTS.md dosyasını da oku.
- Önce ilgili depoda git status -sb ve git fetch origin main ile durumu kontrol et. Yerel değişiklikleri koru.
- Aynı anda çalışırken her görev için ayrı dal ve çalışma dizini kullan. Aynı dosya üzerinde eşzamanlı düzenleme yapmadan önce görevleri koordine et.
- Her iş paketinin kapsamını kullanıcıyla netleştir. Bitirirken değişen dosyaları, test sonuçlarını ve kalan işleri bildir.
- Push, veri aktarımı ve canlı işlemleri için ayrı onay al. Sırları ve yerel yedekleri commit etme.

## Yeni çalışma dizini

    git clone https://github.com/huseyin-kadioglu/oldb.git
    cd oldb
    git clone https://github.com/huseyin-kadioglu/oldb-mobile.git oldb-mobile

Cursor'da OLDB.code-workspace dosyasını aç. Codex'te aynı ana dizini seç.
Eşzamanlı çalışma için ikinci bir dizinde aynı kurulumu kullan. Araçlar arasındaki
devirde depo, dal, commit ve test sonuçlarını paylaş. Bir depodaki push diğerini güncellemez.
