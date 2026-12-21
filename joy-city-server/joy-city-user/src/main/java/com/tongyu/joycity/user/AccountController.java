package com.tongyu.joycity.user;

import com.tongyu.joycity.framework.Access;
import static com.tongyu.joycity.framework.Sessions.Scope.PUBLIC;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tongyu.joycity.common.*;
import com.tongyu.joycity.framework.Sessions;
import com.tongyu.joycity.framework.Sessions.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
class AccountController {
    private static final String PHONE = "[0-9]{6,20}";
    record Phone(@NotBlank @Pattern(regexp=PHONE) String phone) {}
    record Login(@NotBlank @Pattern(regexp=PHONE) String phone, @NotBlank @Size(min=8,max=72) String password) {}
    record Sms(@NotBlank @Pattern(regexp=PHONE) String phone, @NotBlank @Pattern(regexp="[0-9]{6}") String code) {}
    record Register(@NotBlank @Pattern(regexp=PHONE) String phone, @NotBlank @Pattern(regexp="[0-9]{6}") String code,
                    @NotBlank @Size(min=8,max=72) String password, @NotBlank @Size(max=180) String nickname) {}
    record Edit(@NotBlank @Size(max=180) String nickname, Long avatarId,Boolean removeAvatar) {}
    record Visit(@NotBlank @Pattern(regexp="VIEW|CLICK") String kind, @Positive long targetId) {}

    private final AccountService service;
    private final UserMapper users;
    private final Sessions sessions;
    private final com.tongyu.joycity.framework.Images images;

    AccountController(AccountService service, UserMapper users, Sessions sessions, com.tongyu.joycity.framework.Images images) {
        this.images=images;
        this.service = service;
        this.users = users;
        this.sessions = sessions;
    }

    @Access(PUBLIC)
    @GetMapping("/auth/methods")
    ApiResult<?> methods() {
        return ApiResult.success(Map.of("smsLogin",service.smsLoginAvailable(),"registration",service.registrationAvailable()));
    }

    @Access(PUBLIC)
    @PostMapping("/auth/codes")
    ApiResult<?> codes(@Valid @RequestBody Phone body, jakarta.servlet.http.HttpServletRequest request) {
        var code=service.send(body.phone(),request.getRemoteAddr());
        return ApiResult.success(code==null ? Map.of("success",true) : Map.of("success",true,"devCode",code));
    }

    @Access(PUBLIC)
    @PostMapping("/auth/register")
    ApiResult<Session> register(@Valid @RequestBody Register body) {
        return ApiResult.success(service.register(body.phone(),body.code(),body.password(),body.nickname()));
    }

    @Access(PUBLIC)
    @PostMapping("/auth/login")
    ApiResult<Session> login(@Valid @RequestBody Login body) {
        return ApiResult.success(service.login(body.phone(),body.password()));
    }

    @Access(PUBLIC)
    @PostMapping("/auth/sms-login")
    ApiResult<Session> sms(@Valid @RequestBody Sms body) {
        return ApiResult.success(service.smsLogin(body.phone(),body.code()));
    }

    @PostMapping("/auth/logout")
    ApiResult<?> logout(@RequestAttribute Principal principal) {
        sessions.logout(principal);
        return ApiResult.success(Map.of("success", true));
    }

    @GetMapping("/me")
    ApiResult<UserMapper.Profile> profile(@RequestAttribute Principal principal) {
        return ApiResult.success(service.active(principal.userId()));
    }

    @PatchMapping("/me")
    ApiResult<UserMapper.Profile> edit(@RequestAttribute Principal principal, @Valid @RequestBody Edit body) {
        String avatar=body.avatarId()!=null?images.owned(body.avatarId(),principal.userId(),"user"):Boolean.TRUE.equals(body.removeAvatar())?"":null;
        users.edit(principal.userId(),body.nickname().strip(),avatar);
        return profile(principal);
    }

    @PostMapping("/visits")
    ApiResult<UserMapper.Visit> visit(@RequestAttribute Principal principal, @Valid @RequestBody Visit body) {
        return ApiResult.success(service.visit(principal.userId(),body.kind(),body.targetId()));
    }

    @GetMapping("/me/history")
    ApiResult<PageResult<UserMapper.Visit>> history(@RequestAttribute Principal principal,
            @RequestParam(defaultValue="1") @Min(1) int page,
            @RequestParam(defaultValue="20") @Min(1) @Max(100) int size) {
        service.active(principal.userId());
        var result = users.history(new Page<>(page,size),principal.userId());
        return ApiResult.success(new PageResult<>(result.getRecords(),result.getTotal()));
    }
}