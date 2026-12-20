package com.tongyu.joycity.framework;

import com.tongyu.joycity.common.*;
import com.tongyu.joycity.framework.Sessions.Scope;
import java.sql.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;
import static com.tongyu.joycity.common.ErrorCode.*;

@Component
public class CityDb {
    public final JdbcTemplate jdbc;
    public CityDb(JdbcTemplate jdbc) {this.jdbc=jdbc;}

    public static void require(boolean ok, ErrorCode error, String message) {
        if(!ok) throw new BusinessException(error,message);
    }

    public int exec(String sql,Object...args) {return jdbc.update(sql,args);}
    public long insert(String sql,Object...args) {
        var keys=new GeneratedKeyHolder();
        jdbc.update(connection->{
            var ps=connection.prepareStatement(sql,Statement.RETURN_GENERATED_KEYS);
            for(int i=0;i<args.length;i++)ps.setObject(i+1,args[i]);
            return ps;
        },keys);
        return Objects.requireNonNull(keys.getKey()).longValue();
    }

    public List<Map<String,Object>> rows(String sql,Object...args){return jdbc.queryForList(sql,args);}
    public Map<String,Object> one(String sql,Object...args) {
        var data=rows(sql,args);
        if(data.isEmpty())throw new BusinessException(NOT_FOUND);
        return data.get(0);
    }
    public Long find(String sql,Object...args) {
        var result=jdbc.queryForList(sql,Long.class,args);
        return result.isEmpty()?null:result.get(0);
    }
    public long id(String sql,Object...args) {
        var id=find(sql,args);
        if(id==null)throw new BusinessException(NOT_FOUND);
        return id;
    }
    public String text(String sql,Object...args) {
        var values=jdbc.queryForList(sql,String.class,args);
        return values.isEmpty()?null:values.get(0);
    }
    public long city(String name) {
        return id("SELECT id FROM jc_region WHERE name=? AND level='CITY' ORDER BY id LIMIT 1",name);
    }
    public void audit(long uid,String action,Object target,String detail) {
        exec("INSERT INTO jc_audit(user_id,action,target,detail) VALUES(?,?,?,?)",uid,action,String.valueOf(target),detail);
    }
    public void checkAccess(long uid,Scope role) {
        require(id("SELECT COUNT(*) FROM jc_user WHERE id=? AND status='ACTIVE'",uid)>0,FORBIDDEN,"该账号已停用");
        if(role==Scope.PLATFORM) require(id("""
                SELECT COUNT(*) FROM jc_user_role ur JOIN jc_role r ON r.id=ur.role_id
                 WHERE ur.user_id=? AND r.code='ADMIN'
                """,uid)>0,FORBIDDEN,"该账号没有平台管理权限");
        if(role==Scope.MERCHANT) require(id("""
                SELECT COUNT(*) FROM jc_merchant WHERE owner_id=? AND status='APPROVED'
                """,uid)>0,FORBIDDEN,"该账号尚未通过商家入驻审核");
    }
    public void ownShop(long uid,long shop){
        require(id("""
            SELECT COUNT(*) FROM jc_shop s JOIN jc_merchant m ON m.id=s.merchant_id
             WHERE s.id=? AND m.owner_id=? AND m.status='APPROVED'
            """,shop,uid)>0,NOT_FOUND,"未找到该门店");
    }

    public void message(long user,String event,String title,String content,String path){
        exec("""
            INSERT INTO jc_message(user_id,event_key,title,content) VALUES(?,?,?,?)
            ON DUPLICATE KEY UPDATE id=id
            """,user,event,title,content);
        exec("""
            INSERT INTO jc_message_link(message_id,path)
            SELECT id,? FROM jc_message WHERE user_id=? AND event_key=?
            ON DUPLICATE KEY UPDATE path=VALUES(path)
            """,path,user,event);
    }
}
