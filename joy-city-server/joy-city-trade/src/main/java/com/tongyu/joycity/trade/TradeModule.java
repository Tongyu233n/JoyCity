package com.tongyu.joycity.trade;

import com.tongyu.joycity.framework.BusinessModule;
import org.springframework.context.annotation.Configuration;

/** 订单、支付、退款与核销。 */
@Configuration(proxyBeanMethods = false)
public class TradeModule implements BusinessModule {}