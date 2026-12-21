package com.tongyu.joycity.trade;

import com.tongyu.joycity.framework.CityDb;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class OrderExpiry {
    private final CityDb db;
    private final StoreOrders orders;
    OrderExpiry(CityDb db, StoreOrders orders){this.db=db;this.orders=orders;}
    @Scheduled(fixedDelay=4000)
    public void sweep(){
        for(long id:db.jdbc.queryForList("""
            SELECT o.id FROM jc_orders o LEFT JOIN jc_team t ON o.team_id=t.id
            WHERE o.product_id IS NOT NULL AND ((o.status='UNPAID' AND o.expires_at<=NOW())
               OR (o.status='PAID' AND t.status='FORMING' AND t.expires_at<=NOW()))
            ORDER BY o.expires_at LIMIT 100
            """,Long.class))orders.expire(id);
    }
}
