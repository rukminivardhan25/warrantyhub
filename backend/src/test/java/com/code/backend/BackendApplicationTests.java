package com.code.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "warrantyhub.registration.otp-hmac-secret="
                + "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
class BackendApplicationTests {

    @Test
    void contextLoads() {
    }

}
