package com.tongyu.joycity.content;

import com.tongyu.joycity.common.*;
import com.tongyu.joycity.framework.*;
import com.tongyu.joycity.framework.Sessions.Principal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static com.tongyu.joycity.framework.Sessions.Scope.*;
import static com.tongyu.joycity.framework.CityDb.require;
import static com.tongyu.joycity.common.ApiResult.success;
import static com.tongyu.joycity.common.ErrorCode.*;

@RestController
class CommunityController {
    private static final String NOTES="""
        SELECT CAST(n.id AS CHAR) id,CAST(n.user_id AS CHAR) authorId, CONCAT('account-',n.user_id) owner,
               u.nickname author, u.avatar, n.title,n.content, CAST(NULLIF(n.shop_id,0) AS CHAR) shop,
               JSON_UNQUOTE(JSON_EXTRACT(n.images,'$[0]')) image,CAST(n.images AS CHAR) gallery,
               c.topic,c.height, IFNULL(s.distance_m<=2000,0) near, UNIX_TIMESTAMP(n.created_at)*1000 created,
               (SELECT COUNT(*) FROM jc_relation WHERE kind='LIKE' AND target_id=n.id) likes,
               (SELECT COUNT(*) FROM jc_comment WHERE note_id=n.id AND status='VISIBLE') comments,
               n.status='REJECTED' hidden, r.name city
        FROM jc_note n JOIN jc_user u ON u.id=n.user_id JOIN jc_note_card c ON c.note_id=n.id
        JOIN jc_region r ON c.region_id=r.id LEFT JOIN jc_shop_card s ON s.shop_id=n.shop_id
        WHERE c.deleted=0
        """;
    private static final String LIVE=" AND n.status='PUBLISHED' AND u.status='ACTIVE' ";
    private static final String COMMENTS="""
        SELECT CAST(m.id AS CHAR) id,CAST(m.note_id AS CHAR) note, CONCAT('account-',m.user_id) owner,
               u.nickname author, CAST(m.user_id AS CHAR) authorId, m.content, m.status='HIDDEN' hidden,
               UNIX_TIMESTAMP(m.created_at)*1000 created
        FROM jc_comment m JOIN jc_user u ON u.id=m.user_id JOIN jc_note n ON n.id=m.note_id
        JOIN jc_note_card c ON c.note_id=n.id WHERE c.deleted=0
        """;
    private final CityDb db;
    private final Images images;
    CommunityController(CityDb db,Images images){this.db=db;this.images=images;}

    @Access(PUBLIC)
    @GetMapping("/notes")
    ApiResult<?> list(@RequestParam String city){
        return success(db.rows(NOTES+LIVE+" AND c.region_id=? ORDER BY n.id DESC LIMIT 300",db.city(city)));
    }

    @Access(PUBLIC)
    @GetMapping("/notes/{id}")
    ApiResult<?> note(@PathVariable long id){
        return success(db.one(NOTES+LIVE+" AND n.id=?",id));
    }

    @Access(PUBLIC)
    @GetMapping("/notes/{id}/comments")
    ApiResult<?> comments(@PathVariable long id){
        return success(db.rows(COMMENTS+LIVE+" AND m.status='VISIBLE' AND n.id=? ORDER BY m.id DESC",id));
    }

    record Post(@NotBlank String city,@NotBlank @Size(max=80) String title,
                @NotBlank @Size(max=6000) String content, @NotBlank @Pattern(regexp="美食|旅行|玩乐") String topic,
                Long shop, @NotEmpty @Size(max=9) List<@NotNull @Positive Long> files,
                @Min(190) @Max(460) Integer height) {}

    @PostMapping("/notes")
    @Transactional
    public ApiResult<?> post(@RequestAttribute Principal principal,@RequestBody @Valid Post body){
        long uid=principal.userId(),region=db.city(body.city);
        if(body.shop!=null)db.id("SELECT id FROM jc_shop WHERE id=? AND region_id=? AND status='OPEN'",body.shop,region);
        String gallery=body.files.stream().distinct().map(x->"\""+images.owned(x,uid,"user")+"\"")
                .collect(java.util.stream.Collectors.joining(",","[","]"));
        long id=db.insert("""
            INSERT INTO jc_note(user_id,shop_id,title,content,images,status) VALUES(?,?,?,?,?,'PUBLISHED')
            """,uid,body.shop==null?0:body.shop,body.title.strip(),body.content.strip(),gallery);
        db.exec("INSERT INTO jc_note_card(note_id,region_id,topic,height) VALUES(?,?,?,?)",
                id,region,body.topic,body.height==null?300:body.height);
        var followers=db.jdbc.queryForList("""
            SELECT a.user_id FROM jc_relation a JOIN jc_preference p ON p.user_id=a.user_id
            WHERE a.kind='FOLLOW' AND a.target_id=? AND p.region_id=? AND p.enabled=1 AND p.label='关注动态'
            """,Long.class,uid,region);
        for(long f:followers)db.message(f,"follow-note-"+id,"你关注的作者发布了笔记",body.title,"/note/"+id);
        return success(Map.of("id",String.valueOf(id)));
    }

    @DeleteMapping("/notes/{id}")
    @Transactional
    public ApiResult<?> delete(@RequestAttribute Principal principal,@PathVariable long id){
        require(db.exec("""
            UPDATE jc_note_card c JOIN jc_note n ON c.note_id=n.id SET c.deleted=1
            WHERE n.id=? AND n.user_id=? AND c.deleted=0
            """,id,principal.userId())>0,NOT_FOUND,"未找到这篇笔记");
        db.exec("UPDATE jc_message_link SET path='/circle' WHERE path=?","/note/"+id);
        return success(true);
    }

    record Text(@NotBlank @Size(max=600) String content) {}
    @PostMapping("/notes/{id}/comments")
    @Transactional
    public ApiResult<?> comment(@RequestAttribute Principal principal,@PathVariable long id,@RequestBody @Valid Text body){
        long owner=liveAuthor(id);
        long comment=db.insert("INSERT INTO jc_comment(note_id,user_id,content,status) VALUES(?,?,?,'VISIBLE')",
                id,principal.userId(),body.content.strip());
        if(owner!=principal.userId())db.message(owner,"comment-"+comment,"你的笔记收到新评论",body.content.strip(),"/note/"+id);
        return success(Map.of("id",comment));
    }

    @DeleteMapping("/comments/{id}")
    ApiResult<?> removeComment(@PathVariable long id,@RequestAttribute Principal principal){
        require(db.exec("UPDATE jc_comment SET status='HIDDEN' WHERE user_id=? AND id=? AND status='VISIBLE'",
                principal.userId(),id)>0,NOT_FOUND,"评论已不存在");
        return success(true);
    }

    private long liveAuthor(long id){
        return db.id("""
            SELECT n.user_id FROM jc_note n JOIN jc_note_card c ON c.note_id=n.id
            WHERE n.id=? AND c.deleted=0 AND n.status='PUBLISHED'
            """,id);
    }

    record Relation(@NotBlank @Pattern(regexp="LIKE|NOTE|SHOP|FOLLOW") String kind,@Positive long targetId,@NotNull Boolean enabled){}
    @PutMapping("/me/relations")
    @Transactional
    public ApiResult<?> react(@RequestAttribute Principal principal,@Valid @RequestBody Relation action){
        long uid=principal.userId(),target=action.targetId;
        if(!action.enabled){
            db.exec("DELETE FROM jc_relation WHERE user_id=? AND kind=? AND target_id=?",uid,action.kind,target);
            return success(false);
        }
        switch(action.kind){
            case "LIKE","NOTE" -> liveAuthor(target);
            case "SHOP" -> db.id("SELECT id FROM jc_shop WHERE id=? AND status='OPEN'",target);
            case "FOLLOW" -> {
                require(uid!=target,INVALID,"不能关注自己");
                db.id("SELECT id FROM jc_user WHERE id=? AND status='ACTIVE'",target);
            }
            default -> throw new BusinessException(INVALID);
        }
        db.exec("INSERT IGNORE INTO jc_relation(user_id,kind,target_id) VALUES(?,?,?)",uid,action.kind,target);
        return success(true);
    }

    @GetMapping("/me/relations")
    ApiResult<?> relations(@RequestAttribute Principal principal) {
        return success(db.rows("""
            SELECT a.kind,CAST(a.target_id AS CHAR) id,u.nickname name FROM jc_relation a
            LEFT JOIN jc_user u ON u.id=a.target_id AND a.kind='FOLLOW'
            WHERE a.user_id=? ORDER BY a.id DESC
            """,principal.userId()));
    }

    record Report(@NotBlank @Pattern(regexp="NOTE|COMMENT") String kind,@Positive long targetId,@NotBlank @Size(max=180) String reason){}
    @PostMapping("/reports")
    @Transactional
    public ApiResult<?> report(@RequestAttribute Principal principal,@Valid @RequestBody Report action){
        long uid=principal.userId(),target=action.targetId;
        if(action.kind.equals("NOTE"))liveAuthor(target);
        else liveAuthor(db.id("SELECT note_id FROM jc_comment WHERE id=? AND status='VISIBLE'",target));
        db.id("SELECT id FROM jc_user WHERE id=? FOR UPDATE",uid);
        require(db.find("SELECT id FROM jc_report WHERE user_id=? AND kind=? AND target_id=? AND status='OPEN'",
                uid,action.kind,target)==null,CONFLICT,"已提交过举报，正在处理");
        db.exec("INSERT INTO jc_report(user_id,kind,target_id,reason,status) VALUES(?,?,?,?,'OPEN')",uid,action.kind,target,action.reason.strip());
        return success(true);
    }

    @Access(PLATFORM)
    @GetMapping("/admin/community")
    ApiResult<?> moderation(@RequestParam String city) {
        long region=db.city(city);
        return success(Map.of(
            "notes",db.rows(NOTES+" AND c.region_id=? ORDER BY n.id DESC LIMIT 500",region),
            "comments",db.rows(COMMENTS+" AND c.region_id=? ORDER BY m.id DESC LIMIT 500",region),
            "reports",db.rows("""
                SELECT r.id,r.kind,CAST(r.target_id AS CHAR) targetId,r.reason,r.status,
                       CAST(n.id AS CHAR) note,n.title,IF(r.kind='NOTE',n.content,m.content) content
                FROM jc_report r LEFT JOIN jc_comment m ON r.kind='COMMENT' AND r.target_id=m.id
                JOIN jc_note n ON n.id=IF(r.kind='NOTE',r.target_id,m.note_id)
                JOIN jc_note_card c ON c.note_id=n.id WHERE c.region_id=? ORDER BY r.status='OPEN' DESC,r.id DESC
                """,region)));
    }

    record Decision(@NotBlank @Pattern(regexp="NOTE|COMMENT") String kind,@Positive long targetId,
                    @NotNull Boolean hidden,Long reportId,@NotBlank @Size(max=160) String reason) {}
    @Access(PLATFORM)
    @PostMapping("/admin/community")
    @Transactional
    public ApiResult<?> decision(@RequestAttribute Principal principal,@RequestBody @Valid Decision a){
        if(a.reportId!=null) {
            long reporter=db.id("SELECT user_id FROM jc_report WHERE id=? AND kind=? AND target_id=? AND status='OPEN' FOR UPDATE",
                    a.reportId,a.kind,a.targetId);
            db.exec("UPDATE jc_report SET status='CLOSED' WHERE id=?",a.reportId);
            db.message(reporter,"report-done-"+a.reportId,"举报处理结果",a.reason,"/circle");
        }
        if(a.hidden || a.reportId==null){
            boolean note=a.kind.equals("NOTE");
            long author=db.id(note?"SELECT user_id FROM jc_note WHERE id=?":"SELECT user_id FROM jc_comment WHERE id=?",a.targetId);
            if(note)db.exec("UPDATE jc_note SET status=? WHERE id=?",a.hidden?"REJECTED":"PUBLISHED",a.targetId);
            else db.exec("UPDATE jc_comment SET status=? WHERE id=?",a.hidden?"HIDDEN":"VISIBLE",a.targetId);
            db.message(author,"moderate-"+UUID.randomUUID(),(note?"笔记":"评论")+(a.hidden?"已下架":"已恢复"),a.reason,"/circle");
        }
        db.audit(principal.userId(),"MODERATE_"+a.kind,a.targetId,(a.hidden?"下架":a.reportId!=null?"结案":"恢复")+" · "+a.reason);
        return success(true);
    }
}
