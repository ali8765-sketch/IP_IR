package com.v2ray.ang.handler

import com.v2ray.ang.dto.ExitCountry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ChaparExitTest {

    @Test
    fun readsTheCountryOnly() {
        assertEquals(ExitCountry("IR"), ChaparExit.parse("fl=1\nh=www.example.com\nip=192.0.2.7\nuag=a=b\nloc=IR\ntls=TLSv1.3\n"))
        assertEquals(ExitCountry("DE"), ChaparExit.parse("ip=2001:db8::7\r\nloc=DE\r\n"))
    }

    @Test
    fun anythingElseIsUnknown() {
        for (page in listOf("", "<html>blocked</html>", "ip=192.0.2.7", "loc=", "loc=XX", "loc=Iran", "loc=<b>", "uag=loc=IR")) {
            assertEquals(ExitCountry(null), ChaparExit.parse(page), page)
        }
    }
}
