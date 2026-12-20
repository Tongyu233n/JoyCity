package com.tongyu.joycity.user;

import com.tongyu.joycity.common.*;
import com.tongyu.joycity.framework.*;
import com.tongyu.joycity.framework.Sessions.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import static com.tongyu.joycity.framework.Sessions.Scope.*;
import static com.tongyu.joycity.framework.CityDb.require;
import static com.tongyu.joycity.common.ApiResult.success;
import static com.tongyu.joycity.common.ErrorCode.*;

@RestController
class StaffController {
    private final Sessions sessions;
    private final AccountService accounts;
    private final BCryptPasswordEncoder encoder;
    private final CityDb db;
    private final String setupKey;

    StaffController(Sessions sessions, AccountService accounts, BCryptPasswordEncoder encoder,
                    CityDb db, @Value("${joycity.admin-setup-key:}")String setupKey) {
        this.sessions=sessions;
        this.accounts=accounts;
        this.encoder=encoder;
        this.db=db;
        this.setupKey=setupKey;
    }

    record Setup(@NotBlank @Size(max=128) String key, @NotBlank @Pattern(regexp="[0-9]{6,20}")String phone,
                 @NotBlank @Size(min=12,max=72)String password, @NotBlank @Size(max=40)String nickname) {}
    record Login(@NotBlank @Pattern(regexp="[0-9]{6,20}")String phone,
                 @NotBlank @Size(min=8,max=72)String password,@NotNull Scope scope){}

    boolean canSetup() {
        return setupKey.length()>=32 && db.id("""
            SELECT COUNT(*) FROM jc_user_role ur JOIN jc_role r ON r.id=ur.role_id WHERE r.code='ADMIN'
            """)==0;
    }

    @Access(PUBLIC)
    @GetMapping("/auth/setup")
    ApiResult<?> state(){return success(Map.of("available",canSetup()));}

    @Transactional
    @Access(PUBLIC)
    @PostMapping("/auth/setup")
    public ApiResult<Session> setup(@Valid @RequestBody Setup body){
        accounts.limit("setup",10,300);
        long role=db.id("SELECT id FROM jc_role WHERE code='ADMIN' FOR UPDATE");
        require(canSetup() && MessageDigest.isEqual(setupKey.getBytes(StandardCharsets.UTF_8),
                body.key.getBytes(StandardCharsets.UTF_8)),FORBIDDEN,"初始化密钥无效或已完成初始化");
        accounts.checkLength(body.password);
        require(db.find("SELECT id FROM jc_user WHERE phone=?",body.phone)==null, CONFLICT,"请使用未注册的管理员手机号");
        long uid=db.insert("""
            INSERT INTO jc_user(phone,nickname,password_hash,status,points,growth) VALUES(?,?,?,'ACTIVE',0,0)
            """,body.phone,body.nickname.strip(),encoder.encode(body.password));
        db.exec("INSERT INTO jc_user_role(user_id,role_id) VALUES(?,?)",uid,role);
        db.audit(uid,"ADMIN_CREATE",uid,"初始化平台管理员");
        return success(sessions.issue(uid,PLATFORM));
    }

    @Access(PUBLIC)
    @PostMapping("/auth/staff")
    ApiResult<Session> login(@Valid @RequestBody Login body){
        require(body.scope==MERCHANT || body.scope==PLATFORM || body.scope==APPLICANT,INVALID,"请选择登录入口");
        long uid=accounts.passwordUser(body.phone,body.password);
        db.checkAccess(uid,body.scope);
        return success(sessions.issue(uid,body.scope));
    }

    @Access({PLATFORM,MERCHANT})
    @GetMapping("/staff/session")
    ApiResult<?> profile(@RequestAttribute Principal principal) {
        long id=principal.userId();
        var shops=principal.scope()==MERCHANT? db.rows("""
          SELECT s.id,s.name,r.name AS city,c.name AS category
          FROM jc_shop s JOIN jc_merchant m ON s.merchant_id=m.id
          JOIN jc_region r ON r.id=s.region_id JOIN jc_category c ON c.id=s.category_id
          WHERE m.status='APPROVED' AND m.owner_id=? ORDER BY s.id
          """,id): List.of();
        return success(Map.of("userId",id,"scope",principal.scope(),"nickname",accounts.active(id).nickname(),"shops",shops));
    }

    @Access({PLATFORM,MERCHANT,APPLICANT})
    @PostMapping("/staff/logout")
    ApiResult<?> logout(@RequestAttribute Principal principal) {
        sessions.logout(principal);
        return success(true);
    }
}
