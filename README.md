# Project SQL MCP

PostgreSQL ve Sybase veritabanlarını kodlama asistanına **yalnız okuma** için açan MCP sunucusu. Java 21 ve Gradle kullanır. Varsayılan bağlantı stdio'dur. `--http` ile yerel Streamable HTTP MCP ve REST birlikte açılır. Yalnız `config.json` içindeki veritabanlarına bağlanır.

[stdio ve HTTP ile bağlanma (OpenCode 2.5.1 ile denendi)](BAGLANTI.md) · [OpenCode örnekleri ve REST kullanımı](OPENCODE.md)

## HTTP token yönetimi

Stdio için token gerekmez. HTTP MCP ve REST aynı yerel tokenı kullanır. İlk HTTP açılışında Java, etkin `config.json` dosyasının yanına `project-sql-token.txt` oluşturur. Dosya varsa içeriğini korur. Sunucu her istekte dosyayı yeniden okur. Önceden kullanılan `PROJECT_SQL_HTTP_TOKEN` ortam değişkenine artık bakılmaz.

### İlk kurulum ve Java komutları

Proje dizininde `config.json` hazır olmalıdır. İlk komut isteğe bağlıdır. Mevcut tokenı değiştirmeden dosyanın yolunu gösterir. İkinci komut sunucuyu başlatır.

```powershell
java -jar build/libs/project-sql-mcp.jar --config config.json --token-olustur
java -jar build/libs/project-sql-mcp.jar --config config.json --http --port 8091
```

Tokenı değiştirmek veya bozuk dosyayı yenilemek için ayrı bir terminalde şu komutu çalıştırın.

```powershell
java -jar build/libs/project-sql-mcp.jar --config config.json --token-yenile
```

Java komutları veritabanına bağlanmaz. Token dosyası 64 karakterlik gizli bir değer içerir. Paylaşmayın, günlük veya Git kaydına eklemeyin. Özel bir `--config` dizini kullanıyorsanız o dizinin erişim ve Git ayarlarını da kontrol edin.

### REST üzerinden yenileme

Sunucu çalışırken `POST /api/token/yenile` geçerli Bearer token ve boş JSON nesnesi ister. Aşağıdaki PowerShell örneğini token dosyasının bulunduğu klasörde çalıştırın.

```powershell
$tokenPath = (Resolve-Path './project-sql-token.txt').Path
$headers = @{ Authorization = "Bearer $(Get-Content -Raw -LiteralPath $tokenPath)" }
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8091/api/token/yenile' -Headers $headers -ContentType 'application/json' -Body '{}'
$headers = @{ Authorization = "Bearer $(Get-Content -Raw -LiteralPath $tokenPath)" }
```

Başarı yanıtı `{"yenilendi":true}` olur. Yeni değer yalnızca yerel dosyaya yazılır. Eski token sonraki isteklerde 401 alır. Geçerli token elinizde yoksa Java komutunu kullanın. Dosya bozuksa sunucu erişimi reddeder.

### OpenCode 2.x ayarını elle ekleme

Önce token dosyasını oluşturun. OpenCode projenizdeki `opencode.jsonc` içinde `mcp.servers` altına aşağıdaki `project-sql` kaydını ekleyin. Örnekteki `D:/deneme` yolunu token dosyasının gerçek klasörüyle değiştirin. Mevcut sunucu kayıtlarını koruyun.

```json
{
  "mcp": {
    "servers": {
      "project-sql": {
        "type": "remote",
        "url": "http://127.0.0.1:8091/mcp",
        "oauth": false,
        "headers": {
          "Authorization": "Bearer {file:D:/deneme/project-sql-token.txt}"
        }
      }
    }
  }
}
```

Token yenilendiğinde OpenCode'u yeniden açıp `opencode mcp list` ile bağlantıyı kontrol edin. Java uygulaması OpenCode ayarlarını değiştirmez.

[OpenCode dosya değişkenleri](https://opencode.ai/docs/config/#file-contents)

## Şema kataloğu ve tablo detayları

Her iki servis de varsayılan olarak yalnızca JSON bilgi döndürür. `kaydet: true` verirsen yerel dosya üretir ve özet döner. Erişim denetimi ve mevcut denetim günlüğü her iki modda da çalışır.

| MCP aracı | REST POST yolu | Görev |
|---|---|---|
| `sql_sema_aktar` | `/api/sql/sema-aktar` | Şemanın tablo listesini ve izinli fiziksel bağlantıları alır. Tablo detayı ve klasörü üretmez. |
| `sql_tablo_aktar` | `/api/sql/tablo-aktar` | Tek bir tabloyu veya `full: true` ile tüm kapsamı işler. |

### Yalnızca bilgi al

Şema listesini almak için `sql_sema_aktar` çağır.

```json
{"hedef":"sybase","sema":"insan_kaynaklari"}
```

Tek tablo için paket oluşturmadan `sql_tablo_aktar` çağır.

```json
{"hedef":"sybase","sema":"insan_kaynaklari","tablo":"personel"}
```

### Yalnızca kullanacağın tabloları kaydet

1. `sql_sema_aktar` ile katalog oluştur. Yanıttaki `paket` değerini sakla.

```json
{"hedef":"sybase","sema":"insan_kaynaklari","takma_ad":"sybase_personel","kaydet":true}
```

2. `sql_tablo_aktar` isteğinde örnek paket kimliğini gerçek değerle değiştir. Aynı kimlikle istediğin tabloları tek tek ekle. Diğer tablolar yalnızca katalogda görünür.

```json
{"hedef":"sybase","sema":"insan_kaynaklari","paket":"aktarim-123456","tablo":"personel","kaydet":true}
```

### Tüm detayları al

`sql_tablo_aktar` ile tek çağrıda yeni bir katalog ve tüm tablo dosyalarını oluştur.

```json
{"hedef":"sybase","sema":"insan_kaynaklari","takma_ad":"sybase_personel","full":true,"kaydet":true}
```

Mevcut paketi tamamlamak için aynı isteğe `paket` ekle. Bu durumda ilk kataloğun kapsamı kullanılır. Var olan klasörler korunur. Şemaya sonradan eklenen tablolar için yeni paket aç. `full: true` ile `tablo` birlikte verilmez. `kaydet` yoksa tüm detaylar JSON olarak döner. Büyük şemalarda bu yanıt çok uzun olabilir. Dosya modunda `tabloSayisi` yeni yazılan, `atlanan` zaten mevcut, `hataSayisi` ise başarısız tablo sayısıdır. Hata varsa `hatalar` alanında hata dosyasının yolu döner.

`hedef` bağlantı kaydıdır. `sema` zorunludur ve izinli olmalıdır. `takma_ad` verilmezse ayarlardaki `veritabani`, o da boşsa hedef adı kullanılır. Takma ad ve şema için harf, rakam, tire veya alt çizgi kullan.

### Dosya düzeni

Etkin `config.json` dosyasının yanındaki `ciktilar/aktarim-<benzersiz>/<veritabanı>/<şema>/<tablo>/` yolunda yalnızca detayı kaydedilen tablolar için klasör oluşturulur. Örneğin `sybase_personel/dbo/personel/personel.md` yalnızca personel tablosunu anlatır. Dosya sistemine uygun olmayan veya aynı dizinde çakışan adlar için gerçek tablo adı ile klasör adı eşlemesi aktarım raporunda bulunur.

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

Aktarım raporu paket kökünde, `ciktilar/aktarim-<benzersiz>/aktarim-raporu.json` yolundadır. Şema kayıt yanıtındaki `rapor` alanı bu dosyayı, `dizin` alanı şemayı gösterir. Tablo adı `kolonlar` veya `indeksler` ise çakışmayı önlemek için tablo dosyalarına `.tablo` eki gelir. Örneğin `kolonlar/kolonlar.tablo.parquet` tablo özetidir ve `kolonlar/kolonlar.parquet` kolon tanımlarıdır.

Aktarım izinli normal ve bölümlü ana tabloları kapsar. Görünümler, ayrı PostgreSQL alt bölümleri ve dış tablolar kapsam dışıdır. 300 kayıtlık listeleme sınırı uygulanmaz. Satır verisi dışa aktarılmaz. Şema açıklamaları ve DDL hassas bilgi içerebilir. Paketi paylaşmadan önce incele.

Raporu olmayan paketler tamamlanmamıştır. Bilgi tabanına aktarım ayrı bir işlemdir. Java, `KNOWLEDGE_ROOT` kullanmaz ve elle yazılan notları değiştirmez.

Parquet yazıcısı JAR içindedir. Python veya DuckDB gerektirmez. Gradle, `libs/parquet-format-structures-1.15.2.jar` mevcutsa onu kullanır, aksi halde Maven bağımlılığını çözer.

## Kurulum

```cmd
gradlew jar
```

Sonuç tek dosyadır: `build/libs/project-sql-mcp.jar`. Çalıştırmak için yalnız Java 21 gerekir. Kurulu bir Gradle varsa `gradle jar` de olur. İş yerinde iç depo (Nexus/Artifactory) kullanılıyorsa `build.gradle` içindeki `repositories` bölümüne eklenir.

### Sybase jConnect

1. jConnect jar'ını `libs/` klasörüne koy (örnek: `libs/jconn4.jar`).
2. `build.gradle` içinde şu satırın yorumunu kaldır. Dosya adı farklıysa düzelt:
   ```groovy
   // implementation files('libs/jconn4.jar')
   ```
3. `gradlew jar` çalıştır.

jConnect jar'a girince Sybase için kendiliğinden kullanılır. Jar yoksa açık kaynak jTDS sürücüsü denenir. Sunucu parolanın şifreli gönderilmesini istiyorsa jTDS bağlanamaz, jConnect gerekir.

## Ayarlar: `config.json`

Bağlantı bilgilerini buraya yaz. Dosya her çağrıda yeniden okunur, değişiklikten sonra yeniden başlatmak gerekmez.

| Alan | Açıklama |
| --- | --- |
| `tur` | `postgresql` veya `sybase` |
| `adres`, `port`, `veritabani`, `kullanici`, `parola` | Bağlantı bilgileri. Parolada `\` varsa `\\` yazılır. |
| `sema` | Varsayılan şema. Sybase'de tablo sahibidir (genelde `dbo`). |

Birden fazla veritabanı için `hedefler` altına yeni bir ad ekle. Doldurduktan sonra bağlantıyı dene:

```cmd
java -jar build\libs\project-sql-mcp.jar --kontrol postgre
java -jar build\libs\project-sql-mcp.jar --kontrol sybase
```

Bağlantı hatasında adres içeren ayrıntı yalnız bu pencerede (stderr) görünür, modele gitmez.

`config.json` düz metin parola içerir ve `.gitignore` içindedir. Şablonu `config.ornek.json` dosyasıdır. Parolayı dosyaya yazmak istemezsen `"parolaOrtam": "DEGISKEN_ADI"` ile ortam değişkeninden okutabilirsin. Dosya okuyabilen bir asistan `config.json` dosyasını da okuyabilir, bu yüzden aşağıdaki SELECT yetkili kullanıcı önerisi önemlidir.

İsteğe bağlı hedef ayarları:

| Alan | Varsayılan | Açıklama |
| --- | --- | --- |
| `izinliSemalar` | yalnız `sema` | Okunabilen şemalar |
| `izinliTablolar` | hepsi | Doluysa yalnız bu tablolar okunur. `tablo`, `sema.tablo`, `*` joker |
| `yasakTablolar` | boş | Her durumda engellenen tablolar |
| `izinliFonksiyonlar` | boş | Yalnızca denetlenmiş, salt okunur kullanıcı fonksiyonları için `sema.fonksiyon`. PostgreSQL'de volatile kullanıcı fonksiyonları açılamaz. |
| `rol` (PostgreSQL) | `otomatik` | Superuser ile bağlanılırsa sorgular `pg_read_all_data` rolüyle çalışır. Rol adı verilebilir, `yok` kapatır. |
| `disTablolar` (PostgreSQL) | `false` | Foreign table okumaya izin verir |
| `surucu` (Sybase) | `otomatik` | `jconnect` veya `jtds` ile sabitlenir |
| `url` | boş | Hazır JDBC adresi. Verilirse `adres` ve `port` kullanılmaz. |
| `ozellikler` | boş | Ek JDBC özellikleri, örneğin jTDS ve jConnect için karakter kümesi |

Genel ayarlar: `sinirlar` (satır, karakter, süre, plan maliyeti), `hassasKolonlar` (kolon adında aranan regex listesi), `hassasOlmayanKolonlar` (istisnalar), `denetim`.

## Araçlar

| Araç | Açıklama |
| --- | --- |
| `sql_sema_aktar(hedef, sema, takma_ad, kaydet)` | Tablo listesi ve ilişkiler |
| `sql_tablo_aktar(hedef, sema, tablo, paket, kaydet, full, takma_ad)` | Seçilen tablo veya tüm tablo detayları |
| `sql_hedefleri()` | Tanımlı veritabanları, şemalar ve sınırlar. Bağlantı açmaz. |
| `sql_baglanti_kontrol(hedef)` | Bağlanır; sürümü ve yetki uyarılarını döndürür |
| `sql_tablolar(ara, hedef)` | İzinli tablo ve görünümler |
| `sql_tablo_yapisi(tablo, hedef)` | Kolonlar, anahtarlar, indeksler, hassas işaretleri |
| `sql_tablo_ddl(tablo, hedef, bolum, dosya)` | Yapısal DDL, indeksler ve iki yönlü yabancı anahtar ilişkileri. İsteğe bağlı yerel dosya çıktısı. |
| `sql_uret(tablo, hedef, join_tablo, iliski)` | Tablo ve indeks bilgileriyle SELECT ya da iki tabloluk INNER JOIN taslağı üretir. Veriyi sorgulamaz. |
| `sql_kontrol(sql, hedef)` | Sorguyu çalıştırmadan denetler. PostgreSQL'de tahmini planı da verir. |
| `sql_sorgula(sql, hedef, en_fazla_satir)` | Tek bir SELECT çalıştırır |

`hedef` boşsa `varsayilanHedef` kullanılır. `numeric` ve tarih değerleri hassasiyet kaybolmasın diye metin olarak döner.

Örnekteki `/query/external` (bağlantı bilgisini istekle alma) bilerek yoktur: parola modelin bağlamına girer ve model istediği sunucuya bağlanabilirdi. Yeni veritabanı `config.json` içine eklenir.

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

Etkin `config.json` ile aynı dizinde [iliskiler.ornek.json](iliskiler.ornek.json) şablonundan `iliskiler.json` oluştur. `hedefler` altındaki `pg` anahtarını kendi hedef adınla değiştir. Her hedefe, aşağıdaki `sql_tablo_ddl` çıktısındaki ilişki nesnelerinden bir liste verebilirsin. Dosya JOIN talebinde yeniden okunur.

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

Dosya verilmezse rapor doğrudan döner. Belirtilirse sunucu, etkin config dosyasının yanındaki `ciktilar/` klasörüne UTF-8 yazar ve dosya yoluyla uyarıları döndürür. Mevcut dosyaların üzerine yazılmaz. Dosya adında 1–100 ASCII harf, rakam, tire veya alt çizgi ve ardından `.json` ya da yalnızca DDL için `.sql` kullan. Çıktı şema bilgisi içerir. Erişimi sınırla ve Git'e ekleme.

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
- **Denetim kaydı:** Her çağrı `gunluk/denetim.jsonl` dosyasına yazılır. SQL'deki sabitler `?` olur, sonuç verisi yazılmaz. Kayıt tutulamazsa sorgu çalışmaz.
- **Ayar güvenliği:** `config.json` içinde yanlış yazılmış bir ayar adı hata verir, sessizce yok sayılmaz.

Sınırlar:

- Bu kontroller yetki yönetiminin yerine geçmez. **Yalnız SELECT yetkili bir veritabanı kullanıcısı kullan.** Sybase'de asıl güvence budur.
- Maskeleme kolon adına göre çalışır. Serbest metin içindeki hassas veri, adı farklı kolon ve görünümde yeniden adlandırılmış hassas kolon maskelenmez.

## İstemci yapılandırması

LM Studio `mcp.json` ve benzeri istemcilerde `D:/deneme` yerine proje kökünün tam yolunu yazın.

```json
{
  "mcpServers": {
    "project-sql": {
      "command": "java",
      "args": ["-jar", "D:/deneme/build/libs/project-sql-mcp.jar"]
    }
  }
}
```

`java` komutu Java 21 değilse `command` alanına `java.exe` dosyasının tam yolu yazılır. `config.json` jar'ın yanında veya iki üst klasöründe aranır. Başka bir yerdeyse `args` sonuna `"--config", "yol"` eklenir.

## Testler

```cmd
gradlew test
```

- **PostgreSQL:** `build/` altında geçici bir sunucu kurulur, rastgele portta yalnız yerelde çalışır ve sonunda silinir. Var olan bir veritabanına bağlanmaz. PostgreSQL araçları önce `PROJECT_SQL_TEST_PG_BIN` ile belirtilen dizinde, ardından `PATH` içinde aranır. Bulunamazsa bu testler atlanır.
- **Sybase** akış testleri H2 kullanır. Gerçek bağlantıyı `--kontrol sybase` ile ayrıca doğrulayın.
- **Uçtan uca:** Derlenen jar ayrı süreç olarak başlatılır ve resmi MCP istemcisiyle stdio üzerinden çağrılır.
