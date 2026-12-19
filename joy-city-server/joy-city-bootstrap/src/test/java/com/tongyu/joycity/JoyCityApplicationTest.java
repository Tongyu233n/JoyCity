package com.tongyu.joycity;

import com.tongyu.joycity.framework.BusinessModule;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties={"joycity.jwt-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", "joycity.venue-jobs=false"})
class JoyCityApplicationTest {
    @Test
    void loadsAllBusinessModules(@Autowired List<BusinessModule> modules) {
        assertThat(modules).extracting(m -> m.getClass().getPackageName().substring("com.tongyu.joycity.".length()))
                .containsExactlyInAnyOrder("user", "shop", "marketing", "trade",
                        "reservation", "content", "message", "analysis");
    }
}
