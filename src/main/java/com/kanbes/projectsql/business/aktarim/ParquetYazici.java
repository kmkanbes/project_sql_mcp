package com.kanbes.projectsql.business.aktarim;

import com.kanbes.projectsql.hata.SqlHatasi;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.parquet.format.*;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.nio.file.StandardOpenOption.CREATE_NEW;

/** Düz UTF-8 metadata tabloları. Her sütun için PLAIN kodlu, sıkıştırmasız bir sayfa/grup. */
final class ParquetYazici {
    private static final byte[] IMZA = "PAR1".getBytes(UTF_8);
    private final List<String> alanlar;
    private final List<List<String>> satirlar = new ArrayList<>();

    ParquetYazici(String... alanlar) {
        this.alanlar = List.of(alanlar);
    }

    void ekle(String... satir) {
        if (satir.length != alanlar.size()) throw new IllegalArgumentException("Alan sayisi");
        satirlar.add(List.of(satir));
    }

    void yaz(Path yol) throws IOException {
        var sema = new ArrayList<SchemaElement>();
        sema.add(new SchemaElement("schema").setNum_children(alanlar.size()));
        for (String ad : alanlar) {
            sema.add(new SchemaElement(ad).setType(Type.BYTE_ARRAY)
                    .setRepetition_type(FieldRepetitionType.REQUIRED).setConverted_type(ConvertedType.UTF8));
        }
        try (var out = new DataOutputStream(Files.newOutputStream(yol, CREATE_NEW))) {
            out.write(IMZA);
            var gruplar = new ArrayList<RowGroup>();
            for (int ilk = 0; ilk < satirlar.size(); ilk += 4096) {
                int adet = Math.min(4096, satirlar.size() - ilk);
                long bas = out.size();
                var parcalar = new ArrayList<ColumnChunk>();
                for (int k = 0; k < alanlar.size(); k++) {
                    var tampon = new ByteArrayOutputStream();
                    var veri = new DataOutputStream(tampon);
                    for (int i = ilk; i < ilk + adet; i++) {
                        byte[] metin = satirlar.get(i).get(k).getBytes(UTF_8);
                        veri.writeInt(Integer.reverseBytes(metin.length));
                        veri.write(metin);
                    }
                    long konum = out.size();
                    var sayfa = new PageHeader(PageType.DATA_PAGE, tampon.size(), tampon.size())
                            .setData_page_header(new DataPageHeader(adet, Encoding.PLAIN, Encoding.RLE, Encoding.RLE));
                    Util.writePageHeader(sayfa, out);
                    tampon.writeTo(out);
                    long boyut = out.size() - konum;
                    var meta = new ColumnMetaData(Type.BYTE_ARRAY, List.of(Encoding.PLAIN, Encoding.RLE),
                            List.of(alanlar.get(k)), CompressionCodec.UNCOMPRESSED, adet, boyut, boyut, konum);
                    parcalar.add(new ColumnChunk(konum).setMeta_data(meta));
                }
                gruplar.add(new RowGroup(parcalar, out.size() - bas, adet));
            }
            int konum = out.size();
            Util.writeFileMetaData(new FileMetaData(1, sema, satirlar.size(), gruplar), out);
            out.writeInt(Integer.reverseBytes(out.size() - konum));
            out.write(IMZA);
        }
    }
}
