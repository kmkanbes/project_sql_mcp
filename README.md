# Project SQL MCP

Project SQL MCP, PostgreSQL ve Sybase için salt okunur sorgu ve şema keşfi sunar. Spring Boot 4.2.0, Java 21 ve Gradle kullanır.

**Bağlantıları [yönetim panelinden](http://127.0.0.1:8091/) ekleyin ve düzenleyin.** Uygulama boş listeyle açılabilir. Bağlantı dosyası hazırlamanız veya SQLite kurmanız gerekmez. Eski JSON bağlantıları otomatik içe aktarılmaz.

## Windows’ta hızlı başlangıç

1. Kaynak koddan çalışıyorsanız proje klasöründe Java 21 ile `gradlew.bat bootJar` çalıştırın. Hazır JAR kullanıyorsanız bu adımı atlayın.
2. [baslat.cmd](baslat.cmd) dosyasını açın. JAR, `build/libs` altında veya CMD dosyasının yanında olmalıdır. IntelliJ’de [Project SQL MCP (HTTP)](.run/Project-SQL-MCP-HTTP.run.xml) seçeneğini de kullanabilirsiniz.
3. [Paneli açın](http://127.0.0.1:8091/). İlk çalıştırmada oluşturulan `project-sql-token.txt` içindeki anahtarla giriş yapın. Sunucu dosya yolunu başlangıçta günlüğe yazar.
4. **Yeni bağlantı** ile ilk hedefi ekleyin. **Kaydet** ve ardından **Sına** düğmesine basın.

Sunucuyu durdurmak için CMD penceresinde Ctrl+C kullanın. **Çıkış yap** yalnızca panel oturumunu kapatır.

## Yönetim paneli

- **Yeni bağlantı** ile her veritabanına benzersiz bir ad verin. Sunucu, port, veritabanı, şema ve kullanıcı bilgilerini girin. Yeni kayıtta yalnız seçilen şema için keşif açıktır.
- **Düzenle** ile bağlantı bilgilerini güncelleyin. Bağlantı adı sabittir. Yıldızlar kayıtlı parolayı gösterir. Alanı boş bırakırsanız parola korunur. Sunucu, port, tür, sürücü veya kullanıcı değişirse parolayı yeniden girin.
- **Veri sorgulama** her bağlantı için ayrı açılır. Güncelleme ve yeniden başlatma sonrasında kapanır.
- **MCP araçları** ile hangi araçların istemcilere sunulacağını seçin. Bu seçimler kalıcıdır. Kapalı araç MCP listesinden çıkar ve çağrılamaz. REST uçları çalışmaya devam eder. Veri okumak için hem `sql_sorgula` hem de ilgili bağlantının sorgu izni açık olmalıdır.

OpenCode'un Java süreci açmaması için [HTTP yapılandırmasını](OPENCODE.md#streamable-http-ile-bağlantı) kullanın. Aynı sunucuya ait eski yerel stdio kaydını kaldırın. Stdio ayrı çalışır ve kalıcı değişiklikleri başlangıçta okur.

### Yerel kayıtlar

SQLite sürücüsü JAR içindedir. İlk kayıtta token klasörünün altında `.project-sql/baglantilar.sqlite` oluşur. Ayrı bir dizin için `PROJECT_SQL_DATA` tanımlayın. Bağlantı adı ve araç tercihleri açık, bağlantı ayrıntıları AES-GCM ile şifrelidir. `baglantilar.key` HTTP token'ından bağımsızdır. Anahtarı kaybetmeyin. İki dosyaya birlikte erişen kişi kayıtları çözebilir. Bu klasörü Git'e eklemeyin.

Yedek alırken uygulamayı durdurun. SQLite dosyasıyla birlikte `baglantilar.key` dosyasını da koruyun. HTTP token’ını yenilemek kayıtlı parolaları etkilemez.

## Hızlı erişim

- **Başlangıç** — [Proje yapısı](#proje-yapısı) · [Kurulum](#kurulum) · [Ayarlar](#ayarlar) · [Sorgu izni](#sorgu-izni-varsayılan-kapalı) · [Araçlar](#araçlar)
- **OpenCode kurulumu** — [Stdio ile otomatik başlatma](OPENCODE.md#stdio-ile-bağlantı) · [HTTP ile bağlantı](OPENCODE.md#streamable-http-ile-bağlantı) · [Bağlantı testi](OPENCODE.md#bağlantıyı-doğrula)
- **HTTP ve REST** — [Sunucuyu başlatma](BAGLANTI.md#http-sunucusu) · [Token oluşturma ve yenileme](BAGLANTI.md#http-token-yönetimi) · [REST uçları ve örnek istekler](BAGLANTI.md#rest-istekleri)
- **Veritabanı** — [Şema kataloğu ve tablo detayları](#şema-kataloğu-ve-tablo-detayları) · [SQL denetleme ve çalıştırma](#sql-denetleme-ve-çalıştırma)
- **Bağlantı rehberi** — [Diğer istemciler](BAGLANTI.md#stdio-ile-bağlanma) · [Sorun giderme](BAGLANTI.md#sorun-giderme)

## Şema kataloğu ve tablo detayları

Bu iki iş **yalnız REST'tedir** (`/api/sql/sema-aktar`, `/api/sql/tablo-aktar`); model bağlamı doldurmasın diye MCP araç listesinde yoklar. Her iki servis de varsayılan olarak yalnızca JSON bilgi döndürür. `kaydet: true` verirsen yerel dosya üretir ve özet döner. Erişim denetimi ve mevcut denetim günlüğü her iki modda da çalışır.

[REST uçları ve JSON gövdeleri](BAGLANTI.md#rest-istekleri)

### Panelden: İncele ve aktar

[Yönetim panelindeki](http://127.0.0.1:8091/) **İncele ve aktar** sekmesinde bağlantı ve şema seçip tabloları listele. Tablo adına tıklayınca kolonlar, tipler, NULL durumu, varsayılan değerler, anahtarlar ve indeksler görünür. Kaydetmek istediğin tabloları işaretle, kaydedilecek klasörü tam yol olarak yaz (örnek `D:\aktarim`) ve **Seçilenleri kaydet** ya da **Tüm şemayı kaydet** düğmesine bas. Klasör yoksa oluşturulur; her kayıt içinde yeni bir `aktarim-…` paketi açılır, eski paketler silinmez.

**Veritabanı ilişkileri** alanına Markdown olarak elle ilişki yazarsan (veritabanında FK olmayan uygulama kuralları gibi), `iliskiler.md` dosyasına "Elle girilen ilişkiler" bölümü olarak eklenir. Yazdıkların tarayıcıda bağlantı ve şemaya göre saklanır. Bu sekme veri okumaz; veri sorgulama izni kapalıyken de çalışır.

REST'te aynı işi `klasor` (tam yol) ve `iliski_notu` alanları yapar. `klasor` verilmezse ayarlardaki çıktı klasörü kullanılır. Paketle devam eden `tablo-aktar` isteklerinde aynı `klasor` verilmelidir.

```json
{"hedef":"sybase","sema":"insan_kaynaklari","kaydet":true,"klasor":"D:\\aktarim","iliski_notu":"- personel.birim_no → birim.no"}
```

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

Parquet yazıcısı JAR içindedir. Python veya DuckDB gerektirmez. Gradle onu normal Maven bağımlılığı olarak (iş yerinde Nexus'tan) indirir; `libs` klasörü yalnız Sybase jConnect jar'ı içindir.

## Proje yapısı

Katmanlar yukarıdan aşağıya çağrılır; alt katman üsttekini bilmez.

| Paket | Görev |
|---|---|
| `controller` | Yönetim paneli, bağlantılar, MCP araç seçimi, sorgu izni, token ve SQL uçları |
| `mcp` | MCP araç tanımları (`McpAraclari`: araç adı → servis metodu), Spring AI'ye verilen araç listeleri ve ayarlar (`McpSunucuYapilandirmasi`), stdio taşıyıcısı (`StdioMcpSunucusu`). MCP sunucusunu ve `/mcp` ucunu **Spring AI** (`spring-ai-starter-mcp-server-webmvc`) kurar; projede MCP controller'ı yoktur. Araçlar yalnız business servislerini çağırır |
| `business` | İş kuralları: `SqlSorguServisi`, `SemaAktarimServisi`, ortak akış `IslemYurutucu` (denetim kaydı, eş zamanlılık, hata çevirisi), `SorguIzniServisi`, `TokenServisi` |
| `dao` | PostgreSQL ve Sybase sorguları, yerel SQLite kayıtları (`BaglantiDeposu`) |
| `jdbc` | Düz JDBC: sürücü seçimi ve bağlantı (`PostgresBaglantiAcici`, `SybaseBaglantiAcici`), bağlantı zaman aşımı, sorgu bekçisi |
| `kural` | SQL ayrıştırma ve güvenlik kuralları (`SqlMetni`, `SqlKurallari`) |
| `config` | Spring ayarları, doğrulama ve API token filtresi |
| `model`, `hata` | Ayar modeli, tablo tanımı ve hata sınıfları |

JPA/Hibernate yoktur; veri erişimi düz JDBC'dir ve her çağrı kendi bağlantısını açıp kapatır (havuz yok).

## Kurulum

### IntelliJ IDEA

1. Klasörü **Open** ile açın; Gradle projesi olarak içe aktarılır. Settings → Build Tools → Gradle → **Gradle JVM: 21**.
2. [Hazır çalıştırma ayarını](.run/Project-SQL-MCP-HTTP.run.xml) seçin.
   - **Project SQL MCP (HTTP)**: sunucuyu 8091 portunda açar.
3. [Yönetim panelinden](#yönetim-paneli) bağlantı ekleyin.

### Terminal (Gradle)

```powershell
./gradlew bootJar
```

Sonuç tek dosyadır: `build/libs/project-sql-mcp.jar`. Çalıştırmak için Java 21 veya üzeri gerekir; Gradle'ı çalıştıran JDK 21 olmalıdır (Java 25 ile Gradle 8.14 açılmaz). İş yerinde iç depo (Nexus/Artifactory) kullanılıyorsa `build.gradle` içindeki `repositories` bölümüne eklenir.

### Çalışma modları

| Komut | Ne yapar |
|---|---|
| `baslat.cmd` | HTTP yönetim paneli, REST ve MCP sunucusu |
| `java -jar build/libs/project-sql-mcp.jar --stdio` | İsteğe bağlı stdio MCP |


### Sybase jConnect

1. jConnect jar'ını `libs/` klasörüne koyun (örnek: `libs/jconn4.jar`).
2. IntelliJ'de **Reload All Gradle Projects** (veya `./gradlew bootJar`). `build.gradle` değiştirmek gerekmez; `libs/*.jar` otomatik eklenir.

Sybase için otomatik seçim önce jConnect, ardından jTDS sürücüsünü dener. Belirli bir sürücüyü kullanmak için panelde **Düzenle → Sürücü** alanından seçin.

## Ayarlar

Bağlantılar ve MCP araçları [yönetim panelinden](#yönetim-paneli) yönetilir. Sorgular varsayılan olarak 100, en fazla 1000 satır döndürür. Varsayılan sorgu süresi 30 saniyedir. Hassas kolonlar otomatik maskelenir.

Port `application.yml` içinde `PROJECT_SQL_PORT` (varsayılan `8091`) veya `--server.port=...` ile değişir.

## Sorgu izni (varsayılan kapalı)

Sorgu izni her hedef için ayrı tutulur ve **varsayılan olarak kapalıdır**. Kapalı hedefte yalnız tablo keşfi yapılır, veri okunmaz:

| MCP yayını açıkken | Ayrıca sorgu izni gerekir |
|---|---|
| `sql_hedefleri`, `sql_baglanti_kontrol`, `sql_tablolar`, `sql_tablo_yapisi`, `sql_tablo_ddl`, `sql_kontrol` (çalıştırmadan denetim) | `sql_sorgula`. Kapalıyken bağlantı açılmadan `SORGU_KAPALI` döner. |

Hiçbir hedefte izin yoksa `sql_sorgula` MCP araç listesinde hiç görünmez; model veri okumayı denemez. `sql_hedefleri` yanıtında her hedef için güncel `sorguIzni` değeri yazar.

### Çalışırken açıp kapatma (HTTP modu)

Panelde bağlantının yanındaki **Veri sorgulama** anahtarını kullanın. REST üzerinden de aynı işlem yapılabilir. Aşağıdaki örnek için token dosyasının bulunduğu klasörde çalışın.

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

- Yeniden başlatıldığında veri sorgulama izni kapanır.
- `sql_sorgula` panelde etkinse ve en az bir hedefe izin verilmişse HTTP MCP listesine girer. İstemci eski listeyi gösteriyorsa yeniden bağlanın.
- Her değişiklik denetim kaydına (`ACILDI` / `KAPATILDI`) ve sunucu günlüğüne yazılır.
- Stdio ayrı süreçtir. Panelden izin yönetimi için HTTP bağlantısını kullanın.
- Token dosyasını okuyabilen herkes (kabuk erişimi olan bir asistan dahil) bu servisi de çağırabilir. Token dosyasını paylaşmayın.

## Araçlar

| Araç | Açıklama |
| --- | --- |
| `sql_hedefleri()` | Tanımlı veritabanları, şemalar ve sınırlar. Bağlantı açmaz. |
| `sql_baglanti_kontrol(hedef)` | Bağlanır; sürümü ve yetki uyarılarını döndürür |
| `sql_tablolar(ara, hedef)` | İzinli tablo ve görünümler |
| `sql_tablo_yapisi(tablo, hedef)` | Kolonlar, anahtarlar, indeksler, hassas işaretleri |
| `sql_tablo_ddl(tablo, hedef, bolum, dosya)` | Yapısal DDL, indeksler ve iki yönlü yabancı anahtar ilişkileri. İsteğe bağlı yerel dosya çıktısı. |
| `sql_kontrol(sql, hedef)` | Sorguyu çalıştırmadan denetler. PostgreSQL'de tahmini planı da verir. |
| `sql_sorgula(sql, hedef, en_fazla_satir)` | Tek bir SELECT çalıştırır |

`hedef` boşsa `varsayilanHedef` kullanılır. `numeric` ve tarih değerleri hassasiyet kaybolmasın diye metin olarak döner.

Yeni bağlantılar yalnızca yetkili kullanıcı tarafından panelden eklenir. Bağlantı yönetimi bir MCP aracı değildir.

## SQL denetleme ve çalıştırma

SQL'i model, `sql_tablolar` ve `sql_tablo_yapisi` ile öğrendiği gerçek tablo ve kolon adlarıyla kendisi yazar. Ayrı bir SQL üretme aracı yoktur; karmaşık sorgular için IDE'nin sorgu oluşturucusunu kullan.

| Amaç | Araç | Örnek girdi |
|---|---|---|
| Dışarıdan gelen SQL'i denetle | `sql_kontrol` | `{"sql":"SELECT id FROM siparis WHERE id = 42"}` |
| Kontrol edip oku | `sql_sorgula` | `{"sql":"WITH s AS (SELECT id FROM siparis WHERE id = 42) SELECT id FROM s","en_fazla_satir":10}` |

`sql_sorgula` her çağrıda kontrolleri yeniden uygular. PostgreSQL'de gerçek değerleri içeren sorgunun tahmini planını `sql_kontrol` ile inceleyebilirsin. JOIN için gereken yabancı anahtarları `sql_tablo_ddl` (`bolum: iliskiler`) verir.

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
- **Ayar güvenliği** için SQLite dosyasını, şifreleme anahtarını ve HTTP token dosyasını paylaşmayın.
- **HTTP erişimi** yalnızca yerel bilgisayara açıktır. Giriş sayfası ve arayüz dosyaları herkese açıktır. API ve MCP istekleri Bearer token gerektirir.

Sınırlar:

- Bu kontroller yetki yönetiminin yerine geçmez. **Yalnız SELECT yetkili bir veritabanı kullanıcısı kullan.** Sybase'de asıl güvence budur.
- Maskeleme kolon adına göre çalışır. Serbest metin içindeki hassas veri, adı farklı kolon ve görünümde yeniden adlandırılmış hassas kolon maskelenmez.

## Testler

```powershell
$env:PROJECT_SQL_TEST_PG_BIN = 'C:/Program Files/PostgreSQL/18/bin'   # isteğe bağlı; yoksa PATH aranır
./gradlew test
```

- **PostgreSQL:** `build/` altında geçici bir sunucu kurulur, rastgele portta yalnız yerelde çalışır ve sonunda silinir. Var olan bir veritabanına bağlanmaz. Araçlar bulunamazsa bu testler atlanır.
- Sybase akış testleri H2 kullanır. Gerçek bağlantıyı panelde **Sına** ile doğrulayın.
- **REST / MCP HTTP:** Gerçek Spring Boot uygulaması rastgele portta başlatılır (token, hata kodları, `sorgu-izni`).
- **Uçtan uca:** Derlenen jar `--stdio` ile ayrı süreç olarak başlatılır ve resmi MCP istemcisiyle çağrılır.
