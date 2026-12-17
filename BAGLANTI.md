# Bağlantı ve REST rehberi

[Kurulum](README.md#kurulum) · [OpenCode ayarları](OPENCODE.md) · [HTTP sunucusu](#http-sunucusu) · [Token](#http-token-yönetimi) · [REST istekleri](#rest-istekleri) · [Sorun giderme](#sorun-giderme)

| | **HTTP** (varsayılan, IntelliJ) | **stdio** (`--stdio`) |
|---|---|---|
| Kim başlatır | Siz (IntelliJ Run veya `java -jar`), istemci adrese bağlanır | İstemci (OpenCode vb.) Java sürecini kendisi açar ve kapatır |
| Adres | `http://127.0.0.1:8091/mcp` (yalnız bu bilgisayar) | Yok |
| Bağlantı bilgisi | Yerel SQLite | Başlangıçta aynı depodan okunur |
| Token | `project-sql-token.txt` otomatik oluşturulur | Gerekmez |
| Yönetim | [Panel](http://127.0.0.1:8091/), REST ve MCP | Yalnız MCP |

## stdio ile bağlanma

[Stdio ayarları](OPENCODE.md#stdio-ile-bağlantı) yalnız istemcinin Java sürecini yönetmesini istiyorsanız gereklidir.

Claude Code için SQL MCP kökünde PowerShell'den çalıştırın.

```powershell
claude mcp add project-sql -- java -jar (Resolve-Path './build/libs/project-sql-mcp.jar').Path --stdio
```

LM Studio ve `mcpServers` biçimini kullanan diğer istemcilerde `ProjectPath` yerine proje kökünün tam yolunu yazın.

```json
{
  "mcpServers": {
    "project-sql": {
      "command": "java",
      "args": [
        "-jar", "ProjectPath/build/libs/project-sql-mcp.jar", "--stdio"
      ]
    }
  }
}
```

## HTTP sunucusu

**IntelliJ IDEA** içinde Gradle JVM 21 ve **Project SQL MCP (HTTP)** seçin. Windows için [baslat.cmd](baslat.cmd) kullanabilirsiniz. [Yönetim paneli](README.md#yönetim-paneli) bağlantıları ve MCP araçlarını yönetir.

Terminalden çalıştırırsanız Ctrl+C ile durdurun.

```powershell
java -jar build/libs/project-sql-mcp.jar
```

Farklı port için `--server.port=8092` ekleyin. Panel ve MCP adresindeki portu da değiştirin.

[OpenCode HTTP ayarını](OPENCODE.md#streamable-http-ile-bağlantı) elle ekleyin. Diğer Streamable HTTP istemcilerinde yukarıdaki MCP adresini ve `Authorization: Bearer <token>` başlığını kullanın.

## HTTP token yönetimi

Stdio için token gerekmez. HTTP MCP ve REST aynı yerel tokenı kullanır. İlk HTTP açılışında Java, `project-sql.token-dosyasi` yoluna (varsayılan çalışma klasöründe `project-sql-token.txt`) token oluşturur ve yolu günlüğe yazar. Dosya varsa içeriğini korur. Sunucu her istekte dosyayı yeniden okur.

### REST üzerinden yenileme

Sunucu çalışırken `POST /api/token/yenile` geçerli Bearer token ve boş JSON nesnesi ister. Token dosyasının bulunduğu klasörde çalıştırın.

```powershell
$tokenPath = (Resolve-Path './project-sql-token.txt').Path
$headers = @{ Authorization = "Bearer $(Get-Content -Raw -LiteralPath $tokenPath)" }
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8091/api/token/yenile' -Headers $headers -ContentType 'application/json' -Body '{}'
$headers = @{ Authorization = "Bearer $(Get-Content -Raw -LiteralPath $tokenPath)" }
```

Başarı yanıtı `{"yenilendi":true}` olur. Eski token sonraki isteklerde 401 alır.

## REST istekleri

[Sunucuyu başlattıktan](#http-sunucusu) sonra token dosyasının bulunduğu dizinde ikinci bir PowerShell penceresi açın. Bu örnek veritabanı bağlantısı açmadan hedefleri listeler.

```powershell
$headers = @{ Authorization = "Bearer $(Get-Content -Raw -LiteralPath ./project-sql-token.txt)" }
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8091/api/sql/hedefleri' -Headers $headers -ContentType 'application/json' -Body '{}'
```

Bağlantı ve izin işlemleri için [yönetim panelini](README.md#yönetim-paneli) kullanabilirsiniz. Panelin kullandığı API uçları Bearer token gerektirir.

| Yöntem | Yol | İşlev |
|---|---|---|
| GET | `/api/baglantilar` | Parolaları döndürmeden bağlantıları listeler |
| POST | `/api/baglantilar` | Bağlantı ekler |
| PUT | `/api/baglantilar` | Aynı adla bağlantı bilgilerini günceller |
| GET | `/api/mcp-araclari` | Kayıtlı tercih ve etkinlik durumunu gösterir |
| POST | `/api/mcp-araclari` | Araç tercihini kaydeder. Örnek gövde `{"ad":"sql_kontrol","acik":true}` |

Aşağıdaki SQL uçları POST ve `Content-Type: application/json` kullanır. Gövde sınırı 1 MiB’dir. Örneklerdeki `postgre` adını panelde kaydettiğiniz bağlantı adıyla değiştirin.

| Yol | Örnek JSON gövdesi |
|---|---|
| `/api/sql/hedefleri` | `{}` |
| `/api/sql/baglanti-kontrol` | `{"hedef":"postgre"}` |
| `/api/sql/tablolar` | `{"ara":"urun"}` |
| `/api/sql/tablo-yapisi` | `{"tablo":"urun"}` |
| `/api/sql/tablo-ddl` | `{"tablo":"urun","bolum":"indeksler"}` |
| `/api/sql/sema-aktar` | `{"hedef":"sybase","sema":"insan_kaynaklari","kaydet":true,"takma_ad":"sybase_personel"}` |
| `/api/sql/tablo-aktar` | `{"hedef":"sybase","sema":"insan_kaynaklari","tablo":"personel"}` |
| `/api/sql/kontrol` | `{"sql":"SELECT 1"}` |
| `/api/sql/sorgula` | `{"sql":"SELECT 1","en_fazla_satir":1}` |
| `/api/sql/sorgu-izni` | `{"hedef":"postgre","acik":true}` (çalışırken açar/kapatır; `{}` durumu gösterir) |

İki aktarım ucu isteğe bağlı `klasor` (paketin yazılacağı tam yol) alır. `sema-aktar` ayrıca `iliski_notu` (elle yazılan Markdown ilişkiler, `iliskiler.md`'ye eklenir) alır. Panelde bu işler **İncele ve aktar** sekmesindedir.

Hata yanıtı `{"kod":"...","mesaj":"..."}` biçimindedir (`SqlHatasi` → 400).

[Şema ve tablo kaydetme seçenekleri](README.md#şema-kataloğu-ve-tablo-detayları) · [SQL denetleme ve çalıştırma](README.md#sql-denetleme-ve-çalıştırma) · [DDL dosyası oluşturma](README.md#tablo-ddl-ve-ilişkileri)

## MCP'yi HTTP'den elle deneme (Postman)

MCP ucu tektir: `POST http://127.0.0.1:8091/mcp`. Hangi işin yapılacağını gövdedeki JSON-RPC `method` (ve `tools/call` için `params.name`) belirler; yönlendirmeyi MCP SDK yapar, araç adı → servis eşlemesi `McpAraclari`'dadır. Sunucuyu Spring AI kurar ve durumsuz (oturumsuz) çalışır: `initialize` gerekmez.

| Başlık | Değer |
|---|---|
| `Authorization` | `Bearer <project-sql-token.txt içeriği>` (Postman: Authorization → Bearer Token; Headers'a elle yazılırsa başına `Bearer ` eklenmeli) |
| `Content-Type` | `application/json` |
| `Accept` | `application/json, text/event-stream` (**zorunlu**; yoksa `400`) |

Yönetim sayfası aynı kaynaktan bağlantı, izin, test ve araç yönetimine erişebilir. Diğer Origin istekleri reddedilir. API erişimi Bearer token gerektirir.

| Gövde | Sonuç |
|---|---|
| `{"jsonrpc":"2.0","id":1,"method":"tools/list"}` | Araç listesi |
| `{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"sql_tablolar","arguments":{"ara":"urun"}}}` | Araç çağrısı; sonuç `result.content[0].text`, hata ise `result.isError: true` |
| `{"jsonrpc":"2.0","method":"notifications/initialized"}` | Bildirim (`id` yok) → `202`, gövdesiz |

## İlk deneme

[Panelde](http://127.0.0.1:8091/) bir bağlantı kaydedip **Sına** ile doğrulayın. **MCP araçları** sekmesinde `sql_hedefleri` açıkken asistana şu isteği gönderin.

> Yalnız sql_hedefleri aracını çağır, tanımlı hedefleri göster.

Sonra sırayla:

1. `sql_baglanti_kontrol` → gerçek bağlantı ve sürüm
2. `sql_tablolar` → izinli tablolar
3. `sql_tablo_yapisi` → bir tablonun kolonları, anahtarları ve indeksleri

Şema/tablo aktarımı (dosya paketi) MCP'de yoktur; [REST'ten](#rest-istekleri) `/api/sql/sema-aktar` ve `/api/sql/tablo-aktar` ile çalıştırılır.

`sql_sorgula` yalnız `SELECT` / `WITH ... SELECT` kabul eder. Sınır verilmezse en fazla **100 satır** döner, hata vermez; yanıtta `kesildi: true` yazar. `en_fazla_satir` en fazla 1000'e kadar artırılabilir. Satırlar uzunsa 40.000 karakterlik çıktı sınırı daha önce devreye girebilir. Hepsi `application.yml` → `project-sql.sinirlar` altından ayarlanır. Sorgu izni varsayılan kapalıdır; kapalı hedefte `sql_sorgula` `SORGU_KAPALI` döner. [Nasıl açılır](README.md#sorgu-izni-varsayılan-kapalı)

## Sorun giderme

| Belirti | Neden / çözüm |
|---|---|
| Stdio bağlantısı kapandı | JAR yolunu, Java 21 ve `--stdio` ayarını doğrulayın. |
| `UnsupportedClassVersionError` ... `class file version 65.0` (çalıştırırken) | Jar'ı çalıştıran Java 21'den eski. İstemci ayarında `java` yerine Java 21'in tam yolunu yazın, örnek `C:/Java/jdk-21/bin/java.exe` ([OPENCODE.md](OPENCODE.md#java-yolu-iş-yerinde-farklıysa)). |
| `Unsupported class file major version 69` (derlerken) | Gradle Java 25 ile çalışıyor. `JAVA_HOME` (IntelliJ: Gradle JVM) Java 21 olmalı. |
| Uygulama açılmıyor | Portu, dosya izinlerini ve SQLite anahtarını kontrol edin. |
| Eksik bağlantı | Panelde **Düzenle** ile bilgileri tamamlayın. |
| `401` (HTTP) | İstemcinin doğru `project-sql-token.txt` dosyasını okuduğunu doğrulayıp istemciyi yeniden başlatın. |
| `403 ORIGIN_RED` | Tarayıcıdan gelen istekler kapalıdır; Postman/PowerShell veya MCP istemcisi kullanın. |
| `Connection refused` (HTTP) | Sunucu çalışmıyor: `Test-NetConnection 127.0.0.1 -Port 8091` |
| HTTP 405 | Tarayıcı yerine POST isteği veya MCP istemcisi kullanın. |
| `SQLState 28P01` | Panelde kullanıcı ve parolayı doğrulayın. |
| `TABLO_YASAK` | Şemayı ve tablo erişim izinlerini kontrol edin. |
| `SORGU_KAPALI` veya eksik araç | Panelde bağlantı iznini ve MCP araç seçimini kontrol edin. |
| `SURUCU_YOK` (Sybase) | `surucu: jconnect` seçili ama jar yok: jConnect jar'ını `libs/` içine koyup Gradle'ı yenileyin. |
| `project-sql` listede hiç yok / `No MCP servers configured` | Ayar dosyası OpenCode'u çalıştırdığınız klasörde değil; 2.x'te kayıt `mcp.servers` yerine doğrudan `mcp` altına yazılmış; ya da OpenCode yeni kurulduysa terminal kapatılıp açılmamış. Ayarda `{file:...}` varsa gösterdiği dosya eksik olabilir; o zaman bütün ayar yok sayılır. |

[Veritabanı yetkileri ve güvenlik kontrolleri](README.md#kontroller)
