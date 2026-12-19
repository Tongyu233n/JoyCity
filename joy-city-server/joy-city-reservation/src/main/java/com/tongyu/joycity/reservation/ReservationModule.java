package com.tongyu.joycity.reservation;

import com.tongyu.joycity.framework.BusinessModule;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 场次、预约、候补与超时释放。 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class ReservationModule implements BusinessModule {}
