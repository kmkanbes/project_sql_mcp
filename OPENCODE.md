# Project SQL MCP ile OpenCode 2.4.x

Tek başına OpenCode kullanıyorsan **stdio** seç. Aynı sunucuyu Postman veya başka uygulamalarla paylaşmak istiyorsan **HTTP** seç. Her iki yöntemde aynı on araç sunulur. OpenCode'a yalnızca birini ekle.

## 1. İş bilgisayarında hazırlık

Java 21 veya üzeri ve OpenCode 2.4.x gerekir. Proje kökünde PowerShell aç. JAR hazırsa Gradle çalıştırman gerekmez.

İş bilgisayarında `config.json` henüz yoksa `config.ornek.json` dosyasının bir kopyasını bu adla oluştur ve kurumun verdiği salt okunur veritabanı hesabını tanımla. Mevcut ayar dosyasını koru. Veritabanı parolasını OpenCode yapılandırmasına yazma.

```powershell
java -version
opencode --version
if (-not (Test-Path '.\build\libs\project-sql-mcp.jar')) {
    .\gradlew.bat jar
}
$env:PROJECT_SQL_HOME = (Get-Location).Path.Replace('\', '/')
$jar = (Resolve-Path '.\build\libs\project-sql-mcp.jar').Path
$config = (Resolve-Path '.\config.json').Path
```

OpenCode ile çalışacağın **uygulama projesinin kökünde** `opencode.jsonc` oluştur. Zaten `opencode.json` veya `opencode.jsonc` varsa onu düzenle. Aşağıdaki örneklerden yalnızca birini kullan. Mevcut ayarları korumak için `mcp.servers` altına sadece `project-sql` kaydını ekle.

## 2A. Stdio ile bağlantı

OpenCode Java sürecini başlatır. HTTP portu veya token gerekmez.

```json
{
  "$schema": "https://opencode.ai/config.json",
  "mcp": {
    "servers": {
      "project-sql": {
        "type": "local",
        "command": [
          "java", "-jar",
          "{env:PROJECT_SQL_HOME}/build/libs/project-sql-mcp.jar",
          "--config",
          "{env:PROJECT_SQL_HOME}/config.json"
        ]
      }
    }
  }
}
```

Aynı PowerShell penceresinde 3. adıma geç. Yeni oturum açtığında `PROJECT_SQL_HOME` değerini yeniden tanımla.

## 2B. Streamable HTTP ile bağlantı

İlk adımı uyguladığın PowerShell penceresinde çalıştır. Token yerel HTTP sunucusu için üretilir. Veritabanı kimlik bilgilerinden bağımsızdır.

```powershell
$env:PROJECT_SQL_HTTP_TOKEN = [guid]::NewGuid().ToString('N')
$server = Start-Process -FilePath 'java' -ArgumentList "-jar `"$jar`" --config `"$config`" --http --port 8091" -WindowStyle Hidden -PassThru
```

OpenCode'u aynı PowerShell penceresinden başlat. Sunucu ve OpenCode aynı token değerini devralır. Sunucu yalnızca yerel bilgisayarı dinler. Portu değiştirirsen URL'yi de güncelle.

```json
{
  "$schema": "https://opencode.ai/config.json",
  "mcp": {
    "servers": {
      "project-sql": {
        "type": "remote",
        "url": "http://127.0.0.1:8091/mcp",
        "oauth": false,
        "headers": {
          "Authorization": "Bearer {env:PROJECT_SQL_HTTP_TOKEN}"
        }
      }
    }
  }
}
```

## 3. Bağlantıyı doğrula

Aynı PowerShell penceresinde ayar dosyasını eklediğin uygulama projesinin yolunu gir.

```powershell
Set-Location -LiteralPath (Read-Host 'Uygulama projesinin tam yolu')
opencode mcp list
opencode
```

Listede `project-sql` için `connected` beklenir. OpenCode'a ilk isteği şöyle ver.

> Yalnızca sql_hedefleri aracını çağır. Tanımlı hedefleri göster. Veritabanına bağlanma.

Gerçek bağlantıyı sınamak için yapılandırdığın hedefle `sql_baglanti_kontrol` çağır.

| Belirti | Kontrol |
|---|---|
| Sunucu listede yok | Proje kökünü, `opencode --version` çıktısını ve `mcp.servers.project-sql` konumunu kontrol et. |
| Stdio süreci kapanıyor | `Test-Path "$env:PROJECT_SQL_HOME/build/libs/project-sql-mcp.jar"` ve `java -version` çalıştır. |
| HTTP 401 | OpenCode'u sunucuyla aynı token değerini taşıyan terminalden başlat. |
| HTTP bağlantısı reddedildi | `$server.HasExited` ve `Test-NetConnection 127.0.0.1 -Port 8091` ile kontrol et. |
| HTTP 405 | Sunucu POST kabul eder. Bağlantıyı `opencode mcp list` ile dene. |

HTTP sunucusuyla işin bittiğinde aynı pencerede `Stop-Process -InputObject $server` çalıştır. Stdio sürecini OpenCode yönetir.

## 4. REST ile doğrudan kullanım

HTTP modunda OpenCode `/mcp` adresini kullanır. REST istemcileri aşağıdaki yollara POST ile JSON gönderir. İstek gövdesi en fazla 1 MiB olabilir. Hedef verilmezse varsayılan hedef seçilir.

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

HTTP sunucusunu başlattığın PowerShell penceresinde hedefleri listele. Bu istek veritabanı bağlantısı açmaz.

```powershell
$headers = @{ Authorization = "Bearer $env:PROJECT_SQL_HTTP_TOKEN" }
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8091/api/sql/hedefleri' -Headers $headers -ContentType 'application/json' -Body '{}'
```

`uret` sorgu önerir. `sorgula` sorguyu çalıştırır. `tablo-ddl` isteğine `dosya` alanı eklemek sunucuda çıktı dosyası oluşturur. Ayrıntılar için [README.md](README.md) dosyasına bak.

## Katalog ve detay seçimi

`sql_sema_aktar` ve `sql_tablo_aktar` varsayılan olarak bilgi döndürür. Dosya için `kaydet: true` kullan. Bir tablo kaydetmek için şema yanıtındaki `paket` değerini tablo isteğine ekle. Tüm şemayı yeni pakete kaydetmek için `sql_tablo_aktar` çağrısında `tablo` yerine `full: true` ve `kaydet: true` kullan. Büyük şemalarda `full: true` tek başına tüm ayrıntıları bağlama taşır.

## Kaynaklar ve doğrulama

[OpenCode MCP sunucuları](https://opencode.ai/docs/mcp-servers/) · [Yapılandırma](https://opencode.ai/docs/config/) · [2.4.4 sürümü](https://github.com/anomalyco/opencode/releases/tag/v2.4.4)

Örnekler OpenCode 2.x yapılandırmasını kullanır. Bağlantıyı `opencode mcp list` ile doğrulayın.
