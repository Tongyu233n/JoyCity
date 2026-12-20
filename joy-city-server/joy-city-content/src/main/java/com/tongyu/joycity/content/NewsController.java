package com.tongyu.joycity.content;

import com.tongyu.joycity.common.*;
import com.tongyu.joycity.framework.*;
import com.tongyu.joycity.framework.Sessions.Principal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import static com.tongyu.joycity.framework.Sessions.Scope.*;
import static com.tongyu.joycity.framework.CityDb.require;
import static com.tongyu.joycity.common.ApiResult.success;
import static com.tongyu.joycity.common.ErrorCode.*;

@RestController
class NewsController {
    private static final String SELECT="""
        SELECT CAST(n.id AS CHAR) id, r.name city, n.title, c.subtitle, c.label category, n.content body,
               c.featured, IF(n.status='PUBLISHED',1,0) published, c.revision, c.cover_id coverId,
               CONCAT('/api/v1/media/',f.path) cover, UNIX_TIMESTAMP(n.published_at)*1000 publishedAt
        FROM jc_news n JOIN jc_news_card c ON n.id=c.news_id JOIN jc_region r ON r.id=n.region_id
        LEFT JOIN jc_file f ON f.id=c.cover_id
        WHERE c.deleted=0
        """;
    private static final String LIVE=" AND n.status='PUBLISHED' AND (n.expires_at IS NULL OR n.expires_at>NOW()) ";
    private static final String SORT=" ORDER BY c.priority DESC, n.published_at DESC, n.id DESC";
    private final CityDb db;
    private final Images images;
    NewsController(CityDb db, Images images){this.db=db;this.images=images;}

    record Article(@NotBlank @Size(max=56) String title, @NotBlank @Size(max=90) String subtitle,
                   @NotBlank @Size(max=32) String category, @NotBlank @Size(max=10000) String body,
                   boolean featured, boolean published, Long coverId, Integer revision) {}

    @Access(PUBLIC)
    @GetMapping("/news")
    ApiResult<?> news(@RequestParam String city){
        return success(db.rows(SELECT+LIVE+" AND n.region_id=?"+SORT, db.city(city)));
    }

    @Access(PUBLIC)
    @GetMapping("/news/{id}")
    ApiResult<?> article(@PathVariable long id){
        return success(db.one(SELECT+LIVE+" AND n.id=?",id));
    }

    @Access(PLATFORM)
    @GetMapping("/admin/news")
    ApiResult<?> list(@RequestParam String city) {
        return success(db.rows(SELECT+" AND n.region_id=?"+SORT, db.city(city)));
    }

    @Access(PLATFORM)
    @PostMapping("/admin/news")
    @Transactional
    public ApiResult<?> create(@RequestAttribute Principal principal, @RequestParam String city,
                               @RequestBody @Valid Article body) {
        return save(principal.userId(),city,0,body);
    }

    @Access(PLATFORM)
    @PutMapping("/admin/news/{id}")
    @Transactional
    public ApiResult<?> edit(@RequestAttribute Principal principal, @PathVariable long id, @RequestParam String city,
                             @RequestBody @Valid Article body) {
        require(id>0,INVALID,"请选择要编辑的资讯");
        return save(principal.userId(),city,id,body);
    }

    private long lockCity(String city) {
        return db.id("SELECT id FROM jc_region WHERE name=? AND level='CITY' ORDER BY id LIMIT 1 FOR UPDATE",city);
    }

    private ApiResult<?> save(long uid,String city,long id,Article a) {
        long region=lockCity(city);
        boolean create=id==0;
        boolean wasLive=false;
        Long oldFile=null;
        if(!create) {
            var prev=db.one(SELECT+" AND n.id=? AND n.region_id=? FOR UPDATE",id,region);
            require(a.revision!=null && ((Number)prev.get("revision")).intValue()==a.revision,CONFLICT,"该资讯已有更新，请刷新后再编辑");
            wasLive=((Number)prev.get("published")).intValue()==1;
            if(prev.get("coverId") instanceof Number f) oldFile=f.longValue();
        }
        if(a.coverId!=null && !a.coverId.equals(oldFile)) images.owned(a.coverId,uid,"news");
        if(a.published && a.featured) require(db.id("""
            SELECT COUNT(*) FROM jc_news_card c JOIN jc_news n ON c.news_id=n.id
            WHERE c.deleted=0 AND c.featured=1 AND n.region_id=? AND n.id<>?
            """+LIVE,region,id)<5,CONFLICT,"首页最多 5 张轮播，请先移出一条");
        String status=a.published?"PUBLISHED":"DRAFT";
        String type=switch(a.category) {
            case "交通出行" -> "TRAFFIC";
            case "民生通知" -> "NOTICE";
            case "政策公告" -> "POLICY";
            default -> "HOT";
        };
        if(create) {
            id=db.insert("""
                INSERT INTO jc_news(region_id,title,category,content,source_url,published_at,status)
                VALUES(?,?,?,?,'',NOW(),?)
                """,region,a.title.strip(),type,a.body.strip(),status);
            db.exec("INSERT INTO jc_news_card(news_id,subtitle,label,cover_id,featured) VALUES(?,?,?,?,?)",
                    id,a.subtitle.strip(),a.category.strip(),a.coverId,a.featured);
        } else {
            db.exec("""
                UPDATE jc_news SET title=?,category=?,content=?,published_at=IF(?,NOW(),published_at),status=? WHERE id=?
                """,a.title.strip(),type,a.body.strip(),a.published&&!wasLive,status,id);
            db.exec("UPDATE jc_news_card SET subtitle=?,label=?,cover_id=?,featured=?,revision=revision+1 WHERE news_id=?",
                    a.subtitle.strip(),a.category.strip(),a.coverId,a.featured,id);
        }
        db.audit(uid,create?"NEWS_CREATE":"NEWS_EDIT",id,city+" · "+a.title+(a.published?" · 发布":" · 存为草稿"));
        if(a.published && !wasLive) {
            String event="news-"+id+"-"+(create?1:a.revision+1);
            db.exec("""
                INSERT IGNORE INTO jc_message(user_id,event_key,title,content)
                SELECT p.user_id,?,?,? FROM jc_preference p JOIN jc_user u ON u.id=p.user_id
                WHERE p.region_id=? AND p.label=? AND p.enabled=1 AND u.status='ACTIVE'
                """,event,a.title,a.subtitle,region,a.category.equals("限时活动")?"优惠活动":"区域快讯");
            db.exec("""
                INSERT IGNORE INTO jc_message_link(message_id,path)
                SELECT id,? FROM jc_message WHERE event_key=?
                ""","/article/"+id,event);
        }
        return success(db.one(SELECT+" AND n.id=?",id));
    }

    @Access(PLATFORM)
    @PutMapping("/admin/news/{id}/pin")
    @Transactional
    public ApiResult<?> pin(@RequestAttribute Principal principal,@PathVariable long id,@RequestParam String city,
                            @RequestParam int revision) {
        long region=lockCity(city);
        long next=db.id("SELECT COALESCE(MAX(priority),0)+1 FROM jc_news_card");
        require(db.exec("""
            UPDATE jc_news_card c JOIN jc_news n ON c.news_id=n.id SET c.priority=?, c.revision=c.revision+1
            WHERE n.id=? AND n.region_id=? AND c.deleted=0 AND c.revision=?
            """,next,id,region,revision)==1,CONFLICT,"资讯已变更，请刷新后重试");
        db.audit(principal.userId(),"NEWS_PIN",id,city+" · 置顶"+db.text("SELECT title FROM jc_news WHERE id=?",id));
        return success(true);
    }

    @Access(PLATFORM)
    @DeleteMapping("/admin/news/{id}")
    @Transactional
    public ApiResult<?> remove(@RequestAttribute Principal principal,@PathVariable long id,@RequestParam String city,
                               @RequestParam int revision) {
        long region=lockCity(city);
        require(db.exec("""
            UPDATE jc_news_card c JOIN jc_news n ON c.news_id=n.id SET c.deleted=1,n.status='OFFLINE',c.revision=c.revision+1
            WHERE n.id=? AND n.region_id=? AND c.deleted=0 AND c.revision=?
            """,id,region,revision)>0,CONFLICT,"资讯已变更，请刷新后重试");
        db.exec("UPDATE jc_message_link SET path='/news' WHERE path=?","/article/"+id);
        db.audit(principal.userId(),"NEWS_REMOVE",id,city+" · 删除"+db.text("SELECT title FROM jc_news WHERE id=?",id));
        return success(true);
    }
}
