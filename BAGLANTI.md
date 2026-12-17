# Bağlantı ve REST rehberi

[Kurulum](README.md#kurulum) · [OpenCode ayarları](OPENCODE.md) · [HTTP sunucusu](#http-sunucusu) · [Token](#http-token-yönetimi) · [REST istekleri](#rest-istekleri) · [Sorun giderme](#sorun-giderme)

| | **stdio** (varsayılan) | **HTTP** (`--http`) |
|---|---|---|
| Kim başlatır | İstemci (OpenCode vb.) Java sürecini kendisi açar ve kapatır | Siz elle başlatırsınız, istemci adrese bağlanır |
| Adres | Yok | `http://127.0.0.1:8091/mcp` (yalnız bu bilgisayar) |
| Token | Gerekmez | `project-sql-token.txt` otomatik oluşturulur |
| Ne zaman | Tek istemci, en kolay kurulum | Aynı sunucuyu birden çok istemci, Postman veya REST ile paylaşmak |
| Ek olarak | — | Aynı portta REST: `POST /api/sql/...` |

## stdio ile bağlanma

OpenCode için [stdio ayarına](OPENCODE.md#stdio-ile-bağlantı) geçin. Aşağıdaki diğer istemci örnekleri ayrıca test edilmedi.

Claude Code için SQL MCP kökünde PowerShell'den çalıştırın.

```powershell
claude mcp add project-sql -- java -jar (Resolve-Path './build/libs/project-sql-mcp.jar').Path --config (Resolve-Path './config.json').Path
```

LM Studio ve `mcpServers` biçimini kullanan diğer istemcilerde `D:/deneme` yerine proje kökünün tam yolunu yazın.

```json
{
  "mcpServers": {
    "project-sql": {
      "command": "java",
      "args": [
        "-jar", "D:/deneme/build/libs/project-sql-mcp.jar",
        "--config", "D:/deneme/config.json"
      ]
    }
  }
}
```

## HTTP sunucusu

SQL MCP proje dizininde çalıştırın. Durdurmak için Ctrl+C kullanın.

```powershell
java -jar build/libs/project-sql-mcp.jar --config config.json --http --port 8091
```

Arka planda başlatmak isterseniz aynı dizinde bunun yerine aşağıdaki PowerShell komutunu kullanın. Süreci aynı pencerede `Stop-Process -InputObject $server` ile durdurabilirsiniz.

```powershell
$server = Start-Process -FilePath 'java' -ArgumentList '-jar build/libs/project-sql-mcp.jar --config config.json --http --port 8091' -WindowStyle Hidden -PassThru
```

[OpenCode HTTP ayarını](OPENCODE.md#streamable-http-ile-bağlantı) elle ekleyin. Diğer Streamable HTTP istemcilerinde yukarıdaki MCP adresini ve `Authorization: Bearer <token>` başlığını kullanın.

## HTTP token yönetimi

Stdio için token gerekmez. HTTP MCP ve REST aynı yerel tokenı kullanır. İlk HTTP açılışında Java, etkin `config.json` dosyasının yanına `project-sql-token.txt` oluşturur. Dosya varsa içeriğini korur. Sunucu her istekte dosyayı yeniden okur. Önceden kullanılan `PROJECT_SQL_HTTP_TOKEN` ortam değişkenine artık bakılmaz.

### İlk kurulum ve Java komutları

Proje dizininde `config.json` hazır olmalıdır. Aşağıdaki isteğe bağlı komut sunucuyu açmadan token oluşturur. Mevcut tokenı korur ve dosya yolunu gösterir.

```powershell
java -jar build/libs/project-sql-mcp.jar --config config.json --token-olustur
```

Tokenı değiştirmek veya bozuk dosyayı yenilemek için ayrı bir terminalde şu komutu çalıştırın.

```powershell
java -jar build/libs/project-sql-mcp.jar --config config.json --token-yenile
```

Token komutları veritabanına bağlanmaz. Token dosyası 64 karakterlik gizli bir değer içerir. Paylaşmayın, günlük veya Git kaydına eklemeyin. Özel bir `--config` dizini kullanıyorsanız o dizinin erişim ve Git ayarlarını da kontrol edin.

### REST üzerinden yenileme

Sunucu çalışırken `POST /api/token/yenile` geçerli Bearer token ve boş JSON nesnesi ister. Aşağıdaki PowerShell örneğini token dosyasının bulunduğu klasörde çalıştırın.

```powershell
$tokenPath = (Resolve-Path './project-sql-token.txt').Path
$headers = @{ Authorization = "Bearer $(Get-Content -Raw -LiteralPath $tokenPath)" }
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8091/api/token/yenile' -Headers $headers -ContentType 'application/json' -Body '{}'
$headers = @{ Authorization = "Bearer $(Get-Content -Raw -LiteralPath $tokenPath)" }
```

Başarı yanıtı `{"yenilendi":true}` olur. Yeni değer yalnızca yerel dosyaya yazılır. Eski token sonraki isteklerde 401 alır. Geçerli token elinizde yoksa Java komutunu kullanın. Dosya bozuksa sunucu erişimi reddeder.

## REST istekleri

[Sunucuyu başlattıktan](#http-sunucusu) sonra token dosyasının bulunduğu dizinde ikinci bir PowerShell penceresi açın. Bu örnek veritabanı bağlantısı açmadan hedefleri listeler.

```powershell
$headers = @{ Authorization = "Bearer $(Get-Content -Raw -LiteralPath ./project-sql-token.txt)" }
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8091/api/sql/hedefleri' -Headers $headers -ContentType 'application/json' -Body '{}'
```

Diğer istekler için URL yolunu ve JSON gövdesini tablodan seçin. Tüm uçlar POST kullanır. Gövde sınırı 1 MiB'dir.

| Yol | Örnek JSON gövdesi |
|---|---|
| `/api/sql/sema-aktar` | `{"hedef":"sybase","sema":"insan_kaynaklari","kaydet":true,"takma_ad":"sybase_personel"}` |
| `/api/sql/tablo-aktar` | `{"hedef":"sybase","sema":"insan_kaynaklari","tablo":"personel"}` |
| `/api/sql/hedefleri` | `{}` |
| `/api/sql/baglanti-kontrol` | `{"hedef":"postgre"}` |
| `/api/sql/tablolar` | `{"ara":"urun"}` |
| `/api/sql/tablo-yapisi` | `{"tablo":"urun"}` |
| `/api/sql/tablo-ddl` | `{"tablo":"urun","bolum":"indeksler"}` |
| `/api/sql/uret` | `{"tablo":"siparis","join_tablo":"urun"}` |
| `/api/sql/kontrol` | `{"sql":"SELECT 1"}` |
| `/api/sql/sorgula` | `{"sql":"SELECT 1","en_fazla_satir":1}` |

[Şema ve tablo kaydetme seçenekleri](README.md#şema-kataloğu-ve-tablo-detayları) · [SQL üretme ve çalıştırma](README.md#sql-üretme-ve-çalıştırma) · [DDL dosyası oluşturma](README.md#tablo-ddl-ve-ilişkileri)

## İlk deneme

Asistana şunu yazın:

> Yalnız sql_hedefleri aracını çağır, tanımlı hedefleri göster.

Sonra sırayla:

1. `sql_baglanti_kontrol` → gerçek bağlantı ve sürüm
2. `sql_sema_aktar` → şemadaki tablolar ve ilişkiler
3. `sql_tablo_aktar` → bir tablonun kolonları, indeksleri ve DDL taslağı

`sql_sorgula` yalnız `SELECT` / `WITH ... SELECT` kabul eder. Sınır verilmezse en fazla **100 satır** döner, hata vermez; yanıtta `kesildi: true` yazar. `en_fazla_satir` en fazla 1000'e kadar artırılabilir. Satırlar uzunsa 40.000 karakterlik çıktı sınırı daha önce devreye girebilir. Hepsi `config.json` → `sinirlar` altından ayarlanır.

## Sorun giderme

| Belirti | Neden / çözüm |
|---|---|
| `project-sql failed`, `Connection closed` (stdio) | JAR veya config yolu yanlış, ya da `java` 21'den eski. Komutu elle çalıştırın: `java -jar <jar> --config <config> --kontrol` |
| `Unsupported class file major version 69` (derlerken) | Gradle Java 25 ile çalışıyor. `JAVA_HOME` değerini Java 21 yapın. |
| `401` (HTTP) | İstemcinin doğru `project-sql-token.txt` dosyasını okuduğunu doğrulayıp istemciyi yeniden başlatın. |
| `Connection refused` (HTTP) | Sunucu çalışmıyor: `Test-NetConnection 127.0.0.1 -Port 8091` |
| HTTP 405 | Tarayıcı yerine POST isteği veya MCP istemcisi kullanın. |
| `SQLState 28P01` | Veritabanı parolası yanlış (`config.json` → `parola`). |
| `TABLO_YASAK` / şema izinli değil | Şemayı `config.json` → `izinliSemalar` listesine ekleyin. |
| `project-sql` listede hiç yok / `No MCP servers configured` | Ayar dosyası OpenCode'u çalıştırdığınız klasörde değil; 2.x'te kayıt `mcp.servers` yerine doğrudan `mcp` altına yazılmış; ya da OpenCode yeni kurulduysa terminal kapatılıp açılmamış. Ayarda `{file:...}` varsa gösterdiği dosya eksik olabilir; o zaman bütün ayar yok sayılır. |

[Veritabanı yetkileri ve güvenlik kontrolleri](README.md#kontroller)
