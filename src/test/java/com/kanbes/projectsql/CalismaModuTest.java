package com.kanbes.projectsql;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.kanbes.projectsql.cli.CalismaModu;
import com.kanbes.projectsql.cli.CalismaModu.Mod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CalismaModuTest {

    @Test
    void bayraksizHttpVeSpringArgumanlariGecer() {
        CalismaModu m = CalismaModu.coz(new String[] {"--server.port=9000"});
        assertEquals(Mod.HTTP, m.mod());
        assertTrue(m.web());
        assertArrayEquals(new String[] {"--server.port=9000"}, m.springArgumanlari());
    }

    @Test
    void kontrolHedefiniAlir() {
        CalismaModu m = CalismaModu.coz(new String[] {"--kontrol", "sybase", "--x=1"});
        assertEquals(Mod.KONTROL, m.mod());
        assertEquals("sybase", m.kontrolHedefi());
        assertArrayEquals(new String[] {"--x=1"}, m.springArgumanlari());
    }

    @Test
    void ikiModReddedilir() {
        assertThrows(IllegalArgumentException.class, () -> CalismaModu.coz(new String[] {"--stdio", "--kontrol"}));
    }

    /** Eski istemci ayarlari (--config config.json) sessizce HTTP moduna dusmemeli. */
    @ParameterizedTest
    @ValueSource(strings = {"--config", "--config=a.json", "--http", "--port"})
    void eskiBayraklarAcikHataVerir(String bayrak) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> CalismaModu.coz(new String[] {bayrak, "x"}));
        assertTrue(e.getMessage().contains("artik kullanilmiyor"), e.getMessage());
    }
}
