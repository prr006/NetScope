package com.netscope;

import com.netscope.service.NetworkSafety;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.lang.reflect.Field;
import static org.junit.jupiter.api.Assertions.*;

class NetworkSafetyTest {
    private NetworkSafety safety() { return new NetworkSafety(); }
    @Test void rejectsLoopbackAndPrivateDestinations() {
        NetworkSafety safety=safety();
        assertThrows(ResponseStatusException.class,()->safety.validateHost("127.0.0.1"));
        assertThrows(ResponseStatusException.class,()->safety.validateHost("192.168.1.5"));
        assertThrows(ResponseStatusException.class,()->safety.validateHost("203.0.113.8"));
        assertThrows(ResponseStatusException.class,()->safety.validateUrl("http://localhost/admin"));
    }
    @Test void onlyAcceptsHttpAndHttpsUrlsAndRejectsEmbeddedCredentials() {
        NetworkSafety safety=safety();
        assertThrows(ResponseStatusException.class,()->safety.validateUrl("file:///etc/passwd"));
        assertThrows(ResponseStatusException.class,()->safety.validateUrl("http://user:secret@example.com"));
        assertThrows(ResponseStatusException.class,()->safety.validateUrl("https://127.0.0.1/health"));
    }
    @Test void localDevelopmentOverrideMustBeExplicit() throws Exception {
        NetworkSafety safety=safety();Field field=NetworkSafety.class.getDeclaredField("allowPrivate");field.setAccessible(true);field.setBoolean(safety,true);
        assertDoesNotThrow(()->safety.validateHost("127.0.0.1"));
    }
}
