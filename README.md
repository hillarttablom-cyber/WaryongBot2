# Ekran Alarmı — Android 9+

Bağımsız, manuel bildirim uygulaması. Hiçbir ekrana otomatik dokunmaz, ticaret kabul etmez veya kapatmaz. Diğer Android uygulamalarını değiştirmez. Ağ izni yoktur. Yalnızca kullanıcının ekran paylaşımı izni ile görsel örnekleri yerelde eşleştirir; tam ekran görüntüleri kaydetmez.

## GitHub'dan APK oluşturma

1. ZIP'i açın; `settings.gradle.kts`, `app` ve gizli `.github` klasörü depo kökünde olmalı.
2. Dosyaları GitHub'a, main dalına yükleyin.
3. Actions → Android APK Build → Run workflow. Başarılı olursa Artifacts → ScreenAlarm-APK.
4. ZIP artefaktını açıp içindeki debug APK'yı cihazınıza kurun.

## Cihazda ayarlama

1. Uygulamayı açın, istediğiniz uyarıları ve sesi seçip kaydedin.
2. Ekran üstü izni verin ve ekran alarmını başlatın; Android ekran paylaşımı iznini onaylayın.
3. İzlenecek ekrana (yatay veya dikey) geçin.
4. Ticaret/işlem penceresi açıkken **Ticaret Seç**: ekran donar. Dinamik yazı, eşya veya oyun alanı yerine sabit bir pencere köşesi/bölgesini (ör. değişmeyen buton kenarı) kutu içinde sürükleyip bırakın. Kutunun içinde yalnızca hedef görüntü bulunmalı.
5. Bir PM/mesaj zarfı görünürken **PM Seç**: simgenin kendisini kutu içine alın.
6. İlk algılamada kırmızı ticaret veya turuncu PM bandı ve ayrı sistem sesi gösterilir. Bant ekrana tıklamayı engellemez ve kısa süre sonra kaybolur. Kontrol panelindeki **Kapat** yalnızca bu alarm uygulamasını durdurur.
7. Fazla yanlış alarm varsa toleransı azaltın; görsel kaçıyorsa biraz artırın veya yeniden işaretleyin. Arayüz ölçeği/ekran çözünürlüğü değişirse yeniden kalibre edin.

## Bilinen sınırlar

- Bu bir ilk kaynak sürümüdür; gerçek Android cihazda ve SDK ile henüz doğrulanmamıştır.
- Sabit görsel eşleştirme kullanır, OCR değildir. Ticaret bölgesi aynı konumda kalmalı; PM seçilen sütunda yakın konumlarda aranır. Görsel görünürlüğü sınırlıysa bildirim kaçabilir.
- PM simgesi yanıp sönerken aynı uyarı 5 saniye kaybolmadığı sürece yeniden çalmaz. Aynı zarf üzerinde art arda gelen mesajların sayısını ayırt etmez.
- Ses için cihazın medya sesini açın.
- Android ekran paylaşımı tek oturum sınırlamasına tabi olabilir. Eşzamanlı başka bir ekran kayıt/yakalama uygulaması çalışıyorsa iki uygulamanın aynı anda ekran paylaşımı yapması mümkün olmayabilir. Bunun için diğer uygulama kaynaklarına müdahale edilmez.
- Android 14+ sürümlerinde ekran paylaşımı/örtüşen pencere kuralları cihaza göre değişebilir; tam ekran paylaşımı seçilmeli.
