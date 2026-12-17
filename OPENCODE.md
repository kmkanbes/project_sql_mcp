# Project SQL MCP ile OpenCode

[Kurulum](README.md#kurulum) sonrasında [HTTP bağlantısını](#streamable-http-ile-bağlantı) tercih edin. OpenCode içinde eski yerel stdio kaydını aynı isimli uzak sunucu ayarıyla değiştirin. Genel ve proje ayarlarında ikinci bir yerel kayıt bırakmayın.

**Tek bir bağlantı seçin.** [Stdio](#stdio-ile-bağlantı) ile Java sürecini OpenCode yönetir. [HTTP](#streamable-http-ile-bağlantı) ile aynı sunucuyu REST istemcileriyle paylaşabilirsiniz.

Örneklerde `ProjectPath` yerine SQL MCP klasörünüzün tam yolunu yazın. OpenCode ile çalışacağınız uygulamanın kökündeki `opencode.jsonc` veya `opencode.json` dosyasını düzenleyin. Mevcut bir yapılandırmada yalnızca `mcp.servers` altına `project-sql` kaydını ekleyin. Kaydı geçici olarak kapatmak için `"disabled": true` kullanın.

## Streamable HTTP ile bağlantı

Önce [HTTP sunucusunu başlatın](BAGLANTI.md#http-sunucusu). Aşağıdaki dosya yolu, sunucunun açılışta günlüğe yazdığı token dosyasını (`project-sql.token-dosyasi`) göstermelidir. [Token yenilendiğinde](BAGLANTI.md#http-token-yönetimi) OpenCode'u yeniden açın.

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
          "Authorization": "Bearer {file:ProjectPath/project-sql-token.txt}"
        }
      }
    }
  }
}
```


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
          "ProjectPath/build/libs/project-sql-mcp.jar",
          "--stdio"
        ]
      }
    }
  }
}
```

Stdio seçilirse Java sürecini OpenCode başlatır. SQLite bağlantılarını ve araç tercihlerini başlangıçta okur. [HTTP panelindeki](README.md#yönetim-paneli) geçici sorgu izni ayrı stdio sürecine aktarılmaz.

### Java yolu (iş yerinde farklıysa)

Jar **Java 21 veya üzeri** ister. Örneklerdeki `"java"`, PATH'te bulunan Java'yı çalıştırır. PATH'teki Java'yı ve sürümünü görmek için:

```powershell
where.exe java
```

```powershell
java -version
```

Komut bulunamazsa ya da sürüm 21'den eskiyse (`1.8`, `11`, `17` gibi), `command` dizisinin ilk elemanına Java 21'in tam yolunu yazın. Windows'ta da `/` kullanın; `\` kullanacaksanız JSON içinde `\\` yazmalısınız. `C:/Java/jdk-21` yalnız örnektir, kendi JDK klasörünüzü yazın:

```json
{
  "command": [
  "C:/Java/jdk-21/bin/java.exe", "-jar",
  "ProjectPath/build/libs/project-sql-mcp.jar", "--stdio"
  ]
}
```

JAVA_HOME Java 21 dizinini göstermelidir.

### Yolları ortam değişkeninden okutma

`ProjectPath` yerine ortam değişkeni kullanmak için SQL MCP kökünde PowerShell'den aşağıdaki komutu çalıştırın ve JSON yollarında `{env:PROJECT_SQL_HOME}` kullanın. Bu durumda OpenCode'u aynı terminalde açın.

```powershell
$env:PROJECT_SQL_HOME = (Get-Location).Path.Replace('\', '/')
```

### Tüm projelere komutla ekleme

Elle JSON düzenlemek istemezseniz SQL MCP kökünde çalıştırın. `$java` satırını kendi Java 21 yolunuzla değiştirin; PATH'teki Java 21 ise `'java'` bırakın.

```powershell
$java = 'java'   # ornek: 'C:/Java/jdk-21/bin/java.exe'
$jar = (Resolve-Path './build/libs/project-sql-mcp.jar').Path
opencode mcp add --global project-sql -- $java -jar "$jar" --stdio
```

Genel kayıt `%USERPROFILE%\.config\opencode\opencode.jsonc` içindedir. Proje bazında kayıt için `--global` seçeneğini kaldırıp komutu hedef proje dizininde çalıştırın.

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
      "command": ["java", "-jar", ".../project-sql-mcp.jar", "--stdio"],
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

>
> **Önceki sürüm (17.12.2026):** OpenCode **2.5.1** (`npm install -g @opencode/cli`) ile stdio ve HTTP ikisi de `connected` oldu. Eski 1.14.44 sürümüyle de iki mod bağlandı; o sürümde yanlış token `401` ile reddedildi. Yerel PostgreSQL 18.1'e karşı şema, tablo ve sorgu araçları çalıştı.

[OpenCode MCP sunucuları](https://opencode.ai/docs/mcp-servers/) · [Dosya değişkenleri](https://opencode.ai/docs/config/#file-contents) · [2.4.4 sürümü](https://github.com/anomalyco/opencode/releases/tag/v2.4.4)
