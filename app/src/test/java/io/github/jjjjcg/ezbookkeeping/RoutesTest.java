package io.github.jjjjcg.ezbookkeeping;
import org.junit.Test;
import static org.junit.Assert.*;

public class RoutesTest {
    @Test public void defaultsToPublic() {
        assertFalse(Routes.useLocal(false,"http://nas/","Home","Home"));
        assertFalse(Routes.useLocal(true,"","Home","Home"));
        assertFalse(Routes.useLocal(true,"http://nas/","",""));
        assertFalse(Routes.useLocal(true,"http://nas/","Home",""));
        assertFalse(Routes.useLocal(true,"http://nas/","Home",null));
        assertFalse(Routes.useLocal(true,"http://nas/","Home","home"));
        assertFalse(Routes.useLocal(true,"http://nas/","Home","Home-Guest"));
    }
    @Test public void matchExactSsid() {
        assertEquals("", Routes.ssid("<unknown ssid>"));
        assertEquals("", Routes.ssid(null));
        assertEquals("My Home ", Routes.ssid("\"My Home \""));
        assertTrue(Routes.useLocal(true,"https://nas:8181/","家 5G",Routes.ssid("\"家 5G\"")));
    }
    @Test public void normalize() {
        assertEquals("https://example.org/", Routes.address("example.org"));
        assertEquals("http://192.168.0.2:8080/", Routes.address(" http://192.168.0.2:8080 "));
        assertEquals("https://example.org/books/", Routes.address("example.org/books/mobile#!/settings"));
        assertEquals("https://[::1]:8181/sub/", Routes.address("https://[::1]:8181/sub"));
    }
    @Test public void rejectMalformed() {
        for (String s : new String[]{"", "ftp://a.b", "https://x:y@a.b", "https://app/?token=x",
                "https://abc:65536", "http://", "file:///etc", "javascript:alert(1)", "x.org\\@bad.net"})
            assertThrows(s, IllegalArgumentException.class, () -> Routes.address(s));
    }
    @Test public void isolateOrigins() {
        String base = "https://example.org/ledger/";
        assertTrue(Routes.sameOrigin(base, "https://EXAMPLE.org:443/other"));
        for (String s : new String[]{"http://example.org","https://example.org.evil.test/",
                "https://example.org:8443","https://evil@example.org","file:///tmp","intent://example.org"})
            assertFalse(Routes.sameOrigin(base, s));
    }
    @Test public void overviewQuerySeparatorsDoNotAffectTheOrigin() {
        String base = "http://nas.local:8080/";
        String query = "api/v1/transactions/amounts.json?query=today_1_2|thisWeek_3_4";
        assertTrue(Routes.sameOrigin(base,base+query));
        assertTrue(Routes.sameOrigin(base,base+query.replace("|","%7C")));
        assertFalse(Routes.sameOrigin(base,"http://nas.local:8081/"+query));
        assertFalse(Routes.sameOrigin(base,"http://nas.local.evil.example:8080/"+query));
        assertFalse(Routes.sameOrigin(base,"http://other.example/?next="+base+query));
    }
    @Test public void avoidInterruptingEntry() {
        String base = "https://example.org/ledger/";
        assertTrue(Routes.home(base, base+"mobile#!/"));
        assertTrue(Routes.home(base, base+"mobile#/"));
        assertFalse(Routes.home(base, base+"mobile#!/transaction/add"));
        assertFalse(Routes.home(base, base+"mobile#/transaction/edit?id=123"));
        assertFalse(Routes.home(base, base+"mobile?code=private"));
        assertFalse(Routes.home(base, "https://example.org/mobile#/"));
    }
}
