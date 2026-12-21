package com.tongyu.joycity.trade;

import com.tongyu.joycity.framework.CityDb;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static com.tongyu.joycity.framework.CityDb.require;
import static com.tongyu.joycity.common.ErrorCode.*;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
class StoreOrders {
    private static final ZoneId CITY=ZoneId.of("Asia/Shanghai");
    private final CityDb db;
    StoreOrders(CityDb db){this.db=db;}
    private static long number(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
    private static Long optional(Map<String,Object> row,String key){return row.get(key)==null?null:number(row,key);}

    public long create(long user,String key,TradeController.Buy b){
        require(b.teamId()==null||b.dealId()!=null,INVALID,"请指定拼团活动");
        require(b.dealId()==null||b.couponId()==null,INVALID,"拼团不可叠加优惠券");
        String request="store-"+key;
        var prior=db.rows("""
            SELECT o.id,o.product_id,l.visit_day,l.paid_price,o.payable,w.coupon_id,t.deal_id,o.team_id,l.team_role
            FROM jc_orders o JOIN jc_order_line l ON l.order_id=o.id
            LEFT JOIN jc_wallet w ON o.wallet_id=w.id LEFT JOIN jc_team t ON o.team_id=t.id
            WHERE o.user_id=? AND o.request_key=?
            """,user,request);
        if(!prior.isEmpty()){
            var old=prior.get(0);
            require(number(old,"product_id")==b.productId() && number(old,"paid_price")==b.price() && number(old,"payable")==b.due()
                && Objects.equals(optional(old,"coupon_id"),b.couponId()) && Objects.equals(optional(old,"deal_id"),b.dealId())
                && Objects.equals("参团".equals(old.get("team_role"))?optional(old,"team_id"):null,b.teamId())
                && Objects.equals(Objects.toString(old.get("visit_day"),""),Objects.toString(b.day(),"")),
                CONFLICT,"提交信息与原订单不同");
            return number(old,"id");
        }
        Long team=b.teamId();
        if(team!=null) lockTeam(team);
        var item=db.one("""
            SELECT p.id,p.name,p.price,p.stock,s.id shop,s.name store,s.region_id region,c.name category,k.original_price original
            FROM jc_product p JOIN jc_shop s ON p.shop_id=s.id JOIN jc_merchant m ON s.merchant_id=m.id
            JOIN jc_category c ON c.id=s.category_id JOIN jc_shop_card k ON s.id=k.shop_id
            WHERE p.id=? AND p.status='ON' AND s.status='OPEN' AND m.status='APPROVED' FOR UPDATE
            """,b.productId());
        long product=b.productId(),price=number(item,"price"),shop=number(item,"shop");
        require(price>0,CONFLICT,"商品暂未定价");
        boolean tickets="景点购票".equals(item.get("category"));
        var today=LocalDate.now(CITY);
        if(tickets){
            require(b.day()!=null&&!b.day().isBefore(today)&&b.day().isBefore(today.plusDays(30))&&b.dealId()==null,
                    INVALID,"请选择 30 天内的游玩日期");
            db.exec("INSERT IGNORE INTO jc_shop_stock(product_id,visit_day,capacity) VALUES(?,?,?)",product,b.day(),number(item,"stock"));
            require(db.exec("""
                UPDATE jc_shop_stock SET reserved=reserved+1 WHERE product_id=? AND visit_day=? AND reserved<capacity
                """,product,b.day())==1,CONFLICT,"该日余票不足，请选择其他日期");
        }else {
            require(b.day()==null,INVALID,"该套餐无需选择日期");
            require(db.exec("UPDATE jc_product SET stock=stock-1 WHERE id=? AND stock>0",product)==1,CONFLICT,"套餐已售罄");
        }

        String role=null;
        if(b.dealId()!=null){
            var deal=db.one("SELECT price,minutes,members FROM jc_deal WHERE id=? AND product_id=? AND status='ON' FOR UPDATE",
                    b.dealId(),product);
            price=number(deal,"price");
            if(team==null){
                role="开团";
                team=db.insert("""
                    INSERT INTO jc_team(deal_id,leader_id,expires_at,status) VALUES(?,?,TIMESTAMPADD(MINUTE,?,NOW()),'FORMING')
                    """,b.dealId(),user,number(deal,"minutes"));
            }else{
                role="参团";
                require(db.find("""
                    SELECT t.id FROM jc_team t JOIN jc_orders o ON o.team_id=t.id AND o.user_id=t.leader_id
                    WHERE t.id=? AND t.status='FORMING' AND t.expires_at>NOW() AND t.deal_id=? AND t.leader_id<>?
                      AND o.status='PAID'
                    """,team,b.dealId(),user)!=null,CONFLICT,"该团已结束或无法加入");
                require(db.id("SELECT COUNT(*) FROM jc_team_member WHERE team_id=?",team)<number(deal,"members"),
                        CONFLICT,"该团已满员");
            }
        }
        Long wallet=null;
        long due=price;
        if(b.couponId()!=null){
            var discount=db.one("""
                SELECT w.id,c.discount,c.threshold FROM jc_wallet w JOIN jc_coupon c ON w.coupon_id=c.id
                JOIN jc_coupon_info i ON i.coupon_id=c.id
                WHERE w.user_id=? AND w.coupon_id=? AND w.status='AVAILABLE' AND c.valid_until>=NOW()
                AND i.region_id=? AND (c.shop_id IS NULL OR c.shop_id=?) FOR UPDATE
                """,user,b.couponId(),number(item,"region"),shop);
            require(price>=number(discount,"threshold"),CONFLICT,"未达到用券门槛");
            due=Math.max(0,price-number(discount,"discount"));
            wallet=number(discount,"id");
            db.exec("UPDATE jc_wallet SET status='LOCKED' WHERE id=?",wallet);
        }
        require(b.price()==price && b.due()==due,CONFLICT,"价格发生变化，请刷新并重新确认");
        long id=db.insert("""
            INSERT INTO jc_orders(user_id,shop_id,product_id,team_id,wallet_id,request_key,original,payable,status,expires_at)
            VALUES(?,?,?,?,?,?,?,?,'UNPAID',
            LEAST(NOW()+INTERVAL 15 MINUTE,COALESCE((SELECT expires_at FROM jc_team WHERE id=?),NOW()+INTERVAL 15 MINUTE)))
            """,user,shop,product,team,wallet,request,Math.max(number(item,"original"),price),due,team);
        db.exec("INSERT INTO jc_order_line(order_id,title,shop_name,visit_day,paid_price,team_role) VALUES(?,?,?,?,?,?)",
                id,item.get("name"),item.get("store"),b.day(),price,role);
        if(team!=null)db.exec("INSERT INTO jc_team_member(team_id,user_id,order_id) VALUES(?,?,?)",team,user,id);
        return id;
    }

    private void lockTeam(long team){db.id("SELECT id FROM jc_team WHERE id=? FOR UPDATE",team);}
    private Map<String,Object> lockOrder(long id,Long uid){
        Long team=db.find("SELECT team_id FROM jc_orders WHERE id=? AND product_id IS NOT NULL AND (? IS NULL OR user_id=?)",id,uid,uid);
        if(team!=null)lockTeam(team);
        return db.one("""
            SELECT o.id,o.team_id,o.user_id,o.shop_id,o.product_id,o.wallet_id,o.status,o.payable,
            IF(o.expires_at>NOW(),1,0) valid,l.title,CAST(l.visit_day AS CHAR) visit_day,l.team_role
            FROM jc_orders o JOIN jc_order_line l ON l.order_id=o.id
            WHERE o.id=? AND (? IS NULL OR o.user_id=?) FOR UPDATE
            """,id,uid,uid);
    }
    private void ready(long id,long user,String title){
        String code=UUID.randomUUID().toString().replace("-","").substring(0,12).toUpperCase(Locale.ROOT);
        db.exec("UPDATE jc_orders SET status='READY',verify_code=? WHERE id=?",code,id);
        db.message(user,"ready-"+id,"到店凭证已生成",title+"，到店后出示核销码。","/orders/"+id);
    }

    public void pay(long user,long id){
        var o=lockOrder(id,user);
        if(Set.of("PAID","READY","USED").contains(o.get("status")))return;
        require("UNPAID".equals(o.get("status"))&&number(o,"valid")==1,CONFLICT,"订单已取消或超过支付时间");
        if(o.get("visit_day")!=null)require(!LocalDate.parse(o.get("visit_day").toString()).isBefore(LocalDate.now(CITY)),
                CONFLICT,"该游玩日期已过期");
        var team=optional(o,"team_id");
        db.exec("INSERT INTO jc_payment(order_id,kind,amount) VALUES(?,'PAY',?)",id,number(o,"payable"));
        db.exec("UPDATE jc_orders SET status='PAID',paid_at=NOW() WHERE id=?",id);
        if(o.get("wallet_id")!=null)db.exec("UPDATE jc_wallet SET status='USED' WHERE id=? AND status='LOCKED'",o.get("wallet_id"));
        if(team==null){
            ready(id,user,o.get("title").toString());
            return;
        }
        require(db.find("SELECT id FROM jc_team WHERE id=? AND status='FORMING' AND expires_at>NOW()",team)!=null,
                CONFLICT,"拼团已结束");
        var paid=db.rows("""
            SELECT o.id,o.user_id,l.title FROM jc_orders o JOIN jc_order_line l ON o.id=l.order_id
            WHERE o.team_id=? AND o.status='PAID' FOR UPDATE
            """,team);
        if(paid.size()==2){
            db.exec("UPDATE jc_team SET status='SUCCESS' WHERE id=?",team);
            for(var member:paid)ready(number(member,"id"),number(member,"user_id"),member.get("title").toString());
        }else db.message(user,"team-"+team,"开团成功，等待好友加入",o.get("title").toString(),"/orders/"+id);
    }

    public void release(long user,long id,boolean refund){
        var o=lockOrder(id,user);
        String target=refund?"REFUNDED":"CANCELLED";
        if(target.equals(o.get("status")))return;
        require(refund?Set.of("PAID","READY").contains(o.get("status")):"UNPAID".equals(o.get("status")),
                CONFLICT,"当前订单状态不可操作");
        if(o.get("team_id")!=null && "开团".equals(o.get("team_role")) &&
                !"READY".equals(o.get("status")))dissolve(number(o,"team_id"));
        else close(o);
    }
    private void dissolve(long team){
        db.exec("UPDATE jc_team SET status='FAILED' WHERE id=? AND status='FORMING'",team);
        for(long id:db.jdbc.queryForList("""
             SELECT id FROM jc_orders WHERE team_id=? AND status IN ('UNPAID','PAID') ORDER BY id
             """,Long.class,team))close(lockOrder(id,null));
    }
    private void close(Map<String,Object> o){
        long id=number(o,"id");
        boolean refund=!"UNPAID".equals(o.get("status"));
        if(refund)db.exec("INSERT INTO jc_payment(order_id,kind,amount) VALUES(?,'REFUND',?)",id,o.get("payable"));
        db.exec("UPDATE jc_orders SET status=?,verify_code=NULL WHERE id=?",refund?"REFUNDED":"CANCELLED",id);
        if(o.get("wallet_id")!=null)db.exec("""
            UPDATE jc_wallet w JOIN jc_coupon c ON w.coupon_id=c.id SET w.status=IF(c.valid_until>=NOW(),'AVAILABLE','EXPIRED')
            WHERE w.id=?
            """,o.get("wallet_id"));
        if(o.get("visit_day")!=null)db.exec("""
            UPDATE jc_shop_stock SET reserved=reserved-1 WHERE product_id=? AND visit_day=? AND reserved>0
            """,o.get("product_id"),o.get("visit_day"));
        else db.exec("UPDATE jc_product SET stock=stock+1 WHERE id=?",o.get("product_id"));
        if(o.get("team_id")!=null)db.exec("DELETE FROM jc_team_member WHERE order_id=?",id);
        db.message(number(o,"user_id"),"closed-"+id,refund?"订单已退款":"订单已取消",o.get("title").toString(),"/orders/"+id);
    }

    public void expire(long id){
        var o=lockOrder(id,null);
        if("UNPAID".equals(o.get("status")) && number(o,"valid")==0)release(number(o,"user_id"),id,false);
        else if("PAID".equals(o.get("status")) && o.get("team_id")!=null &&
                db.find("SELECT id FROM jc_team WHERE id=? AND status='FORMING' AND expires_at<=NOW()",o.get("team_id"))!=null)
            dissolve(number(o,"team_id"));
    }

    public long verify(long actor,long shop,String code){
        db.ownShop(actor,shop);
        long id=db.id("SELECT id FROM jc_orders WHERE shop_id=? AND verify_code=? AND product_id IS NOT NULL",shop,code);
        var o=lockOrder(id,null);
        require("READY".equals(o.get("status")),CONFLICT,"该订单已核销或不可使用");
        if(o.get("visit_day")!=null)require(o.get("visit_day").toString().equals(LocalDate.now(CITY).toString()),
                CONFLICT,"请在预约日期核销门票");
        long user=number(o,"user_id");
        db.exec("INSERT INTO jc_verification(order_id,operator_id) VALUES(?,?)",id,actor);
        db.exec("UPDATE jc_orders SET status='USED' WHERE id=?",id);
        db.credit(user,"purchase",number(o,"payable")/100,"order-"+id,"核销 · "+o.get("title"));
        db.audit(actor,"VERIFY",id,"核销 · "+o.get("title"));
        db.message(user,"verify-"+id,"到店核销成功","欢迎写下你的消费评价。","/orders/"+id);
        return id;
    }
}
