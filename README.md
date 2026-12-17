# Project SQL MCP

PostgreSQL ve Sybase veritabanlarını kodlama asistanına **yalnız okuma** için açan MCP sunucusu. **Spring Boot 4.2, Java 21, Gradle.** Varsayılan mod HTTP'dir: aynı portta Streamable HTTP MCP (`/mcp`) ve REST (`/api/sql/*`). `--stdio` ile istemcinin başlattığı stdio MCP olur. Yalnız `config.json` içinde tanımlı veritabanlarına bağlanır; bağlantı bilgileri, tablo izinleri ve hassas kolonlar dahil tüm uygulama ayarları bu dosyadadır.

## Hızlı erişim

- **Başlangıç** — [Proje yapısı](#proje-yapısı) · [Kurulum](#kurulum) · [Ayarlar](#ayarlar) · [Sorgu izni](#sorgu-izni-varsayılan-kapalı) · [Araçlar](#araçlar)
- **OpenCode kurulumu** — [Stdio ile otomatik başlatma](OPENCODE.md#stdio-ile-bağlantı) · [HTTP ile bağlantı](OPENCODE.md#streamable-http-ile-bağlantı) · [Bağlantı testi](OPENCODE.md#bağlantıyı-doğrula)
- **HTTP ve REST** — [Sunucuyu başlatma](BAGLANTI.md#http-sunucusu) · [Token oluşturma ve yenileme](BAGLANTI.md#http-token-yönetimi) · [REST uçları ve örnek istekler](BAGLANTI.md#rest-istekleri)
- **Veritabanı** — [Şema kataloğu ve tablo detayları](#şema-kataloğu-ve-tablo-detayları) · [SQL üretme ve çalıştırma](#sql-üretme-ve-çalıştırma)
- **Bağlantı rehberi** — [Diğer istemciler](BAGLANTI.md#stdio-ile-bağlanma) · [Sorun giderme](BAGLANTI.md#sorun-giderme)

## Şema kataloğu ve tablo detayları

Bu iki iş **yalnız REST'tedir** (`/api/sql/sema-aktar`, `/api/sql/tablo-aktar`); model bağlamı doldurmasın diye MCP araç listesinde yoklar. Her iki servis de varsayılan olarak yalnızca JSON bilgi döndürür. `kaydet: true` verirsen yerel dosya üretir ve özet döner. Erişim denetimi ve mevcut denetim günlüğü her iki modda da çalışır.

[REST uçları ve JSON gövdeleri](BAGLANTI.md#rest-istekleri)

### Yalnızca bilgi al

Şema listesini almak için `POST /api/sql/sema-aktar` çağır.

```json
{"hedef":"sybase","sema":"insan_kaynaklari"}
```

Tek tablo için paket oluşturmadan `POST /api/sql/tablo-aktar` çağır.

```json
{"hedef":"sybase","sema":"insan_kaynaklari","tablo":"personel"}
```

### Yalnızca kullanacağın tabloları kaydet

1. `/api/sql/sema-aktar` ile katalog oluştur. Yanıttaki `paket` değerini sakla.

```json
{"hedef":"sybase","sema":"insan_kaynaklari","takma_ad":"sybase_personel","kaydet":true}
```

2. `/api/sql/tablo-aktar` isteğinde örnek paket kimliğini gerçek değerle değiştir. Aynı kimlikle istediğin tabloları tek tek ekle. Diğer tablolar yalnızca katalogda görünür.

```json
{"hedef":"sybase","sema":"insan_kaynaklari","paket":"aktarim-123456","tablo":"personel","kaydet":true}
```

### Tüm detayları al

`/api/sql/tablo-aktar` ile tek çağrıda yeni bir katalog ve tüm tablo dosyalarını oluştur.

```json
{"hedef":"sybase","sema":"insan_kaynaklari","takma_ad":"sybase_personel","full":true,"kaydet":true}
```

Mevcut paketi tamamlamak için aynı isteğe `paket` ekle. Bu durumda ilk kataloğun kapsamı kullanılır. Var olan klasörler korunur. Şemaya sonradan eklenen tablolar için yeni paket aç. `full: true` ile `tablo` birlikte verilmez. `kaydet` yoksa tüm detaylar JSON olarak döner. Büyük şemalarda bu yanıt çok uzun olabilir. Dosya modunda `tabloSayisi` yeni yazılan, `atlanan` zaten mevcut, `hataSayisi` ise başarısız tablo sayısıdır. Hata varsa `hatalar` alanında hata dosyasının yolu döner.

`hedef` bağlantı kaydıdır. `sema` zorunludur ve izinli olmalıdır. `takma_ad` verilmezse ayarlardaki `veritabani`, o da boşsa hedef adı kullanılır. Takma ad ve şema için harf, rakam, tire veya alt çizgi kullan.

### Dosya düzeni

`project-sql.cikti-klasoru` (varsayılan `ciktilar`) altındaki `aktarim-<benzersiz>/<veritabanı>/<şema>/<tablo>/` yolunda yalnızca detayı kaydedilen tablolar için klasör oluşturulur. Örneğin `sybase_personel/dbo/personel/personel.md` yalnızca personel tablosunu anlatır. Dosya sistemine uygun olmayan veya aynı dizinde çakışan adlar için gerçek tablo adı ile klasör adı eşlemesi aktarım raporunda bulunur.

| Şemaya göre konum | İçerik |
|---|---|
| `personel/personel.md` | Kolon adları, tipleri, NULL durumu, varsa açıklamalar, indeksler ve ortak ilişki belgesine bağlantı |
| `personel/personel.json` | Tablo yapısı, kolonlar, DDL taslağı, indeksler ve uyarılar |
| `personel/personel.parquet` | Tabloya ait tek satırlık özet (şema, tablo adı, açıklama) |
| `personel/kolonlar.parquet` | Her kolon için ad, tip, NULL durumu ve açıklama |
| `personel/personel.sql` | Yapısal DDL taslağı |
| `personel/indeksler.json`, `personel/indeksler.parquet` | Yalnızca personel tablosunun indeksleri |
| `iliskiler.json`, `iliskiler.md`, `iliskiler.parquet` | Şema düzeyinde tekilleştirilmiş fiziksel ilişkiler. İlişki bulunmazsa liste boş kalır. |
| `tablolar.json` | Şemada görülebilen tabloların sayısı, adları, açıklamaları ve göreli klasörleri. Klasör adı planlanan konumu gösterir. Detay kaydedilene kadar bu klasör oluşmaz. |
| `tablolar.parquet` | Aynı listedeki tabloların şema, ad ve açıklamaları |

Aktarım raporu paket kökünde, `<cikti-klasoru>/aktarim-<benzersiz>/aktarim-raporu.json` yolundadır. Şema kayıt yanıtındaki `rapor` alanı bu dosyayı, `dizin` alanı şemayı gösterir. Tablo adı `kolonlar` veya `indeksler` ise çakışmayı önlemek için tablo dosyalarına `.tablo` eki gelir. Örneğin `kolonlar/kolonlar.tablo.parquet` tablo özetidir ve `kolonlar/kolonlar.parquet` kolon tanımlarıdır.

Aktarım izinli normal ve bölümlü ana tabloları kapsar. Görünümler, ayrı PostgreSQL alt bölümleri ve dış tablolar kapsam dışıdır. 300 kayıtlık listeleme sınırı uygulanmaz. Satır verisi dışa aktarılmaz. Şema açıklamaları ve DDL hassas bilgi içerebilir. Paketi paylaşmadan önce incele.

Raporu olmayan paketler tamamlanmamıştır. Bilgi tabanına aktarım ayrı bir işlemdir. Java, `KNOWLEDGE_ROOT` kullanmaz ve elle yazılan notları değiştirmez.

Parquet yazıcısı JAR içindedir. Python veya DuckDB gerektirmez. Gradle, `libs/parquet-format-structures-1.15.2.jar` mevcutsa onu kullanır, aksi halde Maven bağımlılığını çözer.

## Proje yapısı

Katmanlar yukarıdan aşağıya çağrılır; alt katman üsttekini bilmez.

| Paket | Görev |
|---|---|
| `controller` | REST (`SqlRestController`), token yenileme, sorgu izni aç/kapat (`SorguIzniController`), hata yanıtları (`ApiHataYakalayici`), istek DTO'ları |
| `mcp` | MCP araç tanımları (`McpAraclari`: araç adı → servis metodu), Spring AI'ye verilen araç listeleri ve ayarlar (`McpSunucuYapilandirmasi`), stdio taşıyıcısı (`StdioMcpSunucusu`). MCP sunucusunu ve `/mcp` ucunu **Spring AI** (`spring-ai-starter-mcp-server-webmvc`) kurar; projede MCP controller'ı yoktur. Araçlar yalnız business servislerini çağırır |
| `business` | İş kuralları: `SqlSorguServisi`, `SemaAktarimServisi`, `SqlUretimServisi`, ortak akış `IslemYurutucu` (denetim kaydı, eş zamanlılık, hata çevirisi), `SorguIzniServisi`, `TokenServisi` |
| `dao` | Veritabanına özgü SQL: `PostgresDao`, `SybaseDao`, ortak `VeritabaniDao`, `DaoFabrikasi` |
| `jdbc` | Düz JDBC: sürücü seçimi ve bağlantı (`PostgresBaglantiAcici`, `SybaseBaglantiAcici`), bağlantı zaman aşımı, sorgu bekçisi |
| `kural` | SQL ayrıştırma ve güvenlik kuralları (`SqlMetni`, `SqlKurallari`) |
| `config` | `ProjectSqlProperties` (config.json), doğrulama, token filtresi (`/mcp` dahil tüm HTTP istekleri) |
| `model`, `hata`, `cli` | Ayar modeli ve tablo tanımı; `SqlHatasi`; komut satırı modları |

JPA/Hibernate yoktur; veri erişimi düz JDBC'dir ve her çağrı kendi bağlantısını açıp kapatır (havuz yok).

## Kurulum

### IntelliJ IDEA

1. Klasörü **Open** ile açın; Gradle projesi olarak içe aktarılır. Settings → Build Tools → Gradle → **Gradle JVM: 21**.
2. Çalıştırma listesinde iki hazır ayar gelir ([.run](.run)):
   - **Project SQL MCP (HTTP)**: sunucuyu 8091 portunda açar.
   - **Project SQL MCP (Baglanti kontrolu)**: `--kontrol postgre` ile bağlanır, sürümü yazar ve çıkar.
3. [config.ornek.json](config.ornek.json) dosyasını proje klasöründe `config.json` adıyla kopyalayıp bağlanılacak veritabanlarını doldurun. Çalıştırma ayarları onu kendiliğinden okur; `.run` dosyalarında yalnız port (`PROJECT_SQL_PORT`) vardır, bağlantı bilgisi yoktur.

### Terminal (Gradle)

```powershell
./gradlew bootJar
```

Sonuç tek dosyadır: `build/libs/project-sql-mcp.jar`. Çalıştırmak için Java 21 veya üzeri gerekir; Gradle'ı çalıştıran JDK 21 olmalıdır (Java 25 ile Gradle 8.14 açılmaz). İş yerinde iç depo (Nexus/Artifactory) kullanılıyorsa `build.gradle` içindeki `repositories` bölümüne eklenir.

### Çalışma modları

| Komut | Ne yapar |
|---|---|
| `java -jar project-sql-mcp.jar` | HTTP: REST + MCP `/mcp`, `127.0.0.1:8091` |
| `java -jar project-sql-mcp.jar --stdio` | stdio MCP (OpenCode gibi istemciler başlatır) |
| `java -jar project-sql-mcp.jar --kontrol postgre` | Bağlanır, sürüm ve yetki uyarılarını yazar, çıkar |
| `--token-olustur` / `--token-yenile` | HTTP token dosyasını oluşturur / yeniler, çıkar |

Spring ayarları da argüman olarak verilebilir: `--server.port=8092`, `--project-sql.hedefler.postgre.sorgu-izni=false` (tek seferlik; kalıcı ayar `config.json`'dadır).

### Sybase jConnect

1. jConnect jar'ını `libs/` klasörüne koyun (örnek: `libs/jconn4.jar`).
2. IntelliJ'de **Reload All Gradle Projects** (veya `./gradlew bootJar`). `build.gradle` değiştirmek gerekmez; `libs/*.jar` otomatik eklenir.

jConnect varsa Sybase için kendiliğinden kullanılır (`surucu: otomatik`). Jar yoksa açık kaynak jTDS sürücüsü denenir. Sunucu parolanın şifreli gönderilmesini istiyorsa jTDS bağlanamaz, jConnect gerekir. Sabitlemek için `config.json` → hedefte `"surucu": "jconnect"` veya `"jtds"`.

## Ayarlar

Uygulama ayarlarının **tamamı** proje klasöründeki `config.json` dosyasındadır (git dışı, parola içerir): bağlanılacak veritabanları, izinli/yasak şema ve tablolar, izinli fonksiyonlar, hassas (maskelenen) kolonlar, sınırlar, denetim günlüğü ve dosya yolları. [src/main/resources/application.yml](src/main/resources/application.yml) içinde yalnız Spring / sunucu ayarları (adres `127.0.0.1`, port, günlük düzeyi) vardır; `project-sql` ayarı yoktur. Ortam değişkeniyle bağlantı bilgisi verilmez.

[config.ornek.json](config.ornek.json) dosyasını `config.json` adıyla kopyalayıp doldurun. Bütün alanlar orada açıklamalıdır. `//` ile yorum yazılabilir; alan adları camelCase (`izinliSemalar`, `sorguIzni`). Yanlış yazılmış bir ayar adı uygulamayı başlatmaz (sessizce yok sayılmaz). `config.json` bulunamazsa uygulama "Baglanilacak veritabani yok" hatasıyla durur. Ayar değişikliği için uygulamayı yeniden başlatın.

- **IntelliJ / terminal:** proje klasöründeki `config.json` kendiliğinden okunur, ek parametre gerekmez.
- **stdio (OpenCode, Claude Code):** Java'yı istemci kendi klasöründe başlatsa da ek parametre gerekmez: jar'ın yanındaki, jar `build/libs` altındaysa proje kökündeki `config.json` okunur. Göreli dosya yolları (`ciktiKlasoru`, `denetim.dosya`, `iliskiDosyasi`, `tokenDosyasi`) `config.json`'un bulunduğu klasöre göre çözülür.
- **Başka bir yol:** `PROJECT_SQL_CONFIG` ortam değişkeni.

| `config.json` alanı | Varsayılan | Açıklama |
| --- | --- | --- |
| `varsayilanHedef` | ilk hedef | Araçlarda `hedef` verilmezse kullanılan veritabanı |
| `hedefler.<ad>.tur` | — (zorunlu) | `postgresql` / `sybase` |
| `url` veya `adres`, `port`, `veritabani` | —, 5432 / 5000, — | `url` verilirse diğerleri kullanılmaz |
| `kullanici`, `parola` | — | Bağlantı kullanıcısı (yalnız SELECT yetkili olması önerilir) |
| `sema`, `izinliSemalar` | `public` / `dbo`, yalnız `sema` | Varsayılan şema (Sybase'de tablo sahibi), okunabilen şemalar |
| `izinliTablolar`, `yasakTablolar` | boş | `tablo`, `sema.tablo`, `*` joker; yasak önceliklidir |
| `izinliFonksiyonlar` | boş | Yalnızca denetlenmiş, salt okunur kullanıcı fonksiyonları için `sema.fonksiyon`. PostgreSQL'de volatile kullanıcı fonksiyonları açılamaz. |
| `sorguIzni` | `false` | `true`: veri okuma (`sql_sorgula`) açık. [Ayrıntı](#sorgu-izni-varsayılan-kapalı) |
| `rol` (PostgreSQL) | `otomatik` | Superuser ile bağlanılırsa sorgular `pg_read_all_data` rolüyle çalışır. Rol adı verilebilir, `yok` kapatır. |
| `disTablolar` (PostgreSQL) | `false` | Foreign table okumaya izin verir |
| `surucu` (Sybase) | `otomatik` | `libs` içinde jConnect varsa o, yoksa jTDS; sabitlemek için `jconnect` / `jtds` |
| `ozellikler` | boş | Ek JDBC özellikleri, örneğin jTDS ve jConnect için karakter kümesi |
| `sinirlar` | 100 / 1000 satır, 30 sn ... | Satır, karakter, süre, plan maliyeti sınırları |
| `hassasKolonlar` | — (zorunlu) | Kolon adında aranan regex listesi; eşleşen kolonlar maskelenir. Maskeleme istenmiyorsa `[]` |
| `hassasOlmayanKolonlar` | boş | Desene uysa da maskelenmeyecek kolon adları |
| `denetim`, `ciktiKlasoru`, `iliskiDosyasi`, `tokenDosyasi` | göreli yollar | Göreli yollar çalışma klasörüne göre çözülür; stdio için tam yol verin |

Port `application.yml` içinde `PROJECT_SQL_PORT` (varsayılan `8091`) veya `--server.port=...` ile değişir.

Bağlantı hatasında adres içeren ayrıntı yalnız sunucu günlüğünde (stderr) görünür, modele gitmez. Dosya okuyabilen bir asistan `config.json` dosyasını da okuyabilir; bu yüzden aşağıdaki SELECT yetkili kullanıcı önerisi önemlidir.

### Birden fazla veritabanı

İstediğiniz kadar PostgreSQL ve Sybase veritabanı tanımlanabilir (5-6 tane de olur). Her biri `hedefler` altında kendi adıyla durur; araçlarda `"hedef": "muhasebe"` gibi seçilir, boş bırakılırsa `varsayilanHedef` kullanılır. Şablondaki `postgre` ve `sybase` yalnız örnektir; hepsi `config.json` → `hedefler` içine yazılır:

```jsonc
{
  "varsayilanHedef": "muhasebe",
  "hedefler": {
    "muhasebe": {
      "tur": "postgresql", "adres": "muhasebe-db", "veritabani": "muhasebe",
      "kullanici": "okur", "parola": "...", "izinliSemalar": ["public", "rapor"]
    },
    "stok": {
      "tur": "postgresql", "adres": "stok-db", "veritabani": "stok",
      "kullanici": "okur", "parola": "..."
    },
    "personel": {
      "tur": "sybase", "adres": "sybase-sunucu", "port": 5000, "veritabani": "personel",
      "kullanici": "okur", "parola": "...",
      "sorguIzni": true   // yalniz bu hedefte veri okunur
    }
  }
}
```

- `tur` zorunludur (`postgresql` / `sybase`). `port`, `sema` verilmezse türün varsayılanı kullanılır (5432/`public`, 5000/`dbo`).
- Her hedefin `sorguIzni`, izinli/yasak tablo listeleri ve sürücüsü ayrıdır. Çalışırken aç/kapat servisi de hedef adıyla çalışır.
- Ad küçük harf, rakam ve alt çizgi olsun (`muhasebe`, `ik_arsiv`).
- Kullanmadığınız hazır `postgre` / `sybase` hedefleri boş kalabilir; `sql_hedefleri` onları `ayarlandi: false` gösterir.

## Sorgu izni (varsayılan kapalı)

Sorgu izni her hedef için ayrı tutulur ve **varsayılan olarak kapalıdır**. Kapalı hedefte yalnız tablo keşfi yapılır, veri okunmaz:

| Her zaman açık | Yalnız sorgu izni açıkken |
|---|---|
| `sql_hedefleri`, `sql_baglanti_kontrol`, `sql_tablolar`, `sql_tablo_yapisi`, `sql_tablo_ddl`, `sql_uret` (SQL taslağı), `sql_kontrol` (çalıştırmadan denetim) | `sql_sorgula`. Kapalıyken bağlantı açılmadan `SORGU_KAPALI` döner. |

Hiçbir hedefte izin yoksa `sql_sorgula` MCP araç listesinde hiç görünmez; model veri okumayı denemez. `sql_hedefleri` yanıtında her hedef için güncel `sorguIzni` değeri yazar.

### Kalıcı olarak açma (her açılışta geçerli)

| Nasıl çalıştırıyorsunuz | Ne yapılır |
|---|---|
| IntelliJ, OpenCode, stdio | `config.json` → ilgili hedefe `"sorguIzni": true` yazın, uygulamayı (OpenCode'u) yeniden açın |
| Terminal, tek seferlik | `java -jar build/libs/project-sql-mcp.jar --project-sql.hedefler.postgre.sorgu-izni=true` |

```jsonc
// config.json
{
  "hedefler": {
    "postgre": { "sorguIzni": true }
  }
}
```

Kapatmak için aynı yerde `false` yazın veya satırı silin.

### Çalışırken açıp kapatma (HTTP modu)

Sunucu HTTP modunda çalışırken yeniden başlatmadan değiştirilebilir. Servis token ister ve yalnız REST'tir; bilerek MCP aracı yapılmadı, böylece model kendi iznini açamaz. Token dosyasının bulunduğu klasörde:

```powershell
$headers = @{ Authorization = "Bearer $(Get-Content -Raw -LiteralPath ./project-sql-token.txt)" }
$uri = 'http://127.0.0.1:8091/api/sql/sorgu-izni'
Invoke-RestMethod -Method Post -Uri $uri -Headers $headers -ContentType 'application/json' -Body '{"hedef":"postgre","acik":true}'
```

| Gövde | Sonuç |
|---|---|
| `{"hedef":"postgre","acik":true}` | Açar |
| `{"hedef":"postgre","acik":false}` | Kapatır |
| `{"acik":true}` | Varsayılan hedefi açar |
| `{}` | Değiştirmez, tüm hedeflerin durumunu gösterir |

Yanıt örneği: `{"hedefler":{"postgre":true,"sybase":false},"kalici":false,...}`.

- Değişiklik **yalnız bellektedir**. Uygulama yeniden başlayınca ayardaki değere (varsayılan `false`) döner.
- Açınca `sql_sorgula` HTTP MCP listesine eklenir, hepsi kapanınca listeden çıkar. Bazı istemciler listeyi yalnız bağlanırken okur; o zaman istemciyi yeniden bağlayın.
- Her değişiklik denetim kaydına (`ACILDI` / `KAPATILDI`) ve sunucu günlüğüne yazılır.
- stdio modunda REST olmadığı için bu servis yoktur; orada kalıcı ayarı kullanın.
- Token dosyasını okuyabilen herkes (kabuk erişimi olan bir asistan dahil) bu servisi de çağırabilir. Token dosyasını paylaşmayın.

## Araçlar

| Araç | Açıklama |
| --- | --- |
| `sql_hedefleri()` | Tanımlı veritabanları, şemalar ve sınırlar. Bağlantı açmaz. |
| `sql_baglanti_kontrol(hedef)` | Bağlanır; sürümü ve yetki uyarılarını döndürür |
| `sql_tablolar(ara, hedef)` | İzinli tablo ve görünümler |
| `sql_tablo_yapisi(tablo, hedef)` | Kolonlar, anahtarlar, indeksler, hassas işaretleri |
| `sql_tablo_ddl(tablo, hedef, bolum, dosya)` | Yapısal DDL, indeksler ve iki yönlü yabancı anahtar ilişkileri. İsteğe bağlı yerel dosya çıktısı. |
| `sql_uret(tablo, hedef, join_tablo, iliski)` | Tablo ve indeks bilgileriyle SELECT ya da iki tabloluk INNER JOIN taslağı üretir. Veriyi sorgulamaz. |
| `sql_kontrol(sql, hedef)` | Sorguyu çalıştırmadan denetler. PostgreSQL'de tahmini planı da verir. |
| `sql_sorgula(sql, hedef, en_fazla_satir)` | Tek bir SELECT çalıştırır |

`hedef` boşsa `varsayilanHedef` kullanılır. `numeric` ve tarih değerleri hassasiyet kaybolmasın diye metin olarak döner.

Örnek projedeki `/query/external` (bağlantı bilgisini istekle alma) bilerek yoktur: parola modelin bağlamına girer ve model istediği sunucuya bağlanabilirdi. Yeni veritabanı `config.json` → `hedefler` altına eklenir.

## SQL üretme ve çalıştırma

| Amaç | Araç | Örnek girdi |
|---|---|---|
| İndekslere göre öneri al | `sql_uret` | `{"hedef":"pg","tablo":"public.siparis"}` |
| İki tabloyu birleştir | `sql_uret` | `{"hedef":"pg","tablo":"public.siparis","join_tablo":"public.musteri"}` |
| Dışarıdan gelen SQL'i denetle | `sql_kontrol` | `{"sql":"SELECT id FROM siparis WHERE id = 42"}` |
| Kontrol edip oku | `sql_sorgula` | `{"sql":"WITH s AS (SELECT id FROM siparis WHERE id = 42) SELECT id FROM s","en_fazla_satir":10}` |

`sql_uret` yalnızca metadata okur. `ornekSelect` her tablonun ilk 10 hassas olmayan kolonunu seçer. Satır sınırı, varsayılan sınır ve 50 arasındaki küçük değerdir. `indeksOnerileri` tablo başına en fazla üç JDBC şablonu içerir. Benzersiz indeksler önce gelir. Eşitlik koşulları indeksin ilk kolonundan başlar, ilk hassas kolonda durur. PostgreSQL'de yalnız geçerli, hazır, koşulsuz, ifadesiz B-tree ve hash indekslerinin anahtarları değerlendirilir. INCLUDE kolonları filtreye eklenmez. Öneri yoksa liste boş döner.

Şablondaki `?` işaretlerini JDBC'de `parametreler` sırasıyla bağla. Doğrudan `sql_sorgula` aracına çalıştırılabilir tam SQL gönder. Bu araç her çağrıda kontrolleri yeniden uygular. PostgreSQL'de gerçek değerleri içeren sorgunun tahmini planını `sql_kontrol` ile inceleyebilirsin. İndeks kullanımı veri dağılımına ve sorgu planlayıcısına bağlıdır.

### İlişki dosyası

[iliskiler.ornek.json](iliskiler.ornek.json) şablonundan `iliskiler.json` oluştur (yol: `project-sql.iliski-dosyasi`, varsayılan çalışma klasöründe `iliskiler.json`). `hedefler` altındaki `pg` anahtarını kendi hedef adınla değiştir. Her hedefe, aşağıdaki `sql_tablo_ddl` çıktısındaki ilişki nesnelerinden bir liste verebilirsin. Dosya JOIN talebinde yeniden okunur.

1. İki tablo için tanımlı ilişki varsa öncelik dosyadadır. Kolonlar veritabanından doğrulanır. SQL ifadeleri verilmez.
2. Dosya boşsa, yoksa veya bu çift için kayıt içermiyorsa veritabanındaki adlandırılmış FK bilgisi kullanılır. Bozuk dosya hata verir.
3. Birleşik anahtarlarda tüm eşleşmeler AND ile birleştirilir. Birden fazla ilişki varsa `"iliski":"siparis_musteri"` ile seçim yap. Eşleşme bulunamazsa sorgu üretilmez. Kullanıcı tanımlı ilişkinin iş açısından doğru olduğunu ayrıca kontrol et.

## Tablo DDL ve ilişkileri

`sql_tablo_ddl` için yalnızca `tablo` zorunludur. `bolum` varsayılan olarak `hepsi` değerini alır. Yalnızca ihtiyacın olan bölümü seçerek yanıtı küçültebilirsin.

| Amaç | Araç girdisi |
|---|---|
| Tüm bilgileri sohbetten oku | `{"tablo":"siparis"}` |
| İndeksleri listele | `{"tablo":"siparis","bolum":"indeksler"}` |
| Gelen ve giden FK bağlantılarını oku | `{"tablo":"siparis","bolum":"iliskiler"}` |
| DDL metnini kaydet | `{"tablo":"siparis","bolum":"ddl","dosya":"siparis.sql"}` |
| Tüm raporu JSON olarak kaydet | `{"tablo":"siparis","dosya":"siparis.json"}` |

Dosya verilmezse rapor doğrudan döner. Belirtilirse sunucu `project-sql.cikti-klasoru` klasörüne UTF-8 yazar ve dosya yoluyla uyarıları döndürür. Mevcut dosyaların üzerine yazılmaz. Dosya adında 1–100 ASCII harf, rakam, tire veya alt çizgi ve ardından `.json` ya da yalnızca DDL için `.sql` kullan. Çıktı şema bilgisi içerir. Erişimi sınırla ve Git'e ekleme.

Her ilişki veritabanında tanımlı bir yabancı anahtarı gösterir. `kaynak` yabancı anahtarı taşıyan tablo, `referans` başvurulan tablodur. Birleşik anahtarlarda kolon çiftleri anahtar sırasını korur. İzin dışındaki tablolar atlanır. Örnek bir `iliskiler` elemanı aşağıdadır.

```json
{
  "ad": "fk_siparis_musteri",
  "kaynak": {"sema": "public", "ad": "siparis"},
  "referans": {"sema": "public", "ad": "musteri"},
  "kolonlar": [{"kolon": "musteri_id", "referansKolon": "id"}]
}
```

PostgreSQL'de indeks tanımları katalogdan gelir. PK ve UNIQUE kısıtlarının oluşturduğu indeksler listelenir ve DDL içinde ikinci kez üretilmez. Sybase tarafında JDBC sürücüsünün sağladığı bilgiler kullanılır. Varsayılanlar, identity ve FK eylemleri eksik olabilir. Her iki sistemde sonuç inceleme amaçlı bir taslaktır. CHECK, tetikleyiciler, bağımsız sequence tanımları, bölümleme, yetkiler ve depolama ayarları tam olarak taşınmaz. Eksik metadata için `uyarilar` alanını kontrol et. MCP ürettiği SQL'i çalıştırmaz.

## Kontroller

Örnekten gelenler: yalnız `SELECT`/`WITH`, tek ifade, yasak komutlar, satır üst sınırı, sorgu zaman aşımı.

Eklenenler:

| Kontrol | PostgreSQL | Sybase |
| --- | --- | --- |
| Salt okunur | Sunucu düzeyinde salt okunur oturum, doğrulanmazsa sorgu çalışmaz | Sunucuda karşılığı yok. Sorgu işlem içinde çalışır ve her zaman geri alınır |
| SQL çözümleme | Sunucunun kendi ayrıştırıcısı (`EXPLAIN`, çalıştırmadan) ve gerçekten kullanılan tablolar | Sözcük ayrıştırıcı ve tablo çıkarıcı; anlaşılmayan yazım reddedilir |
| Tablo izni | Görünümün arkasındaki tablolar dahil | Sorguda yazılan tablolar. Görünümün arkası görülmez |
| Fonksiyonlar | Yan etkili, sunucu bilgisi veren ve kullanıcı tanımlı fonksiyonlar kapalı | Yalnız bilinen yerleşik fonksiyonlar açık |
| Noktalı virgülsüz ikinci komut | Söz dizimi gereği olamaz | `select 1 delete from t` gibi yazımlar reddedilir |
| Sistem tabloları | Varsayılan kapalı. Parola özetleri ve başkalarının sorguları her zaman kapalı | `sys...` tabloları kapalı, başka veritabanı ve uzak sunucu kapalı |
| Kilit | `FOR UPDATE/SHARE` reddedilir, kilit 5 sn beklenir | ASE'de kilit 5 sn beklenir |
| Maliyet sınırı | `enFazlaPlanMaliyeti` (0 = kapalı) | Yok |

Her iki veritabanında:

- **Hassas kolonlar:** `SELECT *` ile gelirse `***` olur. Sorguda adıyla kullanılamaz, çünkü filtre veya ifade üzerinden sızabilir. Satırın tamamını metne çevirme ve kolonu yeniden adlandırma yolları da kapalıdır. PostgreSQL'de JSON alanlarının içindeki hassas anahtarlar da maskelenir.
- **Çıktı sınırı:** Satır sayısının yanında toplam karakter ve hücre boyutu da sınırlıdır. Sonuç kesilirse `kesildi` ve `kesilmeNedeni` döner.
- **Süre:** Sunucu ve sürücü zaman aşımına ek olarak süre dolunca sorgu iptal edilir, yanıt yoksa bağlantı kapatılır.
- **Gizlilik:** Parola, adres ve kullanıcı adı modele dönen sonuç ve bağlantı hatalarında yer almaz.
- **Denetim kaydı:** Her çağrı `project-sql.denetim.dosya` (varsayılan `gunluk/denetim.jsonl`) dosyasına yazılır. SQL'deki sabitler `?` olur, sonuç verisi yazılmaz. Kayıt tutulamazsa sorgu çalışmaz.
- **Ayar güvenliği:** `config.json` içinde yanlış yazılmış bir ayar adı uygulamayı başlatmaz, sessizce yok sayılmaz.
- **HTTP erişimi:** Yalnız `127.0.0.1` dinlenir; her istek Bearer token ister; `Origin` başlıklı (tarayıcı) istekler 403 alır.

Sınırlar:

- Bu kontroller yetki yönetiminin yerine geçmez. **Yalnız SELECT yetkili bir veritabanı kullanıcısı kullan.** Sybase'de asıl güvence budur.
- Maskeleme kolon adına göre çalışır. Serbest metin içindeki hassas veri, adı farklı kolon ve görünümde yeniden adlandırılmış hassas kolon maskelenmez.

## Testler

```powershell
$env:PROJECT_SQL_TEST_PG_BIN = 'D:/postgresql/18/bin'   # isteğe bağlı; yoksa PATH aranır
./gradlew test
```

- **PostgreSQL:** `build/` altında geçici bir sunucu kurulur, rastgele portta yalnız yerelde çalışır ve sonunda silinir. Var olan bir veritabanına bağlanmaz. Araçlar bulunamazsa bu testler atlanır.
- **Sybase** akış testleri H2 kullanır. Gerçek bağlantıyı `--kontrol sybase` ile ayrıca doğrulayın.
- **REST / MCP HTTP:** Gerçek Spring Boot uygulaması rastgele portta başlatılır (token, hata kodları, `sorgu-izni`).
- **Uçtan uca:** Derlenen jar `--stdio` ile ayrı süreç olarak başlatılır ve resmi MCP istemcisiyle çağrılır.
