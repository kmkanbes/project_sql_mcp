# Project SQL MCP ile OpenCode

Önce [JAR ve veritabanı ayarlarını hazırlayın](README.md#kurulum). `opencode --version` ile sürümünüzü kontrol edin. Aşağıdaki örnekler OpenCode 2.x içindir. [1.x kullanıyorsanız sürüm notuna bakın](#sürüm-notu).

**Tek bir bağlantı seçin.** [Stdio](#stdio-ile-bağlantı) ile Java sürecini OpenCode yönetir. [HTTP](#streamable-http-ile-bağlantı) ile aynı sunucuyu REST istemcileriyle paylaşabilirsiniz.

Örneklerde `D:/deneme` yerine SQL MCP klasörünüzün tam yolunu yazın. OpenCode ile çalışacağınız uygulamanın kökündeki `opencode.jsonc` veya `opencode.json` dosyasını düzenleyin. Mevcut bir yapılandırmada yalnızca `mcp.servers` altına `project-sql` kaydını ekleyin. Kaydı geçici olarak kapatmak için `"disabled": true` kullanın.

## Stdio ile bağlantı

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

Java PATH üzerinde yoksa `command` dizisinin ilk elemanına Java çalıştırıcısının tam yolunu yazın. `D:/deneme` yerine ortam değişkeni kullanmak için SQL MCP kökünde PowerShell'den aşağıdaki komutu çalıştırın ve JSON yollarında `{env:PROJECT_SQL_HOME}` kullanın. Bu durumda OpenCode'u aynı terminalde açın.

```powershell
$env:PROJECT_SQL_HOME = (Get-Location).Path.Replace('\', '/')
```

**Tüm projelere komutla ekleme** seçeneğini tercih ederseniz elle JSON düzenlemeniz gerekmez. SQL MCP kökünde çalıştırın.

```powershell
$jar = (Resolve-Path './build/libs/project-sql-mcp.jar').Path
$config = (Resolve-Path './config.json').Path
opencode mcp add --global project-sql -- java -jar "$jar" --config "$config"
```

Genel kayıt `%USERPROFILE%\.config\opencode\opencode.jsonc` içindedir. Proje bazında kayıt için `--global` seçeneğini kaldırıp komutu hedef proje dizininde çalıştırın.

## Streamable HTTP ile bağlantı

Önce [HTTP sunucusunu başlatın](BAGLANTI.md#http-sunucusu). Aşağıdaki dosya yolu etkin `config.json` yanındaki token dosyasını göstermelidir. [Token yenilendiğinde](BAGLANTI.md#http-token-yönetimi) OpenCode'u yeniden açın.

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
          "Authorization": "Bearer {file:D:/deneme/project-sql-token.txt}"
        }
      }
    }
  }
}
```

## Bağlantıyı doğrula

Uygulama projesinin kökünde çalıştırın.

```powershell
opencode mcp list
opencode
```

Listede `project-sql` için `connected` beklenir. Ardından [ilk araç çağrısını deneyin](BAGLANTI.md#ilk-deneme). Bağlanamazsanız [sorun giderme tablosuna](BAGLANTI.md#sorun-giderme) bakın.

## Sürüm notu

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

1.x üzerinden 2.x sürümüne geçerken kayıtları yukarıdaki yapıya taşıyın. Paket değişimi için şu komutları kullanabilirsiniz.

```powershell
npm uninstall -g opencode-ai
npm install -g @opencode/cli
```

> **Denendi (17.12.2026):** OpenCode **2.5.1** (`npm install -g @opencode/cli`) ile stdio ve HTTP ikisi de `connected` oldu. Eski 1.14.44 sürümüyle de iki mod bağlandı; o sürümde yanlış token `401` ile reddedildi. Yerel PostgreSQL 18.1'e karşı şema, tablo ve sorgu araçları çalıştı.

[OpenCode MCP sunucuları](https://opencode.ai/docs/mcp-servers/) · [Dosya değişkenleri](https://opencode.ai/docs/config/#file-contents) · [2.4.4 sürümü](https://github.com/anomalyco/opencode/releases/tag/v2.4.4)
