# İz

İki Android telefon için canlı konum takibi. Biri haritada izler, diğeri konumunu paylaşır.

- Eşleşme: takip eden telefon 9 harfli bir kod gösterir, paylaşan telefon kodu yazıp onaylar.
- Konumlar koddan türeyen anahtarla (AES-GCM) şifrelenir; herkese açık MQTT sunucuları (broker.emqx.io, broker.hivemq.com) yalnızca şifreli bayt taşır. Hesap ya da API anahtarı gerekmez.
- Harita: OpenStreetMap verisiyle CARTO Voyager karoları.
- Paylaşan taraf her an mola verebilir ya da paylaşımı bitirebilir; haritaya bakıldığında görür.

APK: https://github.com/dvlvnt/-z/releases/download/latest/iz.apk
