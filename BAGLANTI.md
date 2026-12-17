# Project SQL MCP'ye bağlanma: stdio ve HTTP

Sunucu iki şekilde çalışır. Her iki yolda da aynı araçlar sunulur. Bir istemciye yalnız birini ekleyin.

| | **stdio** (varsayılan) | **HTTP** (`--http`) |
|---|---|---|
| Kim başlatır | İstemci (OpenCode vb.) Java sürecini kendisi açar ve kapatır | Siz elle başlatırsınız, istemci adrese bağlanır |
| Adres | Yok | `http://127.0.0.1:8091/mcp` (yalnız bu bilgisayar) |
| Token | Gerekmez | `PROJECT_SQL_HTTP_TOKEN` zorunlu |
| Ne zaman | Tek istemci, en kolay kurulum | Aynı sunucuyu birden çok istemci, Postman veya REST ile paylaşmak |
| Ek olarak | — | Aynı portta REST: `POST /api/sql/...` |

> **Denendi (17.12.2026):** OpenCode **2.5.1** (`npm install -g @opencode/cli`) ile stdio ve HTTP ikisi de `connected` oldu. Eski 1.14.44 sürümüyle de iki mod bağlandı; o sürümde yanlış token `401` ile reddedildi. Yerel PostgreSQL 18.1'e karşı şema, tablo ve sorgu araçları çalıştı.
>
> Sürümünüzü `opencode --version` ile görün. `2.` ile başlıyorsa aşağıdaki 2.x örneklerini, `1.` ile başlıyorsa en alttaki 1.x notunu kullanın.

## 0. Hazırlık

- **Java 21 veya üzeri** gerekir. JAR'ı çalıştırmak Java 25'te de olur. **Derlemek** (`gradlew jar`) için ise Gradle 8.14.3 Java 25'i desteklemediğinden Java 21 seçilmelidir:

  ```powershell
  $env:JAVA_HOME = Read-Host 'JDK 21 kurulum dizini'
  .\gradlew.bat jar
  ```

- Sonuç tek dosyadır: `build\libs\project-sql-mcp.jar`.
- Bağlantı bilgileri `config.json` içindedir (şablon: `config.ornek.json`). Parolayı istemci yapılandırmasına **yazmayın**, yalnız `config.json` içinde kalsın.
- Bağlantıyı istemciden önce tek başına deneyin:

  ```powershell
  java -jar build\libs\project-sql-mcp.jar --config config.json --kontrol postgre
  ```

PowerShell komutlarını proje kökünde çalıştırın. Aşağıdaki değişkenler JAR ve yapılandırma dosyasının tam yolunu bulur.

```powershell
$jar = (Resolve-Path './build/libs/project-sql-mcp.jar').Path
$config = (Resolve-Path './config.json').Path
```

JSON örneklerinde `D:/deneme` yerine proje kökünün tam yolunu yazın. Windows yollarında `/` kullanabilirsiniz.

## 1. stdio ile bağlanma

İstemci her oturumda `java -jar ... --config ...` komutunu kendisi çalıştırır. Port, token, arka plan süreci gerekmez.

### OpenCode 2.x (2.5.1 ile denendi)

**En kolayı: tek komutla genel ayara ekleyin.** Böylece her klasörde görünür (2.5.1 ile denendi):

```powershell
opencode mcp add --global project-sql -- java -jar "$jar" --config "$config"
```

Komut kaydı `%USERPROFILE%\.config\opencode\opencode.jsonc` dosyasına yazar. `--global` olmadan çalıştırırsanız, bulunduğunuz projenin ayarına yazar.

**Elle eklemek isterseniz:** çalışacağınız **uygulama projesinin kökünde** `opencode.json` (veya `opencode.jsonc`) dosyasına ekleyin. Tüm projelerde kullanmak için `%USERPROFILE%\.config\opencode\opencode.json` dosyasına da konabilir. Dosya zaten varsa yalnız `mcp.servers` altına `project-sql` kaydını ekleyin, diğer ayarları silmeyin.

```json
{
  "$schema": "https://opencode.ai/config.json",
  "mcp": {
    "servers": {
      "project-sql": {
        "type": "local",
        "command": [
          "java", "-jar",
          "D:/deneme/build/libs/project-sql-mcp.jar",
          "--config",
          "D:/deneme/config.json"
        ]
      }
    }
  }
}
```

- 2.x'te sunucu adı `mcp` altına **doğrudan değil**, `mcp.servers` altına girer.
- 2.x'te `enabled` alanı yoktur. Kaydı silmeden kapatmak için `"disabled": true` yazın.
- `java` PATH'te değilse ya da eski bir sürümse, ilk eleman olarak tam yolu verin. Örnek: `"D:/deneme/jdk-21/bin/java.exe"`.
- OpenCode'u yeni kurduysanız ya da güncellediyseniz, ayarı görmesi için terminali kapatıp yeniden açın.

Doğrulama (aynı proje klasöründe):

```powershell
opencode mcp list
```

Beklenen çıktı: `✓ project-sql connected`.

### Diğer stdio istemcileri (denenmedi)

Mantık aynıdır: **komut** `java`, **argümanlar** `-jar <jar yolu> --config <config yolu>`.

Claude Code:

```powershell
claude mcp add project-sql -- java -jar "$jar" --config "$config"
```

`mcpServers` biçimini kullanan istemciler (Claude Desktop, Cursor, VS Code eklentileri vb.):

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

## 2. HTTP ile bağlanma

Sunucuyu siz başlatırsınız. Sunucu yalnız `127.0.0.1` adresini dinler. Her istekte `Authorization: Bearer <token>` başlığı ister. Token yerel sunucunun kendi anahtarıdır, veritabanı parolasıyla ilgisi yoktur.

### 2.1 Sunucuyu başlatma

Proje klasöründe bir PowerShell penceresi açın:

```powershell
$env:PROJECT_SQL_HTTP_TOKEN = [guid]::NewGuid().ToString('N')
$server = Start-Process -FilePath 'java' -ArgumentList '-jar build\libs\project-sql-mcp.jar --config config.json --http --port 8091' -WindowStyle Hidden -PassThru
```

- Token tanımlı değilse sunucu açılmaz ve `PROJECT_SQL_HTTP_TOKEN ayarlanmali.` der.
- `--port` verilmezse 8091 kullanılır.
- İşiniz bitince aynı pencerede sunucuyu kapatın:

  ```powershell
  Stop-Process -InputObject $server
  ```

İstemci, sunucuyla **aynı token değerini** bilmelidir. En kolayı istemciyi aynı PowerShell penceresinden başlatmaktır; böylece ortam değişkenini devralır. Her seferinde uğraşmak istemezseniz token'ı kullanıcı ortam değişkeni olarak kalıcı kaydedin (yeni açılan pencerelerde geçerli olur):

```powershell
[Environment]::SetEnvironmentVariable('PROJECT_SQL_HTTP_TOKEN', [guid]::NewGuid().ToString('N'), 'User')
```

### 2.2 OpenCode 2.x (2.5.1 ile denendi)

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

- `{env:...}` ile token dosyaya yazılmaz, ortam değişkeninden okunur. Değişken tanımlı değilse boş metin olur ve bağlantı `401` alır.
- `oauth: false` şarttır. Yazılmazsa 2.x uzak sunucularda OAuth açık sayar.

**Masaüstü uygulaması veya ortam değişkeni taşımayan başlatma için:** OpenCode başlat menüsünden açılınca terminaldeki `$env:` değerini görmez. Bu durumda token'ı bir dosyadan okutun. Örnekteki sunucu kaydında `headers` alanını aşağıdaki gibi düzenleyin.

```json
{
  "headers": {
    "Authorization": "Bearer {file:./token.txt}"
  }
}
```

`token.txt` ayar dosyasının yanında durur ve yalnız token'ı içerir, sonunda satır sonu olmamalıdır. Sunucuyu aynı token ile başlatın:

```powershell
$tok = [guid]::NewGuid().ToString('N')
[IO.File]::WriteAllText("$PWD\token.txt", $tok)   # uygulama projesinin kökünde
$env:PROJECT_SQL_HTTP_TOKEN = $tok
# ardından 2.1'deki Start-Process komutu
```

`token.txt` dosyasını `.gitignore` listesine ekleyin.

> **Dikkat (2.5.1'de görüldü):** `{file:...}` ile gösterilen dosya yoksa OpenCode hata vermez; **bütün ayar dosyasını** yok sayar ve `No MCP servers configured` der. Bu durumda yalnız project-sql değil, aynı dosyadaki ve genel ayardaki diğer sunucular da kaybolur. Bu mesajı görürseniz önce `token.txt` dosyasının yerinde olup olmadığına bakın.

Sunucu çalışırken, uygulama projesinin kökünde:

```powershell
opencode mcp list
```

Beklenen çıktı: `✓ project-sql connected`. Token farklıysa `401` hatası görürsünüz.

### 2.3 Diğer HTTP istemcileri (denenmedi)

Claude Code:

```powershell
claude mcp add --transport http project-sql http://127.0.0.1:8091/mcp --header "Authorization: Bearer $env:PROJECT_SQL_HTTP_TOKEN"
```

Bu komut token'ın o anki değerini Claude Code ayarına yazar. Token değişirse kaydı yeniden ekleyin.

Streamable HTTP destekleyen başka bir istemci için gereken bilgiler: adres `http://127.0.0.1:8091/mcp`, yöntem POST, başlık `Authorization: Bearer <token>`.

### 2.4 REST ile doğrudan kullanım

HTTP modunda aynı portta REST yolları da açıktır. Tüm yollar `POST` ve JSON gövde alır:

```powershell
$h = @{ Authorization = "Bearer $env:PROJECT_SQL_HTTP_TOKEN" }
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8091/api/sql/baglanti-kontrol' -Headers $h -ContentType 'application/json' -Body '{"hedef":"postgre"}'
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8091/api/sql/sema-aktar' -Headers $h -ContentType 'application/json' -Body '{"hedef":"postgre","sema":"public"}'
Invoke-RestMethod -Method Post -Uri 'http://127.0.0.1:8091/api/sql/tablo-aktar' -Headers $h -ContentType 'application/json' -Body '{"hedef":"postgre","sema":"public","tablo":"urun"}'
```

Tüm yolların listesi [OPENCODE.md](OPENCODE.md#4-rest-ile-doğrudan-kullanım) içindedir.

## 3. Bağlandıktan sonra ilk deneme

Asistana şunu yazın:

> Yalnız sql_hedefleri aracını çağır, tanımlı hedefleri göster.

Sonra sırayla:

1. `sql_baglanti_kontrol` → gerçek bağlantı ve sürüm
2. `sql_sema_aktar` → şemadaki tablolar ve ilişkiler
3. `sql_tablo_aktar` → bir tablonun kolonları, indeksleri ve DDL taslağı

`sql_sorgula` yalnız `SELECT` / `WITH ... SELECT` kabul eder. Sınır verilmezse en fazla **100 satır** döner, hata vermez; yanıtta `kesildi: true` yazar. `en_fazla_satir` en fazla 1000'e kadar artırılabilir. Satırlar uzunsa 40.000 karakterlik çıktı sınırı daha önce devreye girebilir. Hepsi `config.json` → `sinirlar` altından ayarlanır.

## 4. Sorun giderme

| Belirti | Neden / çözüm |
|---|---|
| `project-sql failed`, `Connection closed` (stdio) | JAR veya config yolu yanlış, ya da `java` 21'den eski. Komutu elle çalıştırın: `java -jar <jar> --config <config> --kontrol` |
| `Unsupported class file major version 69` (derlerken) | Gradle Java 25 ile çalışıyor. `JAVA_HOME` değerini Java 21 yapın. |
| `401` (HTTP) | İstemcinin gördüğü token ile sunucununki farklı. İstemciyi sunucuyu başlattığınız pencereden açın. |
| `Connection refused` (HTTP) | Sunucu çalışmıyor: `$server.HasExited`, `Test-NetConnection 127.0.0.1 -Port 8091` |
| `SQLState 28P01` | Veritabanı parolası yanlış (`config.json` → `parola`). |
| `TABLO_YASAK` / şema izinli değil | Şemayı `config.json` → `izinliSemalar` listesine ekleyin. |
| `project-sql` listede hiç yok / `No MCP servers configured` | Ayar dosyası OpenCode'u çalıştırdığınız klasörde değil; 2.x'te kayıt `mcp.servers` yerine doğrudan `mcp` altına yazılmış; ya da OpenCode yeni kurulduysa terminal kapatılıp açılmamış. Ayarda `{file:...}` varsa gösterdiği dosya eksik olabilir; o zaman bütün ayar yok sayılır. |

## 5. Güvenlik notları

- `config.json` düz metin parola içerir ve `.gitignore` içindedir. Yine de GitHub'a göndermeden önce kontrol edin. Parolayı dosyada tutmak istemezseniz `"parolaOrtam": "DEGISKEN_ADI"` ile ortam değişkeninden okutabilirsiniz.
- `postgres` gibi süper kullanıcıyla bağlanınca araç uyarı verir. Oturum salt okunur açılır ve yalnız SELECT çalışır, ama iş yerinde yalnız SELECT yetkili ayrı bir kullanıcı kullanın.
- HTTP sunucusu yalnız bu bilgisayardan erişilebilir. Token'ı paylaşmayın.

## OpenCode sürümleri ve 1.x notu

OpenCode npm'de iki farklı paket adıyla yayınlanıyor:

| Paket | Sürüm | Ayar biçimi |
|---|---|---|
| `@opencode/cli` (sitedeki kurulum komutu) | 2.x | `mcp.servers.<ad>`, kapatmak için `disabled` |
| `opencode-ai` (eski paket) | 1.x | `mcp.<ad>`, kapatmak için `"enabled": false` |

**1.x kullanıyorsanız** (1.14.44 ile denendi): `servers` katmanını kaldırın, kaydı doğrudan `mcp` altına koyun, isterseniz `"enabled": true` ekleyin:

```json
{
  "mcp": {
    "project-sql": {
      "type": "local",
      "command": ["java", "-jar", ".../project-sql-mcp.jar", "--config", ".../config.json"],
      "enabled": true
    }
  }
}
```

1.x'ten 2.x'e geçince eski biçimdeki MCP kayıtlarını `mcp.servers` altına taşıyın. Eski paketi kaldırıp yenisini kurmak için:

```powershell
npm uninstall -g opencode-ai
npm install -g @opencode/cli
```

[OPENCODE.md](OPENCODE.md) dosyası da 2.x biçimini (`mcp.servers`) kullanır.
