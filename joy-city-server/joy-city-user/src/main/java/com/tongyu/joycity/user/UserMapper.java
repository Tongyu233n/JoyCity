package com.tongyu.joycity.user;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.*;
import java.time.Instant;

@Mapper
public interface UserMapper {
    record Profile(long id, String phone, String nickname, String avatar, String status,
                   int points, int growth, Instant createdAt, Instant updatedAt) {}
    record Visit(long id, long userId, String kind, long targetId, Instant createdAt, Instant updatedAt) {}

    @Insert("INSERT INTO jc_user(phone,nickname,password_hash,status,points,growth) VALUES(#{phone},#{nickname},#{hash},'ACTIVE',0,0)")
    void register(String phone, String nickname, String hash);

    @Select("SELECT password_hash FROM jc_user WHERE phone=#{phone}")
    String passwordHash(String phone);

    @Select("SELECT id FROM jc_user WHERE phone=#{phone}")
    Long findId(String phone);

    @Select("SELECT id,phone,nickname,avatar,status,points,growth,created_at,updated_at FROM jc_user WHERE id=#{id}")
    Profile profile(long id);

    @Update("UPDATE jc_user SET nickname=#{nickname},avatar=COALESCE(#{avatar},avatar) WHERE id=#{id} AND status='ACTIVE'")
    void edit(long id, String nickname, String avatar);

    @Insert("INSERT INTO jc_visit(user_id,kind,target_id) SELECT #{userId},#{kind},id FROM jc_shop WHERE id=#{targetId}")
    int visit(long userId, String kind, long targetId);

    @Select("SELECT id,user_id,kind,target_id,created_at,updated_at FROM jc_visit WHERE user_id=#{userId} AND id=LAST_INSERT_ID()")
    Visit lastVisit(long userId);

    @Select("SELECT id,user_id,kind,target_id,created_at,updated_at FROM jc_visit WHERE user_id=#{userId} ORDER BY created_at DESC,id DESC")
    Page<Visit> history(Page<Visit> page, @Param("userId") long userId);
}