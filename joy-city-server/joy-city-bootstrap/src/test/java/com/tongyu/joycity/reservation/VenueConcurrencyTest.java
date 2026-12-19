package com.tongyu.joycity.reservation;

import com.tongyu.joycity.common.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntToLongFunction;
import java.util.stream.IntStream;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.assertj.core.api.Assertions.*;

/** Real, independent transactions. Never run against the application's normal database. */
@EnabledIfEnvironmentVariable(named="JOYCITY_RACE_TEST", matches="true")
@SpringBootTest(properties={"spring.config.import=file:../.env[.properties]",
        "joycity.venue-jobs=false","joycity.venue-demo=false"})
class VenueConcurrencyTest {
    @Autowired VenueData data;
    @Autowired BookingService service;
    @Autowired VenueQueries queries;
    private long shop;

    @BeforeEach
    void setup() {
        assertThat(data.jdbc().queryForObject("SELECT DATABASE()",String.class)).endsWith("_test");
        long owner = user();
        long merchant = data.insert("""
            INSERT INTO jc_merchant(owner_id,name,license_file_id,status) VALUES(?,'并发验收',0,'APPROVED')
            """,owner);
        long region = data.insert("INSERT INTO jc_region(name,level) VALUES('测试城','CITY')");
        shop=data.insert("""
            INSERT INTO jc_shop(merchant_id,region_id,category_id,name,address,lng,lat,hours,avg_price,status)
            VALUES(?,?,0,'验收场','测试',0,0,'全天',6800,'OPEN')
            """,merchant,region);
    }

    private long user() {
        return data.insert("INSERT INTO jc_user(phone,nickname,status,points,growth) VALUES(?,'测试员','ACTIVE',0,0)",
                "T-"+UUID.randomUUID().toString().substring(0,18));
    }

    private long slot(String name) {
        long court=data.insert("INSERT INTO jc_court(shop_id,name) VALUES(?,?)",shop,name);
        return data.insert("""
            INSERT INTO jc_slot(court_id,starts_at,ends_at,opens_at,price)
            VALUES(?,UTC_TIMESTAMP()+INTERVAL 1 HOUR,UTC_TIMESTAMP()+INTERVAL 2 HOUR,UTC_TIMESTAMP(),6800)
            """,court);
    }

    private static String key() { return UUID.randomUUID().toString(); }

    private List<Long> race(int n,IntToLongFunction command) throws Exception {
        var pool=Executors.newFixedThreadPool(n);
        var gate=new CyclicBarrier(n);
        try {
            var tasks=IntStream.range(0,n).mapToObj(i->pool.submit(()->{
                gate.await(15,TimeUnit.SECONDS);
                try { return command.applyAsLong(i); }
                catch (BusinessException e) {
                    assertThat(e.error).isEqualTo(ErrorCode.CONFLICT);
                    return 0L;
                }
            })).toList();
            List<Long> results=new ArrayList<>();
            for (var f:tasks) results.add(f.get(30,TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void exactlyOneOfThirtyTwoUsersWins() throws Exception {
        long id=slot("一号场");
        long[] users=IntStream.range(0,32).mapToLong(i->user()).toArray();
        var results=race(32,i->service.book(users[i],id,key(),6800).id());
        assertThat(results.stream().filter(n->n>0).count()).isOne();
        assertThat(data.count("SELECT COUNT(*) FROM jc_orders WHERE slot_id=?",id)).isOne();
        assertThat(data.count("SELECT COUNT(*) FROM jc_booking WHERE occupied_slot=?",id)).isOne();
    }

    @Test
    void sameAccountCannotHoldTwoOverlappingCourts() throws Exception {
        long actor=user();
        long[] slots={slot("A"),slot("B")};
        assertThat(race(2,i->service.book(actor,slots[i],key(),6800).id())).containsOnlyOnce(0L);
        assertThat(queries.mine(actor).orders()).hasSize(1);
    }

    @Test
    void expirySkipsBusyFirstWaiterAndPromotesOnlyOnce() throws Exception {
        long owner=user(), first=user(), second=user(), id=slot("候补");
        long order=service.book(owner,id,key(),6800).id();
        service.join(first,id,key());
        service.join(second,id,key());
        service.book(first,slot("冲突"),key(),6800);
        data.jdbc().update("UPDATE jc_orders SET expires_at=UTC_TIMESTAMP()-INTERVAL 1 SECOND WHERE id=?",order);
        assertThatThrownBy(()->service.pay(owner,order,key())).isInstanceOf(BusinessException.class);
        race(4,i->{service.reconcile(id);return 1;});
        assertThat(queries.mine(first).waiting()).isEmpty();
        assertThat(queries.mine(second).orders()).singleElement().matches(o->o.offered()&&o.status().equals("UNPAID"));
        assertThat(data.count("SELECT COUNT(*) FROM jc_orders WHERE slot_id=?",id)).isEqualTo(2);
    }
}
