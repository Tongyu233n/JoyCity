package com.tongyu.joycity.bootstrap;

import com.tongyu.joycity.framework.Access;
import static com.tongyu.joycity.framework.Sessions.Scope.PUBLIC;
import com.tongyu.joycity.common.ApiResult;
import com.tongyu.joycity.framework.BusinessModule;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class HealthController {
    record Health(String status, int moduleCount) {}

    private final List<BusinessModule> modules;

    HealthController(List<BusinessModule> modules) {
        this.modules = modules;
    }

    @Access(PUBLIC)
    @GetMapping("/health")
    ApiResult<Health> health() {
        return ApiResult.success(new Health("UP", modules.size()));
    }
}